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

import * as context from './common/context';
import { EXPORT_CACHE_PREFIX } from './common/export-cache';
import { TEMP_PREFIX } from './common/temp-storage';
import { cleanTempHandler } from './clean-temp';

const DAY_MS = 24 * 60 * 60 * 1000;

describe('cleanTempHandler()', () => {
  function fakeFile(name: string, ageMs: number, fails = false) {
    return {
      name,
      metadata: { timeCreated: new Date(Date.now() - ageMs).toISOString() },
      delete: jasmine
        .createSpy(`delete ${name}`)
        .and.callFake(() =>
          fails ? Promise.reject(new Error('boom')) : Promise.resolve()
        ),
    };
  }

  function stubBucket(filesByPrefix: Record<string, unknown[]>) {
    spyOn(context, 'getStorageBucket').and.returnValue({
      getFiles: async ({ prefix }: { prefix: string }) => [
        filesByPrefix[prefix] ?? [],
      ],
    } as never);
    spyOn(console, 'log');
    spyOn(console, 'warn');
  }

  it('deletes expired files and keeps recent ones', async () => {
    const expired = fakeFile(`${TEMP_PREFIX}old`, 30 * DAY_MS);
    const recent = fakeFile(`${TEMP_PREFIX}new`, 1000);
    const expiredExport = fakeFile(`${EXPORT_CACHE_PREFIX}a/b/all.csv`, DAY_MS);
    stubBucket({
      [TEMP_PREFIX]: [expired, recent],
      [EXPORT_CACHE_PREFIX]: [expiredExport],
    });

    await cleanTempHandler();

    expect(expired.delete).toHaveBeenCalled();
    expect(expiredExport.delete).toHaveBeenCalled();
    expect(recent.delete).not.toHaveBeenCalled();
  });

  it('goes on deleting when one file cannot be deleted', async () => {
    const broken = fakeFile(`${TEMP_PREFIX}broken`, 30 * DAY_MS, true);
    const other = fakeFile(`${TEMP_PREFIX}other`, 30 * DAY_MS);
    const exported = fakeFile(`${EXPORT_CACHE_PREFIX}a/b/all.csv`, DAY_MS);
    stubBucket({
      [TEMP_PREFIX]: [broken, other],
      [EXPORT_CACHE_PREFIX]: [exported],
    });

    await expectAsync(cleanTempHandler()).toBeResolved();

    expect(other.delete).toHaveBeenCalled();
    expect(exported.delete).toHaveBeenCalled();
    expect(console.log).toHaveBeenCalledWith('Deleted 2 expired temp file(s).');
  });
});
