/**
 * Copyright 2026 The Ground Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import { randomUUID } from 'crypto';
import type { Response } from 'express';
import * as logger from 'firebase-functions/logger';
import { StatusCodes } from 'http-status-codes';
import type { Writable } from 'stream';
import { getFirebaseDownloadUrl, getStorageBucket } from './context';

export const EXPORT_CACHE_PREFIX = 'export-cache/';

/**
 * How long an export is reused before it is generated again. Exporting reads
 * every LOI and submission of a job, so this bounds the reads a job can cost to
 * one export per scope per `EXPORT_CACHE_TTL_MS`, however often it is asked
 * for. The price is that an export may leave out data collected since.
 */
export const EXPORT_CACHE_TTL_MS = 6 * 60 * 60 * 1000;

/**
 * How recent an export must be to be served even when a new one was asked for.
 * It stops a request to refresh from costing a full export each time it is
 * repeated, and lets requests that refresh together share one generation.
 */
export const EXPORT_REFRESH_MIN_AGE_MS = 60 * 1000;

/**
 * How long an export is kept. Whoever was given its download URL can use it for
 * as long as the file exists, so this is not much longer than the TTL. The
 * extra time is for the old file to be served while a new one is generated.
 */
export const EXPORT_CACHE_RETENTION_MS = EXPORT_CACHE_TTL_MS + 60 * 60 * 1000;

/**
 * How long a generation may hold the lock before it is presumed dead (the
 * function crashed or timed out) and the lock is taken over. This is the
 * timeout of the export functions, so a generation that is still running never
 * loses its lock.
 */
export const EXPORT_LOCK_TTL_MS = 60 * 60 * 1000;

/** How long a request waits for another's generation when it has no file. */
export const EXPORT_WAIT_MS = 5 * 60 * 1000;
const POLL_INTERVAL_MS = 2000;

/** Minimal view of a Cloud Storage object, as used here. */
export interface ExportFile {
  name: string;
  bucket: { name: string };
  createWriteStream: (options?: object) => Writable;
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  getMetadata: () => Promise<[any, ...unknown[]]>;
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  setMetadata: (metadata: any) => Promise<unknown>;
  save: (data: string, options?: object) => Promise<unknown>;
  delete: (options?: object) => Promise<unknown>;
}

export interface ExportCacheKey {
  surveyId: string;
  jobId: string;
  /** Who the export is for: `ownerIdFilter` of the export, or null for all. */
  ownerIdFilter: string | null;
  extension: string;
}

/**
 * Returns the path of the cached export. The path names the data the file
 * holds: an export of every LOI is shared, but one limited to what a user
 * collected is kept apart, so nobody is handed what they may not see.
 */
export function getExportCachePath({
  surveyId,
  jobId,
  ownerIdFilter,
  extension,
}: ExportCacheKey): string {
  // Whoever it is for must be known: a missing id mustn't fall through to the
  // export of everything.
  if (ownerIdFilter !== null && !ownerIdFilter) {
    throw new Error('An export limited to a user needs the id of the user');
  }
  const scope = ownerIdFilter === null ? 'all' : `user-${ownerIdFilter}`;
  return `${EXPORT_CACHE_PREFIX}${surveyId}/${jobId}/${scope}.${extension}`;
}

/**
 * Opens a write stream to the export file. The download token is written with
 * the file, so the file never exists without one: setting it afterwards could
 * race with other requests setting theirs, and each would invalidate the URL
 * the other handed out.
 */
export function createExportWriteStream(
  file: ExportFile,
  metadata: { contentType: string; contentDisposition: string }
): Writable {
  return file.createWriteStream({
    metadata: {
      ...metadata,
      metadata: { firebaseStorageDownloadTokens: randomUUID() },
    },
  });
}

/**
 * Returns whether the request asks for a new export (`?refresh=true`). Only
 * organizers may: it costs a full export, so for anybody else it is ignored.
 */
export function wantsRefresh(
  req: { query?: Record<string, unknown> },
  isOrganizer: boolean
): boolean {
  return isOrganizer && req.query?.['refresh'] === 'true';
}

/**
 * Serves the export of a job from the cache, generating it first when there is
 * no recent copy.
 *
 * Callers must have checked that the user may export the job. At most one
 * request generates a given file at a time: the others are sent the previous
 * copy, if there is one, however old, or wait for the new one.
 *
 * @param refresh generate the export again even if there is a recent copy,
 *   unless the copy is under `EXPORT_REFRESH_MIN_AGE_MS` old. Callers decide
 *   who may ask for it, as it costs the reads the cache is there to save.
 * @param generate writes the export to the given file (see
 *   `createExportWriteStream`), and resolves once it is fully written.
 */
export async function serveExport(
  res: Response,
  key: ExportCacheKey,
  userId: string | undefined,
  generate: (file: ExportFile) => Promise<void>,
  refresh = false
): Promise<void> {
  const bucket = getStorageBucket();
  const path = getExportCachePath(key);
  const file = bucket.file(path) as unknown as ExportFile;
  const lock = bucket.file(`${path}.lock`) as unknown as ExportFile;
  const log = (outcome: string) =>
    logger.info('export', {
      outcome,
      refresh,
      userId,
      surveyId: key.surveyId,
      jobId: key.jobId,
      extension: key.extension,
    });
  const redirect = async (outcome: string) => {
    log(outcome);
    res.redirect(await getFirebaseDownloadUrl(file));
  };

  const maxAgeMs = refresh ? EXPORT_REFRESH_MIN_AGE_MS : EXPORT_CACHE_TTL_MS;
  const age = await getAgeMs(file);
  if (isFresh(age, maxAgeMs)) return redirect('hit');

  const deadline = Date.now() + EXPORT_WAIT_MS;
  while (true) {
    if (await tryLock(lock)) {
      let outcome = 'miss';
      try {
        // Another request may have finished generating the file between our
        // check and our taking the lock.
        if (isFresh(await getAgeMs(file), maxAgeMs)) {
          outcome = 'hit';
        } else {
          await generate(file);
        }
      } finally {
        await lock.delete({ ignoreNotFound: true }).catch(e => {
          if (isNotFound(e)) return;
          logger.warn('Failed to release export lock', { path, error: `${e}` });
        });
      }
      return redirect(outcome);
    }

    // Somebody else is generating the file.
    if (age !== null) return redirect('stale');
    if (Date.now() >= deadline) break;
    await new Promise(resolve => setTimeout(resolve, POLL_INTERVAL_MS));
    if ((await getAgeMs(file)) !== null) return redirect('waited');
  }

  log('busy');
  res.setHeader('Retry-After', '60');
  res
    .status(StatusCodes.SERVICE_UNAVAILABLE)
    .send('Export in progress, try again shortly');
}

function isFresh(ageMs: number | null, maxAgeMs: number): boolean {
  return ageMs !== null && ageMs < maxAgeMs;
}

/** Returns how long ago the file was created, or null if it doesn't exist. */
async function getAgeMs(file: ExportFile): Promise<number | null> {
  return (await getFileInfo(file))?.ageMs ?? null;
}

/**
 * Returns how long ago the file was created and which version of it this is,
 * or null if it doesn't exist.
 */
async function getFileInfo(
  file: ExportFile
): Promise<{ ageMs: number; generation: string | number } | null> {
  try {
    const [metadata] = await file.getMetadata();
    return {
      // Not `updated`, which also moves when the file's metadata is set.
      ageMs: Date.now() - new Date(metadata.timeCreated).getTime(),
      generation: metadata.generation,
    };
  } catch (e) {
    if (isNotFound(e)) return null;
    throw e;
  }
}

/**
 * Takes the lock if it is free, and returns whether it did. Creating the object
 * only if none exists is atomic, so exactly one request wins.
 */
async function tryLock(lock: ExportFile, retry = true): Promise<boolean> {
  try {
    await lock.save(`${Date.now()}`, {
      resumable: false,
      preconditionOpts: { ifGenerationMatch: 0 },
    });
    return true;
  } catch (e) {
    if (!isPreconditionFailed(e)) throw e;
  }
  // Held. Take over a lock whose holder must have died.
  const info = await getFileInfo(lock);
  if (retry && info && info.ageMs > EXPORT_LOCK_TTL_MS) {
    // Delete the expired lock we saw, and only that one: requests that found it
    // expired together would otherwise each delete the one another had just
    // taken, and all go on to generate.
    try {
      await lock.delete({ ifGenerationMatch: info.generation });
    } catch (e) {
      // Already gone, or already replaced by a request that took over first.
      if (!isNotFound(e) && !isPreconditionFailed(e)) throw e;
    }
    return tryLock(lock, /* retry= */ false);
  }
  return false;
}

/** Returns the HTTP status of an error from Cloud Storage, if it has one. */
function getStatus(e: unknown): number | undefined {
  const error = e as {
    code?: unknown;
    status?: unknown;
    response?: { status?: unknown };
  };
  const status = error?.code ?? error?.status ?? error?.response?.status;
  return typeof status === 'number' ? status : undefined;
}

function isNotFound(e: unknown): boolean {
  return getStatus(e) === 404;
}

function isPreconditionFailed(e: unknown): boolean {
  return (
    getStatus(e) === 412 ||
    `${(e as Error)?.message}`.includes('conditionNotMet')
  );
}
