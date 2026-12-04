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
  SURVEY,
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
  where,
} from './rules-test-helpers.mjs';

const ADMIN = {
  uid: 'uidAdmin',
  email: 'admin@ground.test',
  name: 'Admin',
};

const ACL = {
  [ORGANIZER.email]: ROLE.SURVEY_ORGANIZER,
  [COLLECTOR.email]: ROLE.DATA_COLLECTOR,
  [VIEWER.email]: ROLE.VIEWER,
};

describe('firestore.rules surveys', () => {
  beforeEach(async () => {
    await clearDocs();
    await seedDoc(`users/${ADMIN.uid}`, { userType: 'ADMIN' });
    await seedDoc('surveys/restricted', makeSurvey({ acl: ACL }));
    await seedDoc(
      'surveys/unlisted',
      makeSurvey({ acl: ACL, generalAccess: GENERAL_ACCESS.UNLISTED })
    );
    await seedDoc(
      'surveys/public',
      makeSurvey({ acl: ACL, generalAccess: GENERAL_ACCESS.PUBLIC })
    );
  });

  describe('get', () => {
    it('allows users with any role to read a restricted survey', async () => {
      for (const user of [ORGANIZER, COLLECTOR, VIEWER]) {
        const res = await getDocAs('surveys/restricted', tokenFor(user));
        expect(res.status).withContext(user.email).toBe(200);
      }
    });

    it('rejects users without a role reading a restricted survey', async () => {
      const res = await getDocAs('surveys/restricted', tokenFor(OUTSIDER));
      expect(res.status).toBe(403);
    });

    it('allows any signed in user to read unlisted and public surveys', async () => {
      for (const id of ['unlisted', 'public']) {
        const res = await getDocAs(`surveys/${id}`, tokenFor(OUTSIDER));
        expect(res.status).withContext(id).toBe(200);
      }
    });

    it('rejects unauthenticated reads, even of public surveys', async () => {
      for (const id of ['restricted', 'unlisted', 'public']) {
        const res = await getDocAs(`surveys/${id}`);
        expect(res.status).withContext(id).toBe(403);
      }
    });
  });

  describe('list', () => {
    const byRole = user =>
      where([SURVEY.ACL, user.email], 'IN', [
        ROLE.VIEWER,
        ROLE.DATA_COLLECTOR,
        ROLE.SURVEY_ORGANIZER,
      ]);
    const byAccess = access => where([SURVEY.GENERAL_ACCESS], 'EQUAL', access);

    it('allows listing the surveys the user has a role in', async () => {
      const ids = await queryAs(
        '',
        'surveys',
        [byRole(COLLECTOR)],
        tokenFor(COLLECTOR)
      );
      expect(ids).toEqual(['public', 'restricted', 'unlisted']);
    });

    it('allows any signed in user to list public surveys', async () => {
      const ids = await queryAs(
        '',
        'surveys',
        [byAccess(GENERAL_ACCESS.PUBLIC)],
        tokenFor(OUTSIDER)
      );
      expect(ids).toEqual(['public']);
    });

    it('rejects listing unlisted surveys without a role filter', async () => {
      const ids = await queryAs(
        '',
        'surveys',
        [byAccess(GENERAL_ACCESS.UNLISTED)],
        tokenFor(OUTSIDER)
      );
      expect(ids).toBeNull();
    });

    it('rejects unfiltered queries', async () => {
      expect(await queryAs('', 'surveys', [], tokenFor(OUTSIDER))).toBeNull();
      expect(await queryAs('', 'surveys', [], tokenFor(ORGANIZER))).toBeNull();
    });

    it('rejects unauthenticated queries for public surveys', async () => {
      const ids = await queryAs('', 'surveys', [
        byAccess(GENERAL_ACCESS.PUBLIC),
      ]);
      expect(ids).toBeNull();
    });
  });

  describe('create', () => {
    const newSurvey = (owner, generalAccess = GENERAL_ACCESS.RESTRICTED) =>
      makeSurvey({
        acl: { [owner.email]: ROLE.SURVEY_ORGANIZER },
        generalAccess,
      });

    it('allows users whose email is on the passlist', async () => {
      await seedDoc(`passlist/${OUTSIDER.email}`, {});
      const res = await createDoc(
        'surveys',
        'new',
        newSurvey(OUTSIDER),
        tokenFor(OUTSIDER)
      );
      expect(res.status).toBe(200);
    });

    it('allows users whose email domain is on the passlist', async () => {
      await seedDoc(`passlist/@${OUTSIDER.email.split('@')[1]}`, {});
      const res = await createDoc(
        'surveys',
        'new',
        newSurvey(OUTSIDER),
        tokenFor(OUTSIDER)
      );
      expect(res.status).toBe(200);
    });

    it('rejects users who are not on the passlist', async () => {
      await seedDoc(`passlist/${ORGANIZER.email}`, {});
      const res = await createDoc(
        'surveys',
        'new',
        newSurvey(OUTSIDER),
        tokenFor(OUTSIDER)
      );
      expect(res.status).toBe(403);
    });

    it('rejects unauthenticated users', async () => {
      const res = await createDoc('surveys', 'new', newSurvey(OUTSIDER));
      expect(res.status).toBe(403);
    });

    it('allows only admins to create public surveys', async () => {
      await seedDoc(`passlist/${OUTSIDER.email}`, {});
      await seedDoc(`passlist/${ADMIN.email}`, {});

      const userRes = await createDoc(
        'surveys',
        'new-public',
        newSurvey(OUTSIDER, GENERAL_ACCESS.PUBLIC),
        tokenFor(OUTSIDER)
      );
      expect(userRes.status).toBe(403);

      const adminRes = await createDoc(
        'surveys',
        'new-public',
        newSurvey(ADMIN, GENERAL_ACCESS.PUBLIC),
        tokenFor(ADMIN)
      );
      expect(adminRes.status).toBe(200);
    });
  });

  describe('update', () => {
    const rename = { 2: 'Renamed survey' };

    it('allows survey organizers', async () => {
      const res = await mergeDoc(
        'surveys/restricted',
        rename,
        tokenFor(ORGANIZER)
      );
      expect(res.status).toBe(200);
    });

    it('rejects data collectors, viewers and users without a role', async () => {
      for (const user of [COLLECTOR, VIEWER, OUTSIDER]) {
        const res = await mergeDoc(
          'surveys/restricted',
          rename,
          tokenFor(user)
        );
        expect(res.status).withContext(user.email).toBe(403);
      }
    });

    it('rejects granting yourself a role', async () => {
      const res = await mergeDoc(
        'surveys/unlisted',
        {
          [SURVEY.ACL]: { ...ACL, [OUTSIDER.email]: ROLE.SURVEY_ORGANIZER },
        },
        tokenFor(OUTSIDER)
      );
      expect(res.status).toBe(403);
    });

    it('allows only admins to make a survey public', async () => {
      const makePublic = { [SURVEY.GENERAL_ACCESS]: GENERAL_ACCESS.PUBLIC };

      const organizerRes = await mergeDoc(
        'surveys/restricted',
        makePublic,
        tokenFor(ORGANIZER)
      );
      expect(organizerRes.status).toBe(403);

      await seedDoc(
        'surveys/admin-owned',
        makeSurvey({ acl: { [ADMIN.email]: ROLE.SURVEY_ORGANIZER } })
      );
      const adminRes = await mergeDoc(
        'surveys/admin-owned',
        makePublic,
        tokenFor(ADMIN)
      );
      expect(adminRes.status).toBe(200);
    });

    it('rejects admins who are not organizers of the survey', async () => {
      const res = await mergeDoc('surveys/restricted', rename, tokenFor(ADMIN));
      expect(res.status).toBe(403);
    });
  });

  describe('delete', () => {
    it('allows survey organizers', async () => {
      const res = await deleteDocAs('surveys/restricted', tokenFor(ORGANIZER));
      expect(res.status).toBe(200);
    });

    it('rejects data collectors, viewers and users without a role', async () => {
      for (const user of [COLLECTOR, VIEWER, OUTSIDER]) {
        const res = await deleteDocAs('surveys/unlisted', tokenFor(user));
        expect(res.status).withContext(user.email).toBe(403);
      }
    });
  });
});
