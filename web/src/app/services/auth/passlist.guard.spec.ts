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

import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import {
  ActivatedRouteSnapshot,
  Router,
  RouterStateSnapshot,
  UrlTree,
  provideRouter,
} from '@angular/router';

import { AuthService } from 'app/services/auth/auth.service';
import { passlistGuard } from 'app/services/auth/passlist.guard';
import { NavigationService } from 'app/services/navigation/navigation.service';

@Component({ template: '' })
class BlankComponent {}

describe('passlistGuard', () => {
  let authService: jasmine.SpyObj<AuthService>;
  let navigationService: jasmine.SpyObj<NavigationService>;
  let router: Router;

  beforeEach(() => {
    authService = jasmine.createSpyObj<AuthService>('AuthService', [
      'isPasslisted',
    ]);
    navigationService = jasmine.createSpyObj<NavigationService>(
      'NavigationService',
      ['getAccessDeniedLink', 'navigateToSubscriptionForm']
    );
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          {
            path: 'create',
            component: BlankComponent,
            canActivate: [passlistGuard],
          },
        ]),
        { provide: AuthService, useValue: authService },
        { provide: NavigationService, useValue: navigationService },
      ],
    });
    router = TestBed.inject(Router);
  });

  function runGuard(): Promise<boolean | UrlTree> {
    return TestBed.runInInjectionContext(() =>
      passlistGuard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot)
    ) as Promise<boolean | UrlTree>;
  }

  it('lets passlisted users through', async () => {
    authService.isPasslisted.and.resolveTo(true);

    expect(await runGuard()).toBeTrue();
    expect(navigationService.getAccessDeniedLink).not.toHaveBeenCalled();
  });

  it('redirects other users to the access denied link', async () => {
    authService.isPasslisted.and.resolveTo(false);
    navigationService.getAccessDeniedLink.and.resolveTo('/subscribe');

    const result = await runGuard();

    expect(router.serializeUrl(result as UrlTree)).toBe('/subscribe');
  });

  it('redirects other users home when there is no access denied link', async () => {
    authService.isPasslisted.and.resolveTo(false);
    navigationService.getAccessDeniedLink.and.resolveTo(undefined);

    const result = await runGuard();

    expect(router.serializeUrl(result as UrlTree)).toBe('/');
  });

  it('sends other users to an external access denied link', async () => {
    authService.isPasslisted.and.resolveTo(false);
    navigationService.getAccessDeniedLink.and.resolveTo(
      'https://example.com/form'
    );

    await expectAsync(router.navigateByUrl('/create')).toBeResolvedTo(false);
    expect(navigationService.navigateToSubscriptionForm).toHaveBeenCalledWith(
      'https://example.com/form'
    );
  });
});
