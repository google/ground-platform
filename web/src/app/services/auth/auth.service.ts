/**
 * Copyright 2019 The Ground Authors.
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

import '@angular/localize/init';

import {
  Injectable,
  Injector,
  NgZone,
  runInInjectionContext,
} from '@angular/core';
import {
  Auth,
  User as FirebaseUser,
  GoogleAuthProvider,
  authState,
  signInWithPopup,
  signOut,
} from '@angular/fire/auth';
import {
  Firestore,
  clearIndexedDbPersistence,
  terminate,
} from '@angular/fire/firestore';
import { Observable, Subject, firstValueFrom, from } from 'rxjs';
import { filter, map, mergeWith, shareReplay, switchMap } from 'rxjs/operators';

import { AclEntry } from 'app/models/acl-entry.model';
import { DataCollectionStrategy, Job } from 'app/models/job.model';
import { Role } from 'app/models/role.model';
import { Survey } from 'app/models/survey.model';
import { User, UserType } from 'app/models/user.model';
import { DataStoreService } from 'app/services/data-store/data-store.service';
import { NavigationService } from 'app/services/navigation/navigation.service';
import { CloudFunctionsService } from '../cloud-functions/cloud-functions.service';

const ANONYMOUS_USER: User = {
  id: '',
  email: 'nobody',
  displayName: 'Anonymous user',
  isAuthenticated: false,
};

/** Roles and labels for select drop-downs. */
export const ROLE_OPTIONS = [
  {
    label: $localize`:@@app.labels.roles.dataCollector:Data collector`,
    value: Role.DATA_COLLECTOR,
  },
  {
    label: $localize`:@@app.labels.roles.surveyOrganizer:Survey organizer`,
    value: Role.SURVEY_ORGANIZER,
  },
  {
    label: $localize`:@@app.labels.roles.viewer:Viewer`,
    value: Role.VIEWER,
  },
];

const SESSION_COOKIE_EXPIRES_AT_KEY = 'sessionCookieExpiresAt';
// Refresh the session cookie this many ms before it expires to avoid using a stale cookie.
const SESSION_COOKIE_REFRESH_BUFFER_MS = 5 * 60 * 1000; // 5 minutes

@Injectable({
  providedIn: 'root',
})
export class AuthService {
  private user$: Observable<User>;
  private tokenChanged$ = new Subject<FirebaseUser | null>();
  private currentUser!: User;
  private hasAcceptedTos = false;

  constructor(
    private auth: Auth,
    private dataStore: DataStoreService,
    private navigationService: NavigationService,
    private firestore: Firestore,
    private cloudFunctionsService: CloudFunctionsService,
    private injector: Injector,
    private ngZone: NgZone
  ) {
    this.auth.onIdTokenChanged(user => {
      if (!user) localStorage.removeItem(SESSION_COOKIE_EXPIRES_AT_KEY);
      this.tokenChanged$.next(user);
    });

    this.user$ = authState(this.auth).pipe(
      mergeWith(this.tokenChanged$),
      switchMap(user => from(this.onAuthStateChange(user))),
      map(user => user || ANONYMOUS_USER),
      // Cache last authenticated user so that late subscribers receive it as well.
      shareReplay(1)
    );
    this.user$.subscribe(user => (this.currentUser = user));
  }

  /**
   * Calls a server endpoint to create a session cookie which may be used for authenticating against
   * backend functions which require session auth. Namely, this is necessary for functions which
   * download arbitrarily large files (namely, "/exportCsv"), and for the photo links in exported
   * CSVs ("/exportMedia"), which are opened by plain navigation and so can't send a bearer token.
   * It is created on sign in, so that photo links work for every signed-in user, not only for the
   * one who exported the CSV.
   *
   * Skips the server call if a valid session cookie was already created in this browser. The expiry
   * timestamp is persisted in localStorage (sourced from the server response) so the check survives
   * page refreshes. The entry is cleared when the user signs out (tracked via onIdTokenChanged).
   */
  async createSessionCookie() {
    const stored = localStorage.getItem(SESSION_COOKIE_EXPIRES_AT_KEY);
    if (stored !== null && Date.now() + SESSION_COOKIE_REFRESH_BUFFER_MS < parseInt(stored, 10)) {
      return;
    }
    try {
      const { expiresAt } = await this.cloudFunctionsService.sessionLogin();
      localStorage.setItem(SESSION_COOKIE_EXPIRES_AT_KEY, String(expiresAt));
    } catch (err) {
      console.error(
        'Session login failed. Some features may be unavailable',
        err
      );
    }
  }

  private async onAuthStateChange(
    user: FirebaseUser | null
  ): Promise<User | undefined> {
    if (!user) {
      return undefined;
    }
    await this.callProfileRefresh();
    // Not awaited: the cookie is only needed by links opened later, so it
    // mustn't delay sign in. Failures are logged by createSessionCookie().
    void this.createSessionCookie();
    return firstValueFrom(this.dataStore.user$(user.uid));
  }

  async callProfileRefresh() {
    await this.cloudFunctionsService.profileRefresh();
  }

  getUser$(): Observable<User> {
    return this.user$;
  }

  async getUser(userId: string): Promise<User | undefined> {
    return firstValueFrom(this.dataStore.user$(userId));
  }

  async isPasslisted(): Promise<boolean> {
    const { email } = this.currentUser;

    return this.dataStore.isPasslisted(email);
  }

  isAuthenticated$(): Observable<boolean> {
    return this.getUser$().pipe(map(user => user.isAuthenticated));
  }

  getCurrentUser(): User {
    return this.currentUser;
  }

  getHasAcceptedTos(): boolean {
    return this.hasAcceptedTos;
  }

  approveTos(): void {
    this.hasAcceptedTos = true;
  }

  async signIn() {
    const provider = new GoogleAuthProvider();
    await runInInjectionContext(this.injector, () =>
      signInWithPopup(this.auth, provider)
    );
  }

  async signOut() {
    // Clears the session cookie, so that it can't outlive the session in this
    // browser and authenticate the next person who uses it. sessionLogout needs
    // no auth, so it can run alongside signOut; both are awaited so that the
    // reload below can't abort it.
    await Promise.all([
      this.cloudFunctionsService
        .sessionLogout()
        .catch(err => console.error('Session logout failed', err)),
      runInInjectionContext(this.injector, () => signOut(this.auth)),
    ]);
    await firstValueFrom(
      this.user$.pipe(filter(user => !user.isAuthenticated))
    );
    await this.ngZone.run(() => this.navigationService.signOut());
    await this.clearFirestoreCacheAndReload();
  }

  /**
   * Wipes the persistent Firestore cache so the signed-out user's data does not
   * remain in this browser, then reloads the app. Firestore must be terminated
   * before its persistence can be cleared, which leaves the instance unusable,
   * so the reload is required (and done even if clearing fails).
   */
  private async clearFirestoreCacheAndReload() {
    try {
      await terminate(this.firestore);
      await clearIndexedDbPersistence(this.firestore);
    } catch (err) {
      console.error('Failed to clear Firestore cache on sign out', err);
    } finally {
      window.location.reload();
    }
  }

  /**
   * Checks if a user has survey organizer or owner level permissions of the survey.
   */
  canManageSurvey(acl: AclEntry[]): boolean {
    const userEmail = this.currentUser?.email;
    return !!acl.find(entry => entry.email === userEmail && entry.isManager());
  }

  /**
   * Checks if a user can add points to a specific job.
   */
  canUserAddPointsToJob(survey: Survey, job: Job): boolean {
    const user = this.getCurrentUser();
    if (!user) {
      return false;
    }
    const userRole: Role = survey.acl.get(user.email)!;

    return (
      this.isManager(userRole) ||
      (this.isContributor(userRole) &&
        job.strategy !== DataCollectionStrategy.PREDEFINED)
    );
  }

  isAdmin(): boolean {
    return this.currentUser?.userType === UserType.ADMIN;
  }

  isManager(role: Role): boolean {
    return [Role.OWNER, Role.SURVEY_ORGANIZER].includes(role);
  }

  isContributor(role: Role): boolean {
    return [Role.DATA_COLLECTOR].includes(role);
  }
}
