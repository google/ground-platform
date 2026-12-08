/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */
package org.openforis.collectone.app.data.seed

import org.openforis.collectone.app.data.seed.backend.BackendStaticSurveysData
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.core.forms.model.FormDefinition
import org.openforis.collectone.core.forms.ui.WorkbenchExampleForm

/**
 * Facade delegating to [BackendStaticSurveysData] (static sample data moved out of the client and
 * into the Kotlin gRPC backend service).
 */
object SampleSurveysData {
  const val DEFAULT_ACTIVE_SURVEY_ID = BackendStaticSurveysData.DEFAULT_ACTIVE_SURVEY_ID
  const val CLOSED_SURVEY_ID = BackendStaticSurveysData.CLOSED_SURVEY_ID
  const val CLOSED_SURVEY_CLOSED_AT = BackendStaticSurveysData.CLOSED_SURVEY_CLOSED_AT

  fun builtInFallbackFormForForm(form: FormPreviewItem): FormDefinition =
    BackendStaticSurveysData.builtInFallbackFormForForm(form)

  fun defaultSampleSurveys(): List<SurveyPreviewItem> =
    BackendStaticSurveysData.defaultSampleSurveys()

  fun surveyIdForExampleForm(example: WorkbenchExampleForm): String =
    BackendStaticSurveysData.surveyIdForExampleForm(example)

  fun exampleFormForSurveyId(surveyId: String): WorkbenchExampleForm =
    BackendStaticSurveysData.exampleFormForSurveyId(surveyId)

  fun preloadedEntityCountForSurvey(surveyId: String): Int =
    BackendStaticSurveysData.preloadedEntityCountForSurvey(surveyId)

  fun preloadedSubmissionCountForSurvey(surveyId: String): Int =
    BackendStaticSurveysData.preloadedSubmissionCountForSurvey(surveyId)

  fun formsForSurvey(surveyId: String): List<FormPreviewItem> =
    BackendStaticSurveysData.formsForSurvey(surveyId)

  fun defaultForms(): List<FormPreviewItem> = BackendStaticSurveysData.defaultForms()
}
