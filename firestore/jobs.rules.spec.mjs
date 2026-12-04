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
  COLLECTOR,
  GENERAL_ACCESS,
  ORGANIZER,
  OUTSIDER,
  ROLE,
  VIEWER,
  clearDocs,
  createDoc,
  deleteDocAs,
  getDocAs,
  makeSurvey,
  mergeDoc,
  queryAs,
  seedDoc,
  tokenFor,
} from './rules-test-helpers.mjs';

const ACL = {
  [ORGANIZER.email]: ROLE.SURVEY_ORGANIZER,
  [COLLECTOR.email]: ROLE.DATA_COLLECTOR,
  [VIEWER.email]: ROLE.VIEWER,
};

const job = { 1: 'job-1', 3: 'Trees' };

describe('firestore.rules jobs', () => {
  beforeEach(async () => {
    await clearDocs();
    await seedDoc('surveys/restricted', makeSurvey({ acl: ACL }));
    await seedDoc(
      'surveys/unlisted',
      makeSurvey({ acl: ACL, generalAccess: GENERAL_ACCESS.UNLISTED })
    );
    await seedDoc('surveys/restricted/jobs/job-1', job);
    await seedDoc('surveys/unlisted/jobs/job-1', job);
  });

  describe('read', () => {
    it('allows anyone who can view the survey', async () => {
      for (const user of [ORGANIZER, COLLECTOR, VIEWER]) {
        const res = await getDocAs(
          'surveys/restricted/jobs/job-1',
          tokenFor(user)
        );
        expect(res.status).withContext(user.email).toBe(200);
      }
      const ids = await queryAs(
        'surveys/unlisted',
        'jobs',
        [],
        tokenFor(OUTSIDER)
      );
      expect(ids).toEqual(['job-1']);
    });

    it('rejects users who cannot view the survey', async () => {
      const outsiderRes = await getDocAs(
        'surveys/restricted/jobs/job-1',
        tokenFor(OUTSIDER)
      );
      expect(outsiderRes.status).toBe(403);
      expect(
        await queryAs('surveys/restricted', 'jobs', [], tokenFor(OUTSIDER))
      ).toBeNull();
      const anonRes = await getDocAs('surveys/unlisted/jobs/job-1');
      expect(anonRes.status).toBe(403);
    });
  });

  describe('write', () => {
    it('allows survey organizers to create, update and delete jobs', async () => {
      const token = tokenFor(ORGANIZER);
      const jobs = 'surveys/restricted/jobs';
      expect((await createDoc(jobs, 'job-2', job, token)).status).toBe(200);
      expect(
        (await mergeDoc(`${jobs}/job-2`, { 3: 'Rivers' }, token)).status
      ).toBe(200);
      expect((await deleteDocAs(`${jobs}/job-2`, token)).status).toBe(200);
    });

    it('rejects everyone else, including on unlisted surveys', async () => {
      for (const user of [COLLECTOR, VIEWER, OUTSIDER]) {
        const token = tokenFor(user);
        for (const survey of ['restricted', 'unlisted']) {
          const jobs = `surveys/${survey}/jobs`;
          const context = `${user.email} on ${survey}`;
          expect((await createDoc(jobs, 'job-2', job, token)).status)
            .withContext(context)
            .toBe(403);
          expect(
            (await mergeDoc(`${jobs}/job-1`, { 3: 'Rivers' }, token)).status
          )
            .withContext(context)
            .toBe(403);
          expect((await deleteDocAs(`${jobs}/job-1`, token)).status)
            .withContext(context)
            .toBe(403);
        }
      }
    });
  });
});
