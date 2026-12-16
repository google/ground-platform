/**
 * Copyright 2026 The Ground Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the 'License');
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an 'AS IS' BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import {
  createMockFirestore,
  stubAdminApi,
} from '@ground/lib/testing/firestore';
import { Firestore } from 'firebase-admin/firestore';
import { cleanOrphanMediaHandler } from './clean-orphan-media';
import * as context from './common/context';

describe('cleanOrphanMedia()', () => {
  let mockFirestore: Firestore;
  let deletedPaths: string[];

  beforeEach(() => {
    mockFirestore = createMockFirestore();
    stubAdminApi(mockFirestore);
    deletedPaths = [];
    spyOn(console, 'log');
  });

  function installFiles(paths: string[]) {
    const files = paths.map(name => ({
      name,
      delete: () => {
        deletedPaths.push(name);
        return Promise.resolve();
      },
    }));
    const getFiles = jasmine
      .createSpy('getFiles')
      .and.returnValue(Promise.resolve([files]));
    spyOn(context, 'getStorageBucket').and.returnValue({ getFiles } as any);
    return getFiles;
  }

  async function createSurveys(...surveyIds: string[]) {
    for (const id of surveyIds) {
      await mockFirestore.doc(`surveys/${id}`).set({});
    }
  }

  it('lists only the media of surveys', async () => {
    const getFiles = installFiles([]);

    await cleanOrphanMediaHandler();

    expect(getFiles).toHaveBeenCalledOnceWith({
      prefix: 'user-media/surveys/',
    });
  });

  it('deletes media of deleted surveys and keeps media of live surveys', async () => {
    await createSurveys('live');
    installFiles([
      'user-media/surveys/live/submissions/a.jpg',
      'user-media/surveys/deleted/submissions/b.jpg',
      'user-media/surveys/deleted/submissions/c.jpg',
    ]);

    await cleanOrphanMediaHandler();

    expect(deletedPaths).toEqual([
      'user-media/surveys/deleted/submissions/b.jpg',
      'user-media/surveys/deleted/submissions/c.jpg',
    ]);
  });

  it('keeps media of every live survey, and surveys without media', async () => {
    await createSurveys('live', 'otherLive', 'withoutMedia');
    installFiles([
      'user-media/surveys/live/submissions/a.jpg',
      'user-media/surveys/live/submissions/b.jpg',
      'user-media/surveys/otherLive/submissions/c.jpg',
    ]);

    await cleanOrphanMediaHandler();

    expect(deletedPaths).toEqual([]);
  });

  it('deletes nothing when there is no media', async () => {
    await createSurveys('live');
    installFiles([]);

    await cleanOrphanMediaHandler();

    expect(deletedPaths).toEqual([]);
  });

  it('ignores files not nested under a survey id', async () => {
    installFiles(['user-media/surveys/stray.jpg']);

    await cleanOrphanMediaHandler();

    expect(deletedPaths).toEqual([]);
  });

  it('deletes media with an empty survey id', async () => {
    installFiles(['user-media/surveys//a.jpg']);

    await cleanOrphanMediaHandler();

    expect(deletedPaths).toEqual(['user-media/surveys//a.jpg']);
  });

  it('deletes the media of many deleted surveys', async () => {
    const deletedIds = Array.from({ length: 500 }, (_, i) => `deleted${i}`);
    await createSurveys('live');
    installFiles([
      ...deletedIds.map(id => `user-media/surveys/${id}/a.jpg`),
      'user-media/surveys/live/a.jpg',
    ]);

    await cleanOrphanMediaHandler();

    expect(deletedPaths).toEqual(
      deletedIds.map(id => `user-media/surveys/${id}/a.jpg`)
    );
  });
});
