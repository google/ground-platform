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

import { newDocumentSnapshot } from '@ground/lib/testing/firestore';
import { registry } from '@ground/lib';
import { GroundProtos } from '@ground/proto';
import * as adminAuth from 'firebase-admin/auth';
import type { Auth, DecodedIdToken } from 'firebase-admin/auth';
import { Request } from 'firebase-functions/v2/https';
import {
  canExport,
  canImport,
  getAuthBearer,
  getDecodedIdToken,
  hasOrganizerRole,
} from './auth';

import Pb = GroundProtos.ground.v1beta1;
const s = registry.getFieldIds(Pb.Survey);

describe('auth', () => {
  const request = (headers: object = {}, cookies?: object) =>
    ({ headers, cookies }) as unknown as Request;

  describe('getAuthBearer()', () => {
    it('returns the token from a Bearer authorization header', () => {
      expect(getAuthBearer(request({ authorization: 'Bearer abc' }))).toBe(
        'abc'
      );
    });

    it('returns undefined for missing or non-Bearer headers', () => {
      expect(getAuthBearer(request())).toBeUndefined();
      expect(
        getAuthBearer(request({ authorization: 'Basic abc' }))
      ).toBeUndefined();
    });
  });

  describe('getDecodedIdToken()', () => {
    const user = { uid: 'user1' } as DecodedIdToken;
    let verifyIdToken: jasmine.Spy;
    let verifySessionCookie: jasmine.Spy;

    beforeEach(() => {
      verifyIdToken = jasmine.createSpy('verifyIdToken').and.resolveTo(user);
      verifySessionCookie = jasmine
        .createSpy('verifySessionCookie')
        .and.resolveTo(user);
      spyOn(adminAuth, 'getAuth').and.returnValue({
        verifyIdToken,
        verifySessionCookie,
      } as unknown as Auth);
    });

    it('verifies the bearer token, preferring it over a session cookie', async () => {
      const token = await getDecodedIdToken(
        request({ authorization: 'Bearer abc' }, { __session: 'cookie' })
      );

      expect(token).toBe(user);
      expect(verifyIdToken).toHaveBeenCalledOnceWith('abc');
      expect(verifySessionCookie).not.toHaveBeenCalled();
    });

    it('verifies the session cookie, checking whether it was revoked', async () => {
      const token = await getDecodedIdToken(
        request({}, { __session: 'cookie' })
      );

      expect(token).toBe(user);
      expect(verifySessionCookie).toHaveBeenCalledOnceWith('cookie', true);
    });

    it('returns undefined without credentials', async () => {
      expect(await getDecodedIdToken(request())).toBeUndefined();
      expect(await getDecodedIdToken(request({}, {}))).toBeUndefined();
    });
  });

  describe('permissions', () => {
    const organizer = { uid: 'o', email: 'organizer@test.it' };
    const collector = { uid: 'c', email: 'collector@test.it' };
    const viewer = { uid: 'v', email: 'viewer@test.it' };
    const outsider = { uid: 'x', email: 'outsider@test.it' };
    const noEmail = { uid: 'n' };

    const survey = (generalAccess = Pb.Survey.GeneralAccess.RESTRICTED) =>
      newDocumentSnapshot({
        [s.acl]: {
          [organizer.email]: Pb.Role.SURVEY_ORGANIZER,
          [collector.email]: Pb.Role.DATA_COLLECTOR,
          [viewer.email]: Pb.Role.VIEWER,
        },
        [s.generalAccess]: generalAccess,
      });
    const as = (user: object) => user as DecodedIdToken;

    it('treats only survey organizers as organizers', () => {
      expect(hasOrganizerRole(as(organizer), survey())).toBeTrue();
      for (const user of [collector, viewer, outsider, noEmail]) {
        expect(hasOrganizerRole(as(user), survey()))
          .withContext(JSON.stringify(user))
          .toBeFalse();
      }
    });

    it('lets only organizers import', () => {
      expect(canImport(as(organizer), survey())).toBeTrue();
      expect(canImport(as(collector), survey())).toBeFalse();
    });

    it('lets anyone with a role export restricted surveys', () => {
      for (const user of [organizer, collector, viewer]) {
        expect(canExport(as(user), survey()))
          .withContext(user.email)
          .toBeTrue();
      }
      expect(canExport(as(outsider), survey())).toBeFalse();
      expect(canExport(as(noEmail), survey())).toBeFalse();
    });

    it('lets anyone export unlisted and public surveys', () => {
      for (const access of [
        Pb.Survey.GeneralAccess.UNLISTED,
        Pb.Survey.GeneralAccess.PUBLIC,
      ]) {
        expect(canExport(as(outsider), survey(access)))
          .withContext(String(access))
          .toBeTrue();
      }
    });

    it('denies everything on a survey without an ACL', () => {
      const noAcl = newDocumentSnapshot({});
      expect(hasOrganizerRole(as(organizer), noAcl)).toBeFalse();
      expect(canExport(as(organizer), noAcl)).toBeFalse();
    });
  });
});
