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

import { Component, DestroyRef, effect, inject, input } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';

import { Survey } from 'app/models/survey.model';
import { NavigationService } from 'app/services/navigation/navigation.service';
import { PageTitleService } from 'app/services/page-title/page-title.service';
import { SurveyService } from 'app/services/survey/survey.service';

@Component({
  selector: 'ground-survey-header',
  templateUrl: './survey-header.component.html',
  styleUrls: ['./survey-header.component.scss'],
  standalone: false,
})
export class SurveyHeaderComponent {
  activeSurvey = input<Survey>();
  readonly untitledSurvey = $localize`:@@app.createSurvey.untitledSurvey:Untitled survey`;

  constructor(
    public navigationService: NavigationService,
    public surveyService: SurveyService,
    private dialog: MatDialog
  ) {
    const pageTitleService = inject(PageTitleService);
    effect(() => {
      const survey = this.activeSurvey();
      if (survey) {
        pageTitleService.setSurveyTitle(survey.title);
      } else {
        pageTitleService.reset();
      }
    });
    inject(DestroyRef).onDestroy(() => pageTitleService.reset());
  }

  /**
   * Updates the survey title with input element value.
   *
   * @param evt the event emitted from the input element on blur.
   */
  updateSurveyTitle(value: string): Promise<void> {
    const survey = this.activeSurvey();
    if (!survey || value === survey.title) return Promise.resolve();
    return this.surveyService.updateTitle(survey.id, value);
  }

  onSurveysButtonClick(): void {
    this.navigationService.navigateToSurveyList();
  }

  onClickSidePanelButtonEvent() {
    this.navigationService.onClickSidePanelButton();
  }

  isEditSurveyPage() {
    if (!this.activeSurvey()) {
      console.error('No active survey');
      return;
    }
    return this.navigationService.isEditSurveyPage(this.activeSurvey()!.id);
  }
}
