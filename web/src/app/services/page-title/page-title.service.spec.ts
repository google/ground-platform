/**
 * Copyright 2026 The Ground Authors.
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

import { TestBed } from '@angular/core/testing';
import { Title } from '@angular/platform-browser';

import { PageTitleService } from './page-title.service';

describe('PageTitleService', () => {
  let service: PageTitleService;
  let title: Title;

  beforeEach(() => {
    service = TestBed.inject(PageTitleService);
    title = TestBed.inject(Title);
  });

  it('shows the survey title', () => {
    service.setSurveyTitle('My survey');
    expect(title.getTitle()).toBe('My survey - Ground');
  });

  it('trims the survey title', () => {
    service.setSurveyTitle('  My survey  ');
    expect(title.getTitle()).toBe('My survey - Ground');
  });

  it('falls back to "New survey" when the title is blank', () => {
    service.setSurveyTitle('   ');
    expect(title.getTitle()).toBe('New survey - Ground');
  });

  it('falls back to "New survey" when there is no title', () => {
    service.setSurveyTitle(undefined);
    expect(title.getTitle()).toBe('New survey - Ground');
  });

  it('restores the default title', () => {
    service.setSurveyTitle('My survey');
    service.reset();
    expect(title.getTitle()).toBe('Ground');
  });
});
