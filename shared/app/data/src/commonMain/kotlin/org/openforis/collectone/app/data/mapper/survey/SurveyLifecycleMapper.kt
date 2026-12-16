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
package org.openforis.collectone.app.data.mapper.survey

import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.proto.survey.SurveyState

/** Maps a survey's lifecycle state between domain models and its `SurveyDef` encoding. */
internal object SurveyLifecycleMapper {
  fun surveyStateToProto(state: SurveyLifecycleState): SurveyState =
    when (state) {
      SurveyLifecycleState.DRAFT -> SurveyState.SURVEY_STATE_DRAFT
      SurveyLifecycleState.PUBLISHED -> SurveyState.SURVEY_STATE_PUBLISHED
      SurveyLifecycleState.CLOSED -> SurveyState.SURVEY_STATE_CLOSED
      SurveyLifecycleState.ARCHIVED -> SurveyState.SURVEY_STATE_ARCHIVED
    }

  fun surveyStateFromProto(proto: SurveyState): SurveyLifecycleState =
    when (proto) {
      SurveyState.SURVEY_STATE_DRAFT -> SurveyLifecycleState.DRAFT
      SurveyState.SURVEY_STATE_CLOSED -> SurveyLifecycleState.CLOSED
      SurveyState.SURVEY_STATE_ARCHIVED -> SurveyLifecycleState.ARCHIVED
      else -> SurveyLifecycleState.PUBLISHED
    }
}
