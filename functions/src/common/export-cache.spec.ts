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

import { PassThrough } from 'stream';
import { createResponseSpy } from '../testing/http-test-helpers';
import * as context from './context';
import {
  EXPORT_CACHE_TTL_MS,
  EXPORT_LOCK_TTL_MS,
  EXPORT_REFRESH_MIN_AGE_MS,
  ExportCacheKey,
  ExportFile,
  createExportWriteStream,
  getExportCachePath,
  serveExport,
  wantsRefresh,
} from './export-cache';

interface FakeObject {
  timeCreated: Date;
  token?: string;
  generation?: number;
}

let nextGeneration = 1;

/** An in-memory stand-in for the objects of a Cloud Storage bucket. */
class FakeBucket {
  readonly objects = new Map<string, FakeObject>();

  file(name: string) {
    const objects = this.objects;
    const notFound = () => Object.assign(new Error(name), { code: 404 });
    return {
      name,
      bucket: { name: 'test-bucket' },
      async getMetadata() {
        const object = objects.get(name);
        if (!object) throw notFound();
        return [
          {
            timeCreated: object.timeCreated.toISOString(),
            generation: object.generation,
            metadata: { firebaseStorageDownloadTokens: object.token },
          },
        ];
      },
      async setMetadata(metadata: {
        metadata: { firebaseStorageDownloadTokens: string };
      }) {
        const object = objects.get(name);
        if (!object) throw notFound();
        object.token = metadata.metadata.firebaseStorageDownloadTokens;
      },
      async save(_data: string, options?: { preconditionOpts?: object }) {
        if (options?.preconditionOpts && objects.has(name)) {
          throw Object.assign(new Error('Precondition'), { code: 412 });
        }
        objects.set(name, {
          timeCreated: new Date(),
          generation: nextGeneration++,
        });
      },
      async delete(options?: {
        ifGenerationMatch?: number;
        ignoreNotFound?: boolean;
      }) {
        const object = objects.get(name);
        if (!object) {
          if (options?.ignoreNotFound) return;
          throw notFound();
        }
        if (
          options?.ifGenerationMatch !== undefined &&
          options.ifGenerationMatch !== object.generation
        ) {
          throw Object.assign(new Error('Precondition'), { code: 412 });
        }
        objects.delete(name);
      },
      createWriteStream(options?: {
        metadata?: { metadata?: { firebaseStorageDownloadTokens?: string } };
      }) {
        const stream = new PassThrough();
        stream.on('finish', () =>
          objects.set(name, {
            timeCreated: new Date(),
            generation: nextGeneration++,
            token: options?.metadata?.metadata?.firebaseStorageDownloadTokens,
          })
        );
        return stream;
      },
    };
  }
}

describe('serveExport()', () => {
  const key: ExportCacheKey = {
    surveyId: 'survey001',
    jobId: 'job001',
    ownerIdFilter: null,
    extension: 'csv',
  };
  const path = getExportCachePath(key);
  let bucket: FakeBucket;
  let generate: jasmine.Spy;

  /** Creates an object, created the given time ago. */
  function put(name: string, ageMs: number, token = 'token') {
    bucket.objects.set(name, {
      timeCreated: new Date(Date.now() - ageMs),
      token,
      generation: nextGeneration++,
    });
  }

  function redirectUrl(res: unknown): string {
    return (res as { redirect: jasmine.Spy }).redirect.calls.mostRecent()
      .args[0];
  }

  beforeEach(() => {
    bucket = new FakeBucket();
    spyOn(context, 'getStorageBucket').and.returnValue(bucket as never);
    generate = jasmine.createSpy('generate').and.callFake(async file => {
      const stream = createExportWriteStream(file, {
        contentType: 'text/csv',
        contentDisposition: 'attachment; filename=x.csv',
      });
      stream.end('data');
      await new Promise(resolve => stream.on('finish', resolve));
    });
  });

  it('generates the export when nothing is cached', async () => {
    const res = createResponseSpy();

    await serveExport(res, key, 'user1', generate);

    expect(generate).toHaveBeenCalledTimes(1);
    expect(res.redirect as jasmine.Spy).toHaveBeenCalledTimes(1);
    expect(bucket.objects.has(`${path}.lock`)).toBeFalse();
  });

  it('serves a recent export without generating it again', async () => {
    put(path, EXPORT_CACHE_TTL_MS / 2);
    const res = createResponseSpy();

    await serveExport(res, key, 'user1', generate);

    expect(generate).not.toHaveBeenCalled();
    expect(res.redirect as jasmine.Spy).toHaveBeenCalledTimes(1);
  });

  it('generates the export again once it has expired', async () => {
    put(path, EXPORT_CACHE_TTL_MS + 1000);
    const res = createResponseSpy();

    await serveExport(res, key, 'user1', generate);

    expect(generate).toHaveBeenCalledTimes(1);
  });

  it('generates again on request, even if the export is recent', async () => {
    put(path, EXPORT_REFRESH_MIN_AGE_MS + 1000);
    const res = createResponseSpy();

    await serveExport(res, key, 'user1', generate, /* refresh= */ true);

    expect(generate).toHaveBeenCalledTimes(1);
  });

  it('does not generate again on request if the export was just made', async () => {
    put(path, EXPORT_REFRESH_MIN_AGE_MS / 2);
    const res = createResponseSpy();

    await serveExport(res, key, 'user1', generate, /* refresh= */ true);

    expect(generate).not.toHaveBeenCalled();
  });

  it('generates once when several requests ask for a new export', async () => {
    put(path, EXPORT_CACHE_TTL_MS / 2);
    const responses = [1, 2, 3].map(() => createResponseSpy());

    await Promise.all(
      responses.map(res =>
        serveExport(res, key, 'user1', generate, /* refresh= */ true)
      )
    );

    expect(generate).toHaveBeenCalledTimes(1);
  });

  it('lets only organizers ask for a new export', () => {
    expect(wantsRefresh({ query: { refresh: 'true' } }, true)).toBeTrue();
    expect(wantsRefresh({ query: { refresh: 'true' } }, false)).toBeFalse();
    expect(wantsRefresh({ query: {} }, true)).toBeFalse();
    expect(wantsRefresh({ query: { refresh: 'false' } }, true)).toBeFalse();
  });

  it('gives every request the same download URL', async () => {
    const first = createResponseSpy();
    const second = createResponseSpy();

    await serveExport(first, key, 'user1', generate);
    await serveExport(second, key, 'user2', generate);

    expect(generate).toHaveBeenCalledTimes(1);
    expect(redirectUrl(second)).toBe(redirectUrl(first));
  });

  it('writes the download token with the file', async () => {
    const res = createResponseSpy();

    await serveExport(res, key, 'user1', generate);

    expect(bucket.objects.get(path)!.token).toBeTruthy();
    expect(redirectUrl(res)).toContain(bucket.objects.get(path)!.token!);
  });

  it('serves the old export while another request regenerates it', async () => {
    put(path, EXPORT_CACHE_TTL_MS + 1000);
    put(`${path}.lock`, 1000);
    const res = createResponseSpy();

    await serveExport(res, key, 'user1', generate);

    expect(generate).not.toHaveBeenCalled();
    expect(res.redirect as jasmine.Spy).toHaveBeenCalledTimes(1);
  });

  it('takes over a lock whose holder must have died', async () => {
    put(path, EXPORT_CACHE_TTL_MS + 1000);
    put(`${path}.lock`, EXPORT_LOCK_TTL_MS + 1000);
    const res = createResponseSpy();

    await serveExport(res, key, 'user1', generate);

    expect(generate).toHaveBeenCalledTimes(1);
  });

  it('does not take a lock that another request took over meanwhile', async () => {
    put(path, EXPORT_CACHE_TTL_MS + 1000);
    put(`${path}.lock`, EXPORT_LOCK_TTL_MS + 1000);
    // Request B reads the lock while it is expired, but its read comes back
    // only after request A has deleted that lock and taken a new one.
    const originalFile = bucket.file.bind(bucket);
    let lockReads = 0;
    spyOn(bucket, 'file').and.callFake((name: string) => {
      const file = originalFile(name);
      if (name !== `${path}.lock`) return file;
      return {
        ...file,
        getMetadata: async () => {
          const read = ++lockReads;
          const metadata = await file.getMetadata();
          if (read === 2) await new Promise(resolve => setTimeout(resolve, 30));
          return metadata;
        },
      };
    });
    // Slow enough that B's takeover would overlap A's generation.
    const slowGenerate = jasmine
      .createSpy('slowGenerate')
      .and.callFake(async file => {
        await new Promise(resolve => setTimeout(resolve, 100));
        await generate(file);
      });

    await Promise.all([
      serveExport(createResponseSpy(), key, 'user1', slowGenerate),
      serveExport(createResponseSpy(), key, 'user2', slowGenerate),
    ]);

    expect(slowGenerate).toHaveBeenCalledTimes(1);
  });

  it('does not take over the lock of a long generation', async () => {
    put(path, EXPORT_CACHE_TTL_MS + 1000);
    put(`${path}.lock`, EXPORT_LOCK_TTL_MS / 2);
    const res = createResponseSpy();

    await serveExport(res, key, 'user1', generate);

    expect(generate).not.toHaveBeenCalled();
  });

  it('does not generate again when another request just did', async () => {
    // The file is stale when checked first, and fresh once the lock is held.
    put(path, EXPORT_CACHE_TTL_MS + 1000);
    const file = bucket.file(path);
    let checks = 0;
    spyOn(bucket, 'file').and.callFake(((name: string) => {
      const f = FakeBucket.prototype.file.call(bucket, name);
      if (name !== path) return f;
      return {
        ...f,
        getMetadata: async () => {
          if (++checks === 2) put(path, 0);
          return file.getMetadata();
        },
      };
    }) as never);
    const res = createResponseSpy();

    await serveExport(res, key, 'user1', generate);

    expect(generate).not.toHaveBeenCalled();
    expect(res.redirect as jasmine.Spy).toHaveBeenCalledTimes(1);
    expect(bucket.objects.has(`${path}.lock`)).toBeFalse();
  });

  it('releases the lock when generating fails', async () => {
    generate.and.rejectWith(new Error('boom'));
    const res = createResponseSpy();

    await expectAsync(serveExport(res, key, 'user1', generate)).toBeRejected();

    expect(bucket.objects.has(`${path}.lock`)).toBeFalse();
    expect(res.redirect as jasmine.Spy).not.toHaveBeenCalled();
  });

  /** Records what the logger writes, and returns it as one string. */
  function captureOutput(): () => string {
    const written: string[] = [];
    const record = (chunk: unknown) => {
      written.push(String(chunk));
      return true;
    };
    spyOn(process.stdout, 'write').and.callFake(record as never);
    spyOn(process.stderr, 'write').and.callFake(record as never);
    return () => written.join('');
  }

  it('does not warn when the lock is already gone on release', async () => {
    const output = captureOutput();
    const res = createResponseSpy();
    const originalFile = bucket.file.bind(bucket);
    spyOn(bucket, 'file').and.callFake((name: string) => {
      const file = originalFile(name);
      if (name !== `${path}.lock`) return file;
      return {
        ...file,
        delete: async () => {
          throw Object.assign(new Error(name), { code: 404 });
        },
      };
    });

    await serveExport(res, key, 'user1', generate);

    expect(res.redirect as jasmine.Spy).toHaveBeenCalledTimes(1);
    expect(output()).not.toContain('Failed to release export lock');
  });

  it('warns when the lock cannot be released', async () => {
    const output = captureOutput();
    const res = createResponseSpy();
    const originalFile = bucket.file.bind(bucket);
    spyOn(bucket, 'file').and.callFake((name: string) => {
      const file = originalFile(name);
      if (name !== `${path}.lock`) return file;
      return {
        ...file,
        delete: async () => {
          throw Object.assign(new Error(name), { code: 500 });
        },
      };
    });

    await serveExport(res, key, 'user1', generate);

    expect(res.redirect as jasmine.Spy).toHaveBeenCalledTimes(1);
    expect(output()).toContain('Failed to release export lock');
  });

  it('generates only once when requests arrive together', async () => {
    const responses = [1, 2, 3].map(() => createResponseSpy());

    await Promise.all(
      responses.map(res => serveExport(res, key, 'user1', generate))
    );

    expect(generate).toHaveBeenCalledTimes(1);
    responses.forEach(res =>
      expect(res.redirect as jasmine.Spy).toHaveBeenCalledTimes(1)
    );
  });

  describe('getExportCachePath()', () => {
    it('shares the export of every LOI', () => {
      expect(getExportCachePath(key)).toBe(
        'export-cache/survey001/job001/all.csv'
      );
    });

    it('keeps apart the export limited to what a user collected', () => {
      expect(getExportCachePath({ ...key, ownerIdFilter: 'user7' })).toBe(
        'export-cache/survey001/job001/user-user7.csv'
      );
    });
  });

  it('refuses to share the export of everything with an unknown user', () => {
    expect(() =>
      getExportCachePath({ ...key, ownerIdFilter: undefined as never })
    ).toThrowError(/needs the id of the user/);
    expect(() =>
      getExportCachePath({ ...key, ownerIdFilter: '' })
    ).toThrowError(/needs the id of the user/);
  });

  it('exposes the file type to generators', () => {
    const file: ExportFile = bucket.file(path) as unknown as ExportFile;
    expect(typeof file.createWriteStream).toBe('function');
  });
});
