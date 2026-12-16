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

import { getStorageBucket } from './common/context';
import {
  EXPORT_CACHE_PREFIX,
  EXPORT_CACHE_RETENTION_MS,
} from './common/export-cache';
import { TEMP_MAX_AGE_MS, TEMP_PREFIX } from './common/temp-storage';

/** Prefixes of the default storage bucket that expire, and after how long. */
const EXPIRING_PREFIXES = [
  { prefix: TEMP_PREFIX, maxAgeMs: TEMP_MAX_AGE_MS },
  { prefix: EXPORT_CACHE_PREFIX, maxAgeMs: EXPORT_CACHE_RETENTION_MS },
];

/**
 * Deletes expired files from the temp/ and export-cache/ prefixes in the
 * default storage bucket.
 */
export async function cleanTempHandler() {
  const bucket = getStorageBucket();
  let deleted = 0;
  for (const { prefix, maxAgeMs } of EXPIRING_PREFIXES) {
    const [files] = await bucket.getFiles({ prefix });
    const cutoff = Date.now() - maxAgeMs;
    const expired = files.filter(f => {
      // `timeCreated` stays put when the file's metadata is set.
      const created = f.metadata?.timeCreated ?? f.metadata?.updated;
      return created && new Date(created).getTime() < cutoff;
    });
    const results = await Promise.allSettled(expired.map(f => f.delete()));
    results.forEach((result, i) => {
      if (result.status === 'fulfilled') {
        deleted++;
      } else {
        console.warn(`Failed to delete ${expired[i].name}`, result.reason);
      }
    });
  }
  console.log(`Deleted ${deleted} expired temp file(s).`);
}
