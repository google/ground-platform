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

import '@angular/localize/init';

import { Injectable, inject } from '@angular/core';
import { Title } from '@angular/platform-browser';

/** Browser tab title shown when no survey is open. Matches index.html. */
export const DEFAULT_PAGE_TITLE = 'Ground';

/** Sets the browser tab title. */
@Injectable({ providedIn: 'root' })
export class PageTitleService {
  private readonly title = inject(Title);

  /**
   * Shows "<survey title> - Ground", or "New survey - Ground" when the survey
   * has no title yet.
   */
  setSurveyTitle(surveyTitle?: string): void {
    const name =
      surveyTitle?.trim() || $localize`:@@app.pageTitle.newSurvey:New survey`;
    this.title.setTitle(
      $localize`:@@app.pageTitle.survey:${name}:surveyTitle: - Ground`
    );
  }

  /** Restores the default title. */
  reset(): void {
    this.title.setTitle(DEFAULT_PAGE_TITLE);
  }
}
