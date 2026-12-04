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
import { cleanTempHandler } from './clean-temp';

describe('cleanTempHandler()', () => {
  const NOW = new Date('2026-06-01T12:00:00Z');
  const minutesAgo = (minutes: number) =>
    new Date(NOW.getTime() - minutes * 60_000).toISOString();

  let getFiles: jasmine.Spy;
  let deleted: string[];

  function givenFiles(files: { name: string; updated?: string }[]) {
    getFiles.and.resolveTo([
      files.map(({ name, updated }) => ({
        name,
        metadata: updated === undefined ? undefined : { updated },
        delete: async () => {
          deleted.push(name);
        },
      })),
    ]);
  }

  beforeEach(() => {
    jasmine.clock().install();
    jasmine.clock().mockDate(NOW);
    deleted = [];
    getFiles = jasmine.createSpy('getFiles').and.resolveTo([[]]);
    spyOn(context, 'getStorageBucket').and.returnValue({
      getFiles,
    } as unknown as ReturnType<typeof context.getStorageBucket>);
    spyOn(console, 'log');
  });

  afterEach(() => {
    jasmine.clock().uninstall();
  });

  it('only lists files under temp/', async () => {
    await cleanTempHandler();

    expect(getFiles).toHaveBeenCalledOnceWith({ prefix: 'temp/' });
  });

  it('deletes files last updated more than an hour ago', async () => {
    givenFiles([
      { name: 'temp/user1/old.csv', updated: minutesAgo(61) },
      { name: 'temp/user1/new.csv', updated: minutesAgo(59) },
    ]);

    await cleanTempHandler();

    expect(deleted).toEqual(['temp/user1/old.csv']);
  });

  it('keeps files without an update time', async () => {
    givenFiles([{ name: 'temp/user1/unknown.csv' }]);

    await cleanTempHandler();

    expect(deleted).toEqual([]);
  });
});
