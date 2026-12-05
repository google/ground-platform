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

import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, RouterStateSnapshot } from '@angular/router';
import { firstValueFrom, of, throwError } from 'rxjs';

import { User } from 'app/models/user.model';
import { AuthGuard } from 'app/services/auth/auth.guard';
import { AuthService } from 'app/services/auth/auth.service';
import {
  SIGN_IN_SEGMENT,
  TERMS,
} from 'app/services/navigation/navigation.constants';
import { NavigationService } from 'app/services/navigation/navigation.service';

describe('AuthGuard', () => {
  const signedIn = new User('user-1', 'user@example.com', true);
  const anonymous = new User('', 'nobody', false);
  let guard: AuthGuard;
  let authService: jasmine.SpyObj<AuthService>;
  let navigationService: jasmine.SpyObj<NavigationService>;

  beforeEach(() => {
    authService = jasmine.createSpyObj<AuthService>('AuthService', [
      'getUser$',
    ]);
    navigationService = jasmine.createSpyObj<NavigationService>(
      'NavigationService',
      ['signIn', 'navigateToSurveyList']
    );
    TestBed.configureTestingModule({
      providers: [
        { provide: AuthService, useValue: authService },
        { provide: NavigationService, useValue: navigationService },
      ],
    });
    guard = TestBed.inject(AuthGuard);
  });

  function canActivate(user: User, url: string): Promise<boolean> {
    authService.getUser$.and.returnValue(of(user));
    return firstValueFrom(
      guard.canActivate(
        {} as ActivatedRouteSnapshot,
        {
          url,
        } as RouterStateSnapshot
      )
    );
  }

  it('lets signed-in users through', async () => {
    expect(await canActivate(signedIn, '/surveys')).toBeTrue();
    expect(navigationService.signIn).not.toHaveBeenCalled();
  });

  it('sends anonymous users to sign in', async () => {
    expect(await canActivate(anonymous, '/surveys')).toBeFalse();
    expect(navigationService.signIn).toHaveBeenCalledTimes(1);
  });

  it('lets anonymous users open the sign-in page', async () => {
    expect(await canActivate(anonymous, `/${SIGN_IN_SEGMENT}`)).toBeTrue();
    expect(navigationService.signIn).not.toHaveBeenCalled();
  });

  it('sends signed-in users from the sign-in page to the survey list', async () => {
    expect(await canActivate(signedIn, `/${SIGN_IN_SEGMENT}`)).toBeFalse();
    expect(navigationService.navigateToSurveyList).toHaveBeenCalledTimes(1);
  });

  it('lets signed-in users open the terms page', async () => {
    expect(await canActivate(signedIn, `/${TERMS}`)).toBeTrue();
  });

  it('sends anonymous users from the terms page to sign in', async () => {
    expect(await canActivate(anonymous, `/${TERMS}`)).toBeFalse();
    expect(navigationService.signIn).toHaveBeenCalledTimes(1);
  });

  it('sends users to sign in when the user fails to load', async () => {
    authService.getUser$.and.returnValue(throwError(() => new Error('down')));

    expect(
      await firstValueFrom(
        guard.canActivate(
          {} as ActivatedRouteSnapshot,
          {
            url: '/surveys',
          } as RouterStateSnapshot
        )
      )
    ).toBeFalse();
    expect(navigationService.signIn).toHaveBeenCalledTimes(1);
  });
});
