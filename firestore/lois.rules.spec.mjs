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
  DATA_VISIBILITY,
  GENERAL_ACCESS,
  LOI,
  LOI_SOURCE,
  ORGANIZER,
  OTHER_COLLECTOR,
  OUTSIDER,
  ROLE,
  VIEWER,
  clearDocs,
  createDoc,
  deleteDocAs,
  getDocAs,
  makeSurvey,
  mergeDoc,
  overwriteDoc,
  queryAs,
  seedDoc,
  tokenFor,
  where,
} from './rules-test-helpers.mjs';

const ACL = {
  [ORGANIZER.email]: ROLE.SURVEY_ORGANIZER,
  [COLLECTOR.email]: ROLE.DATA_COLLECTOR,
  [OTHER_COLLECTOR.email]: ROLE.DATA_COLLECTOR,
  [VIEWER.email]: ROLE.VIEWER,
};

function makeLoi(ownerId, source = LOI_SOURCE.FIELD_DATA) {
  return {
    [LOI.JOB_ID]: 'job-1',
    [LOI.OWNER_ID]: ownerId,
    [LOI.SOURCE]: source,
  };
}

// Data collectors only see their own data in `restricted`, and everyone's in
// `shared`.
const RESTRICTED = 'surveys/restricted/lois';
const SHARED = 'surveys/shared/lois';

describe('firestore.rules LOIs', () => {
  beforeEach(async () => {
    await clearDocs();
    await seedDoc('surveys/restricted', makeSurvey({ acl: ACL }));
    await seedDoc(
      'surveys/shared',
      makeSurvey({
        acl: ACL,
        dataVisibility: DATA_VISIBILITY.ALL_SURVEY_PARTICIPANTS,
      })
    );
    await seedDoc(
      'surveys/public',
      makeSurvey({ acl: ACL, generalAccess: GENERAL_ACCESS.PUBLIC })
    );
    for (const lois of [RESTRICTED, SHARED]) {
      await seedDoc(`${lois}/collector-loi`, makeLoi(COLLECTOR.uid));
      await seedDoc(
        `${lois}/imported-loi`,
        makeLoi(ORGANIZER.uid, LOI_SOURCE.IMPORTED)
      );
    }
  });

  describe('create', () => {
    it('allows data collectors and organizers to add their own LOIs', async () => {
      for (const user of [COLLECTOR, ORGANIZER]) {
        const res = await createDoc(
          RESTRICTED,
          `new-${user.uid}`,
          makeLoi(user.uid),
          tokenFor(user)
        );
        expect(res.status).withContext(user.email).toBe(200);
      }
    });

    it('rejects adding an LOI owned by someone else', async () => {
      const res = await createDoc(
        RESTRICTED,
        'new',
        makeLoi(OTHER_COLLECTOR.uid),
        tokenFor(COLLECTOR)
      );
      expect(res.status).toBe(403);
    });

    it('rejects viewers and users without a role', async () => {
      for (const user of [VIEWER, OUTSIDER]) {
        const res = await createDoc(
          RESTRICTED,
          'new',
          makeLoi(user.uid),
          tokenFor(user)
        );
        expect(res.status).withContext(user.email).toBe(403);
      }
    });

    it('allows any signed in user to add LOIs to public surveys', async () => {
      const res = await createDoc(
        'surveys/public/lois',
        'new',
        makeLoi(OUTSIDER.uid),
        tokenFor(OUTSIDER)
      );
      expect(res.status).toBe(200);
    });

    it('rejects unauthenticated users', async () => {
      const res = await createDoc('surveys/public/lois', 'new', makeLoi(''));
      expect(res.status).toBe(403);
    });
  });

  describe('get', () => {
    it('allows owners to read their own LOIs', async () => {
      const res = await getDocAs(
        `${RESTRICTED}/collector-loi`,
        tokenFor(COLLECTOR)
      );
      expect(res.status).toBe(200);
    });

    it("rejects other data collectors reading a collector's LOI", async () => {
      const res = await getDocAs(
        `${RESTRICTED}/collector-loi`,
        tokenFor(OTHER_COLLECTOR)
      );
      expect(res.status).toBe(403);
    });

    it("allows everyone in the survey to read others' LOIs when data is shared", async () => {
      for (const user of [OTHER_COLLECTOR, VIEWER]) {
        const res = await getDocAs(`${SHARED}/collector-loi`, tokenFor(user));
        expect(res.status).withContext(user.email).toBe(200);
      }
    });

    it('rejects users without a role and unauthenticated users', async () => {
      const outsiderRes = await getDocAs(
        `${SHARED}/collector-loi`,
        tokenFor(OUTSIDER)
      );
      expect(outsiderRes.status).toBe(403);
      const anonRes = await getDocAs(`${SHARED}/collector-loi`);
      expect(anonRes.status).toBe(403);
    });
  });

  describe('list', () => {
    const imported = where([LOI.SOURCE], 'EQUAL', LOI_SOURCE.IMPORTED);
    const fieldData = where([LOI.SOURCE], 'EQUAL', LOI_SOURCE.FIELD_DATA);
    const ownedBy = user => where([LOI.OWNER_ID], 'EQUAL', user.uid);

    it('allows data collectors to list imported LOIs and their own', async () => {
      expect(
        await queryAs(
          'surveys/restricted',
          'lois',
          [imported],
          tokenFor(OTHER_COLLECTOR)
        )
      ).toEqual(['imported-loi']);
      expect(
        await queryAs(
          'surveys/restricted',
          'lois',
          [fieldData, ownedBy(COLLECTOR)],
          tokenFor(COLLECTOR)
        )
      ).toEqual(['collector-loi']);
    });

    it("rejects data collectors listing others' LOIs", async () => {
      const ids = await queryAs(
        'surveys/restricted',
        'lois',
        [fieldData],
        tokenFor(OTHER_COLLECTOR)
      );
      expect(ids).toBeNull();
    });

    it('allows organizers to list all LOIs', async () => {
      const ids = await queryAs(
        'surveys/restricted',
        'lois',
        [],
        tokenFor(ORGANIZER)
      );
      expect(ids).toEqual(['collector-loi', 'imported-loi']);
    });

    it('allows everyone in the survey to list all LOIs when data is shared', async () => {
      const ids = await queryAs('surveys/shared', 'lois', [], tokenFor(VIEWER));
      expect(ids).toEqual(['collector-loi', 'imported-loi']);
    });

    it('rejects users without a role', async () => {
      const ids = await queryAs(
        'surveys/restricted',
        'lois',
        [imported],
        tokenFor(OUTSIDER)
      );
      expect(ids).toBeNull();
    });
  });

  describe('update', () => {
    const edit = { 8: 'custom tag' };

    it('allows the owner and organizers', async () => {
      for (const user of [COLLECTOR, ORGANIZER]) {
        const res = await mergeDoc(
          `${RESTRICTED}/collector-loi`,
          edit,
          tokenFor(user)
        );
        expect(res.status).withContext(user.email).toBe(200);
      }
    });

    it('rejects other data collectors, even when data is shared', async () => {
      const res = await mergeDoc(
        `${SHARED}/collector-loi`,
        edit,
        tokenFor(OTHER_COLLECTOR)
      );
      expect(res.status).toBe(403);
    });

    it('rejects owners who can no longer collect data', async () => {
      await seedDoc(`${RESTRICTED}/viewer-loi`, makeLoi(VIEWER.uid));
      const res = await mergeDoc(
        `${RESTRICTED}/viewer-loi`,
        edit,
        tokenFor(VIEWER)
      );
      expect(res.status).toBe(403);
    });

    it('rejects data collectors editing imported LOIs', async () => {
      const res = await mergeDoc(
        `${RESTRICTED}/imported-loi`,
        edit,
        tokenFor(COLLECTOR)
      );
      expect(res.status).toBe(403);
    });

    it('allows overwriting an LOI that keeps its owner_id', async () => {
      const res = await overwriteDoc(
        `${RESTRICTED}/collector-loi`,
        { ...makeLoi(COLLECTOR.uid), ...edit },
        tokenFor(ORGANIZER)
      );
      expect(res.status).toBe(200);
    });

    it('rejects data collectors reassigning or removing owner_id', async () => {
      const path = `${RESTRICTED}/collector-loi`;
      const token = tokenFor(COLLECTOR);
      const withoutOwner = {
        ...makeLoi(COLLECTOR.uid),
        [LOI.OWNER_ID]: undefined,
      };

      for (const [what, write] of [
        [
          'merge',
          () => mergeDoc(path, { [LOI.OWNER_ID]: OTHER_COLLECTOR.uid }, token),
        ],
        [
          'overwrite',
          () => overwriteDoc(path, makeLoi(OTHER_COLLECTOR.uid), token),
        ],
        ['remove', () => overwriteDoc(path, withoutOwner, token)],
      ]) {
        expect((await write()).status)
          .withContext(what)
          .toBe(403);
      }
    });

    it('rejects organizers reassigning an LOI', async () => {
      const res = await mergeDoc(
        `${RESTRICTED}/collector-loi`,
        { [LOI.OWNER_ID]: OTHER_COLLECTOR.uid },
        tokenFor(ORGANIZER)
      );
      expect(res.status).toBe(403);
    });
  });

  describe('delete', () => {
    it('allows owners to delete their own LOIs', async () => {
      const res = await deleteDocAs(
        `${RESTRICTED}/collector-loi`,
        tokenFor(COLLECTOR)
      );
      expect(res.status).toBe(200);
    });

    it("rejects other data collectors deleting a collector's LOI", async () => {
      const res = await deleteDocAs(
        `${SHARED}/collector-loi`,
        tokenFor(OTHER_COLLECTOR)
      );
      expect(res.status).toBe(403);
    });

    it('rejects deleting an imported LOI as its owner unless an organizer', async () => {
      // The importer owns imported LOIs, but losing the organizer role should
      // also remove their ability to delete them.
      await seedDoc(
        `${RESTRICTED}/collector-imported-loi`,
        makeLoi(COLLECTOR.uid, LOI_SOURCE.IMPORTED)
      );
      const res = await deleteDocAs(
        `${RESTRICTED}/collector-imported-loi`,
        tokenFor(COLLECTOR)
      );
      expect(res.status).toBe(403);
    });

    it('allows organizers to delete any LOI, including imported ones', async () => {
      for (const id of ['collector-loi', 'imported-loi']) {
        const res = await deleteDocAs(
          `${RESTRICTED}/${id}`,
          tokenFor(ORGANIZER)
        );
        expect(res.status).withContext(id).toBe(200);
      }
    });
  });
});
