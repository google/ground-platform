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
  OUTSIDER,
  clearDocs,
  createDoc,
  deleteDocAs,
  getDocAs,
  mergeDoc,
  queryAs,
  seedDoc,
  tokenFor,
} from './rules-test-helpers.mjs';

describe('firestore.rules users, passlist and config', () => {
  beforeEach(async () => {
    await clearDocs();
    await seedDoc(`users/${COLLECTOR.uid}`, {
      email: COLLECTOR.email,
      displayName: COLLECTOR.name,
    });
    await seedDoc(`passlist/${COLLECTOR.email}`, {});
    await seedDoc('passlist/@ground.test', {});
    await seedDoc('passlist/someone@elsewhere.test', {});
    await seedDoc('passlist/@corp.example', {});
    await seedDoc('config/tos', { text: 'Terms' });
  });

  describe('users', () => {
    it("allows signed in users to read another user's profile", async () => {
      const res = await getDocAs(`users/${COLLECTOR.uid}`, tokenFor(OUTSIDER));
      expect(res.status).toBe(200);
    });

    it('rejects listing profiles and unauthenticated reads', async () => {
      expect(await queryAs('', 'users', [], tokenFor(OUTSIDER))).toBeNull();
      expect((await getDocAs(`users/${COLLECTOR.uid}`)).status).toBe(403);
    });

    it('rejects users writing their own profile', async () => {
      // Profiles are written by the profile-refresh function, which bypasses
      // the rules.
      const token = tokenFor(COLLECTOR);
      const path = `users/${COLLECTOR.uid}`;
      expect((await mergeDoc(path, { userType: 'ADMIN' }, token)).status).toBe(
        403
      );
      expect((await deleteDocAs(path, token)).status).toBe(403);
      expect(
        (await createDoc('users', OUTSIDER.uid, {}, tokenFor(OUTSIDER))).status
      ).toBe(403);
    });
  });

  describe('passlist', () => {
    it("allows users to read their own email's and domain's entries", async () => {
      const token = tokenFor(COLLECTOR);
      expect(
        (await getDocAs(`passlist/${COLLECTOR.email}`, token)).status
      ).toBe(200);
      expect((await getDocAs('passlist/@ground.test', token)).status).toBe(200);
    });

    it("rejects reading other users' and domains' entries", async () => {
      const token = tokenFor(COLLECTOR);
      expect(
        (await getDocAs('passlist/someone@elsewhere.test', token)).status
      ).toBe(403);
      expect((await getDocAs('passlist/@corp.example', token)).status).toBe(
        403
      );
    });

    it('rejects listing, unauthenticated reads and writes', async () => {
      expect(await queryAs('', 'passlist', [], tokenFor(COLLECTOR))).toBeNull();
      expect((await getDocAs(`passlist/${COLLECTOR.email}`)).status).toBe(403);
      expect(
        (await createDoc('passlist', OUTSIDER.email, {}, tokenFor(OUTSIDER)))
          .status
      ).toBe(403);
    });
  });

  describe('config', () => {
    it('allows signed in users to read config', async () => {
      expect((await getDocAs('config/tos', tokenFor(OUTSIDER))).status).toBe(
        200
      );
    });

    it('rejects unauthenticated reads and all writes', async () => {
      expect((await getDocAs('config/tos')).status).toBe(403);
      expect(
        (await mergeDoc('config/tos', { text: 'x' }, tokenFor(COLLECTOR)))
          .status
      ).toBe(403);
    });
  });
});
