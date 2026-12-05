/**
 * Copyright 2019 The Ground Authors.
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

import { TestBed } from '@angular/core/testing';
import { initializeApp, provideFirebaseApp } from '@angular/fire/app';
import {
  Auth,
  User as FirebaseUser,
  getAuth,
  provideAuth,
} from '@angular/fire/auth';
import { Firestore } from '@angular/fire/firestore';
import { Router } from '@angular/router';
import { Map as ImmutableMap } from 'immutable';
import { firstValueFrom, of } from 'rxjs';
import { filter } from 'rxjs/operators';

import { AuthService } from 'app/services/auth/auth.service';
import { DataStoreService } from 'app/services/data-store/data-store.service';
import { AclEntry } from 'app/models/acl-entry.model';
import { DataCollectionStrategy, Job } from 'app/models/job.model';
import { Role } from 'app/models/role.model';
import { Survey } from 'app/models/survey.model';
import { User, UserType } from 'app/models/user.model';
import { NavigationService } from 'app/services/navigation/navigation.service';

import { CloudFunctionsService } from '../cloud-functions/cloud-functions.service';
import { SESSION_COOKIE_DURATION_MS } from '@ground/lib';

const SESSION_COOKIE_EXPIRES_AT_KEY = 'sessionCookieExpiresAt';

/** Providers shared by all describe blocks that use a mock Auth. */
function mockAuthProviders(
  mockAuth: Partial<Auth>,
  sessionLoginSpy: jasmine.Spy
) {
  return [
    { provide: Auth, useValue: mockAuth },
    { provide: Firestore, useValue: {} },
    {
      provide: DataStoreService,
      useValue: {
        user$: () =>
          of({
            id: 'user-1',
            email: 'test@test.com',
            displayName: 'Test User',
            isAuthenticated: true,
          } as User),
      },
    },
    { provide: Router, useValue: { events: of() } },
    {
      provide: CloudFunctionsService,
      useValue: {
        sessionLogin: sessionLoginSpy,
        profileRefresh: jasmine.createSpy('profileRefresh').and.resolveTo(),
      },
    },
  ];
}

/** Returns a minimal Auth mock where onAuthStateChanged is a no-op. */
function createMockAuth(onIdTokenChanged: jasmine.Spy): Partial<Auth> {
  return {
    onIdTokenChanged,
    onAuthStateChanged: jasmine
      .createSpy('onAuthStateChanged')
      .and.returnValue(() => {}),
  };
}

describe('AuthService', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [],
      providers: [
        provideFirebaseApp(() =>
          initializeApp({ appId: '123', apiKey: '123' })
        ),
        provideAuth(() => getAuth()),
        { provide: Firestore, useValue: {} },
        { provide: DataStoreService, useValue: { user$: () => of() } },
        { provide: Router, useValue: { events: of() } },
        { provide: CloudFunctionsService, useValue: {} },
      ],
    });
  });

  it('should be created', () => {
    const service: AuthService = TestBed.inject(AuthService);
    expect(service).toBeTruthy();
  });
});

describe('AuthService createSessionCookie()', () => {
  let service: AuthService;
  let sessionLoginSpy: jasmine.Spy;
  const futureExpiry = Date.now() + SESSION_COOKIE_DURATION_MS;

  beforeEach(() => {
    localStorage.clear();

    sessionLoginSpy = jasmine
      .createSpy('sessionLogin')
      .and.resolveTo({ expiresAt: futureExpiry });

    const mockAuth = createMockAuth(
      jasmine.createSpy('onIdTokenChanged').and.returnValue(() => {})
    );

    TestBed.configureTestingModule({
      providers: mockAuthProviders(mockAuth, sessionLoginSpy),
    });

    service = TestBed.inject(AuthService);
  });

  afterEach(() => localStorage.clear());

  it('calls sessionLogin and persists expiresAt in localStorage on first call', async () => {
    await service.createSessionCookie();

    expect(sessionLoginSpy).toHaveBeenCalledTimes(1);
    expect(localStorage.getItem(SESSION_COOKIE_EXPIRES_AT_KEY)).toBe(
      String(futureExpiry)
    );
  });

  it('skips sessionLogin when a valid cookie already exists in localStorage', async () => {
    localStorage.setItem(SESSION_COOKIE_EXPIRES_AT_KEY, String(futureExpiry));

    await service.createSessionCookie();

    expect(sessionLoginSpy).not.toHaveBeenCalled();
  });

  it('calls sessionLogin again when the stored cookie has expired', async () => {
    localStorage.setItem(SESSION_COOKIE_EXPIRES_AT_KEY, String(Date.now() - 1));

    await service.createSessionCookie();

    expect(sessionLoginSpy).toHaveBeenCalledTimes(1);
  });

  it('calls sessionLogin when the stored cookie expires within the refresh buffer', async () => {
    const expiresWithinBuffer = Date.now() + 60 * 1000; // 1 minute from now, within the 5-minute buffer
    localStorage.setItem(
      SESSION_COOKIE_EXPIRES_AT_KEY,
      String(expiresWithinBuffer)
    );

    await service.createSessionCookie();

    expect(sessionLoginSpy).toHaveBeenCalledTimes(1);
  });
});

describe('AuthService session cookie invalidation', () => {
  let service: AuthService;
  let capturedIdTokenCallback: (user: FirebaseUser | null) => void;

  beforeEach(() => {
    localStorage.setItem(
      SESSION_COOKIE_EXPIRES_AT_KEY,
      String(Date.now() + SESSION_COOKIE_DURATION_MS)
    );

    const onIdTokenChangedSpy = jasmine
      .createSpy('onIdTokenChanged')
      .and.callFake((cb: (user: FirebaseUser | null) => void) => {
        capturedIdTokenCallback = cb;
        return () => {};
      });

    const mockAuth = createMockAuth(onIdTokenChangedSpy);

    TestBed.configureTestingModule({
      providers: mockAuthProviders(mockAuth, jasmine.createSpy('sessionLogin')),
    });

    service = TestBed.inject(AuthService);
  });

  afterEach(() => localStorage.clear());

  it('clears localStorage entry when user signs out', () => {
    expect(localStorage.getItem(SESSION_COOKIE_EXPIRES_AT_KEY)).not.toBeNull();

    capturedIdTokenCallback!(null);

    expect(localStorage.getItem(SESSION_COOKIE_EXPIRES_AT_KEY)).toBeNull();
  });

  it('preserves localStorage entry on token refresh for the same user', () => {
    // Spy on callProfileRefresh to prevent it from calling httpsCallable with
    // the mock Functions instance, which would fail with a missing _url error.
    spyOn(service, 'callProfileRefresh').and.resolveTo();

    capturedIdTokenCallback!({ uid: 'user-1' } as FirebaseUser);

    expect(localStorage.getItem(SESSION_COOKIE_EXPIRES_AT_KEY)).not.toBeNull();
  });
});

describe('AuthService isAdmin()', () => {
  let service: AuthService;

  beforeEach(() => {
    const mockAuth = createMockAuth(
      jasmine.createSpy('onIdTokenChanged').and.returnValue(() => {})
    );

    TestBed.configureTestingModule({
      providers: mockAuthProviders(mockAuth, jasmine.createSpy('sessionLogin')),
    });

    service = TestBed.inject(AuthService);
  });

  it('returns true when current user has ADMIN userType', () => {
    service['currentUser'] = new User(
      'uid',
      'admin@example.com',
      true,
      'Admin',
      undefined,
      UserType.ADMIN
    );
    expect(service.isAdmin()).toBeTrue();
  });

  it('returns false when current user has UNDEFINED userType', () => {
    service['currentUser'] = new User(
      'uid',
      'user@example.com',
      true,
      'User',
      undefined,
      UserType.UNDEFINED
    );
    expect(service.isAdmin()).toBeFalse();
  });

  it('returns false when current user has no userType', () => {
    service['currentUser'] = new User('uid', 'user@example.com', true);
    expect(service.isAdmin()).toBeFalse();
  });
});

describe('AuthService with a signed-in user', () => {
  const signedInUser = new User('user-1', 'user@example.com', true, 'User');
  let service: AuthService;
  let emitAuthState: (user: FirebaseUser | null) => void;
  let emitIdToken: (user: FirebaseUser | null) => void;
  let auth: {
    onIdTokenChanged: jasmine.Spy;
    onAuthStateChanged: jasmine.Spy;
    signOut: jasmine.Spy;
  };
  let dataStore: jasmine.SpyObj<DataStoreService>;
  let cloudFunctions: jasmine.SpyObj<CloudFunctionsService>;
  let navigationService: jasmine.SpyObj<NavigationService>;

  beforeEach(() => {
    localStorage.clear();
    auth = {
      onIdTokenChanged: jasmine
        .createSpy('onIdTokenChanged')
        .and.callFake(callback => {
          emitIdToken = callback;
          return () => {};
        }),
      onAuthStateChanged: jasmine
        .createSpy('onAuthStateChanged')
        .and.callFake(next => {
          emitAuthState = next;
          return () => {};
        }),
      signOut: jasmine.createSpy('signOut').and.resolveTo(),
    };
    dataStore = jasmine.createSpyObj<DataStoreService>('DataStoreService', [
      'user$',
      'isPasslisted',
    ]);
    dataStore.user$.and.returnValue(of(signedInUser));
    cloudFunctions = jasmine.createSpyObj<CloudFunctionsService>(
      'CloudFunctionsService',
      ['profileRefresh', 'sessionLogin']
    );
    cloudFunctions.profileRefresh.and.resolveTo();
    navigationService = jasmine.createSpyObj<NavigationService>(
      'NavigationService',
      ['signOut']
    );

    TestBed.configureTestingModule({
      providers: [
        { provide: Auth, useValue: auth },
        { provide: Firestore, useValue: {} },
        { provide: DataStoreService, useValue: dataStore },
        { provide: CloudFunctionsService, useValue: cloudFunctions },
        { provide: NavigationService, useValue: navigationService },
      ],
    });
    service = TestBed.inject(AuthService);
  });

  afterEach(() => localStorage.clear());

  // AngularFire delivers auth state on an async scheduler, so wait for it.
  function nextUser(predicate: (user: User) => boolean): Promise<User> {
    return firstValueFrom(service.getUser$().pipe(filter(predicate)));
  }

  async function signIn(): Promise<void> {
    emitAuthState({ uid: 'user-1' } as FirebaseUser);
    await nextUser(user => user.isAuthenticated);
  }

  it('emits the anonymous user when nobody is signed in', async () => {
    emitAuthState(null);

    const user = await nextUser(() => true);

    expect(user.isAuthenticated).toBeFalse();
    expect(user.email).toBe('nobody');
    expect(service.getCurrentUser()).toBe(user);
    expect(cloudFunctions.profileRefresh).not.toHaveBeenCalled();
  });

  it('refreshes the profile before loading the signed-in user', async () => {
    await signIn();

    expect(cloudFunctions.profileRefresh).toHaveBeenCalledBefore(
      dataStore.user$
    );
    expect(dataStore.user$).toHaveBeenCalledWith('user-1');
    expect(service.getCurrentUser()).toBe(signedInUser);
    expect(await firstValueFrom(service.isAuthenticated$())).toBeTrue();
  });

  it('switches to the anonymous user when the ID token is cleared', async () => {
    await signIn();

    emitIdToken(null);

    expect((await nextUser(user => !user.isAuthenticated)).email).toBe(
      'nobody'
    );
    expect(service.getCurrentUser().isAuthenticated).toBeFalse();
  });

  it('logs failed session logins without storing an expiry', async () => {
    const error = new Error('unavailable');
    cloudFunctions.sessionLogin.and.rejectWith(error);
    spyOn(console, 'error');

    await service.createSessionCookie();

    expect(console.error).toHaveBeenCalledOnceWith(jasmine.any(String), error);
    expect(localStorage.getItem(SESSION_COOKIE_EXPIRES_AT_KEY)).toBeNull();
  });

  it('signs out, then leaves once the user is anonymous', async () => {
    await signIn();
    // Never resolve, so signOut() stops before it reloads the page, which
    // would abort the Karma run.
    navigationService.signOut.and.returnValue(new Promise<boolean>(() => {}));

    void service.signOut();
    await new Promise(resolve => setTimeout(resolve));

    expect(auth.signOut).toHaveBeenCalledTimes(1);
    expect(navigationService.signOut).not.toHaveBeenCalled();

    emitAuthState(null);
    await nextUser(user => !user.isAuthenticated);
    await new Promise(resolve => setTimeout(resolve));

    expect(navigationService.signOut).toHaveBeenCalledTimes(1);
  });

  describe('canManageSurvey()', () => {
    beforeEach(() => (service['currentUser'] = signedInUser));

    for (const [role, expected] of [
      [Role.OWNER, true],
      [Role.SURVEY_ORGANIZER, true],
      [Role.DATA_COLLECTOR, false],
      [Role.VIEWER, false],
    ] as const) {
      it(`returns ${expected} for ${role}`, () => {
        const acl = [
          new AclEntry('other@example.com', Role.OWNER),
          new AclEntry('user@example.com', role),
        ];
        expect(service.canManageSurvey(acl)).toBe(expected);
      });
    }

    it('returns false when the user is not in the ACL', () => {
      expect(
        service.canManageSurvey([new AclEntry('other@example.com', Role.OWNER)])
      ).toBeFalse();
    });
  });

  describe('canUserAddPointsToJob()', () => {
    const predefined = new Job('job1', 0);
    const mixed = new Job(
      'job2',
      1,
      undefined,
      undefined,
      undefined,
      DataCollectionStrategy.MIXED
    );

    function surveyWith(role?: Role): Survey {
      const acl = role ? { 'user@example.com': role } : {};
      return { acl: ImmutableMap<string, Role>(acl) } as unknown as Survey;
    }

    beforeEach(() => (service['currentUser'] = signedInUser));

    for (const [role, job, expected] of [
      [Role.OWNER, predefined, true],
      [Role.SURVEY_ORGANIZER, predefined, true],
      [Role.SURVEY_ORGANIZER, mixed, true],
      [Role.DATA_COLLECTOR, mixed, true],
      [Role.DATA_COLLECTOR, predefined, false],
      [Role.VIEWER, mixed, false],
    ] as const) {
      it(`returns ${expected} for ${role} on a ${job.strategy} job`, () => {
        expect(service.canUserAddPointsToJob(surveyWith(role), job)).toBe(
          expected
        );
      });
    }

    it('returns false when the user is not in the ACL', () => {
      expect(service.canUserAddPointsToJob(surveyWith(), mixed)).toBeFalse();
    });

    it('returns false before the user has loaded', () => {
      service['currentUser'] = undefined as unknown as User;
      expect(
        service.canUserAddPointsToJob(surveyWith(Role.OWNER), mixed)
      ).toBeFalse();
    });
  });
});
