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
import * as adminAuth from 'firebase-admin/auth';
import type { Auth, UserRecord } from 'firebase-admin/auth';
import { Firestore } from 'firebase-admin/firestore';
import { CallableRequest, HttpsError } from 'firebase-functions/v2/https';
import { resetDatastore } from './common/context';
import { handleProfileRefresh } from './profile-refresh';

describe('handleProfileRefresh()', () => {
  let mockFirestore: Firestore;
  let getUser: jasmine.Spy;

  const request = (uid?: string) =>
    (uid ? { auth: { uid, token: { uid } } } : {}) as CallableRequest<
      string | HttpsError
    >;

  beforeEach(() => {
    mockFirestore = createMockFirestore();
    stubAdminApi(mockFirestore);
    resetDatastore();
    getUser = jasmine.createSpy('getUser').and.resolveTo({
      uid: 'user1',
      email: 'user1@test.it',
      displayName: 'User One',
      photoURL: 'https://lh3.googleusercontent.com/a/photo=s96-c',
    } as UserRecord);
    spyOn(adminAuth, 'getAuth').and.returnValue({
      getUser,
    } as unknown as Auth);
  });

  it("stores the caller's profile, without the photo size suffix", async () => {
    const result = await handleProfileRefresh(request('user1'));

    expect(result).toBe('OK');
    expect(getUser).toHaveBeenCalledOnceWith('user1');
    expect((await mockFirestore.doc('users/user1').get()).data()).toEqual({
      email: 'user1@test.it',
      displayName: 'User One',
      photoURL: 'https://lh3.googleusercontent.com/a/photo',
    });
  });

  it('keeps other fields of an existing profile', async () => {
    await mockFirestore.doc('users/user1').set({ userType: 'ADMIN' });

    await handleProfileRefresh(request('user1'));

    expect((await mockFirestore.doc('users/user1').get()).data()).toEqual(
      jasmine.objectContaining({ userType: 'ADMIN', email: 'user1@test.it' })
    );
  });

  it('rejects unauthenticated callers without writing anything', async () => {
    const result = await handleProfileRefresh(request());

    expect(result).toEqual(jasmine.any(HttpsError));
    expect((result as HttpsError).code).toBe('unauthenticated');
    expect(getUser).not.toHaveBeenCalled();
  });
});
