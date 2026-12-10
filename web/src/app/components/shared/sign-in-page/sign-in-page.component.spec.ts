/**
 * Copyright 2020 The Ground Authors.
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

import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { NEVER, of } from 'rxjs';

import { AuthService } from 'app/services/auth/auth.service';
import { DataStoreService } from 'app/services/data-store/data-store.service';
import { NavigationService } from 'app/services/navigation/navigation.service';

import { SignInPageComponent } from './sign-in-page.component';

describe('SignInPageComponent', () => {
  let component: SignInPageComponent;
  let fixture: ComponentFixture<SignInPageComponent>;
  let signInSpy: jasmine.Spy;

  beforeEach(async () => {
    signInSpy = jasmine.createSpy('signIn').and.resolveTo();
    await TestBed.configureTestingModule({
      declarations: [SignInPageComponent],
      providers: [
        {
          provide: DataStoreService,
          useValue: { getAccessDeniedMessage: () => '' },
        },
        { provide: Router, useValue: { events: of() } },
        {
          provide: AuthService,
          useValue: {
            getUser$: () => NEVER,
            isAuthenticated$: () => NEVER,
            signIn: signInSpy,
          },
        },
        {
          provide: NavigationService,
          useValue: { navigateToTermsOfService: () => {} },
        },
      ],
      schemas: [NO_ERRORS_SCHEMA],
    }).compileComponents();
  });

  beforeEach(() => {
    fixture = TestBed.createComponent(SignInPageComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  // TODO(#559): Implement tests.
  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('shows a spinner instead of the button while signing in', async () => {
    signInSpy.and.returnValue(new Promise(() => {}));

    component.onGoogleSignIn();
    fixture.detectChanges();

    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('mat-progress-spinner')).not.toBeNull();
    expect(el.querySelector('.google-btn')).toBeNull();
  });

  it('keeps the spinner after the popup succeeds', async () => {
    await component.onGoogleSignIn();

    expect(component.signingIn()).toBeTrue();
  });

  it('ignores clicks while already signing in', async () => {
    signInSpy.and.returnValue(new Promise(() => {}));

    component.onGoogleSignIn();
    component.onGoogleSignIn();

    expect(signInSpy).toHaveBeenCalledTimes(1);
  });

  it('restores the button without an alert when the popup is closed', async () => {
    signInSpy.and.rejectWith({ code: 'auth/popup-closed-by-user' });
    spyOn(window, 'alert');

    await component.onGoogleSignIn();

    expect(component.signingIn()).toBeFalse();
    expect(window.alert).not.toHaveBeenCalled();
  });

  it('restores the button and reports other sign in errors', async () => {
    signInSpy.and.rejectWith({ code: 'auth/network-request-failed' });
    spyOn(window, 'alert');
    spyOn(console, 'error');

    await component.onGoogleSignIn();

    expect(component.signingIn()).toBeFalse();
    expect(window.alert).toHaveBeenCalledWith(
      'Sign in error auth/network-request-failed'
    );
  });
});
