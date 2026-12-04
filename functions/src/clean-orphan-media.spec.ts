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

import {
  createMockFirestore,
  stubAdminApi,
} from '@ground/lib/testing/firestore';
import { Firestore } from 'firebase-admin/firestore';
import * as context from './common/context';
import { cleanOrphanMediaHandler } from './clean-orphan-media';

describe('cleanOrphanMediaHandler()', () => {
  let mockFirestore: Firestore;
  let getFiles: jasmine.Spy;
  let deleted: string[];

  function file(name: string) {
    return {
      name,
      delete: async () => {
        deleted.push(name);
      },
    };
  }

  function givenFiles(...names: string[]) {
    getFiles.and.resolveTo([names.map(file)]);
  }

  beforeEach(async () => {
    mockFirestore = createMockFirestore();
    stubAdminApi(mockFirestore);
    await mockFirestore.doc('surveys/live').set({ 2: 'Live survey' });
    deleted = [];
    getFiles = jasmine.createSpy('getFiles').and.resolveTo([[]]);
    spyOn(context, 'getStorageBucket').and.returnValue({
      getFiles,
    } as unknown as ReturnType<typeof context.getStorageBucket>);
    spyOn(console, 'log');
  });

  it('only lists files under user-media/surveys/', async () => {
    await cleanOrphanMediaHandler();

    expect(getFiles).toHaveBeenCalledOnceWith({
      prefix: 'user-media/surveys/',
    });
  });

  it('deletes media of surveys that no longer exist', async () => {
    givenFiles(
      'user-media/surveys/deleted/submissions/photo1.jpg',
      'user-media/surveys/deleted/photo2.jpg'
    );

    await cleanOrphanMediaHandler();

    expect(deleted).toEqual([
      'user-media/surveys/deleted/submissions/photo1.jpg',
      'user-media/surveys/deleted/photo2.jpg',
    ]);
  });

  it('keeps media of live surveys', async () => {
    givenFiles(
      'user-media/surveys/live/submissions/photo1.jpg',
      'user-media/surveys/deleted/submissions/photo2.jpg'
    );

    await cleanOrphanMediaHandler();

    expect(deleted).toEqual([
      'user-media/surveys/deleted/submissions/photo2.jpg',
    ]);
  });

  it('keeps files that are not inside a survey folder', async () => {
    givenFiles('user-media/surveys/stray-file.jpg', 'user-media/surveys/');

    await cleanOrphanMediaHandler();

    expect(deleted).toEqual([]);
  });

  it('does not match survey ids by prefix', async () => {
    // "live2" must not be treated as belonging to survey "live".
    givenFiles('user-media/surveys/live2/photo.jpg');

    await cleanOrphanMediaHandler();

    expect(deleted).toEqual(['user-media/surveys/live2/photo.jpg']);
  });

  it('lists files before surveys, so new uploads are never orphans', async () => {
    const order: string[] = [];
    getFiles.and.callFake(async () => {
      order.push('files');
      return [[]];
    });
    const surveys = mockFirestore.collection('surveys');
    const realGet = surveys.get.bind(surveys);
    spyOn(mockFirestore, 'collection').and.returnValue({
      get: async () => {
        order.push('surveys');
        return realGet();
      },
    } as unknown as ReturnType<Firestore['collection']>);

    await cleanOrphanMediaHandler();

    expect(order).toEqual(['files', 'surveys']);
  });
});
