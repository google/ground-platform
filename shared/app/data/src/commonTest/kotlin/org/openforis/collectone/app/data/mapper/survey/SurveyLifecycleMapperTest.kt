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

import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.app.domain.model.FormAvailability
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.proto.survey.FormAvailability as FormAvailabilityProto
import org.openforis.collectone.proto.survey.SurveyState

/** [SurveyLifecycleMapper] round-trips every value and decodes unset fields to safe defaults. */
class SurveyLifecycleMapperTest {
  @Test
  fun everyLifecycleState_roundTrips() {
    for (state in SurveyLifecycleState.entries) {
      assertEquals(
        state,
        SurveyLifecycleMapper.surveyStateFromProto(SurveyLifecycleMapper.surveyStateToProto(state)),
      )
    }
  }

  @Test
  fun unknownOrDeletedState_readsAsPublished() {
    assertEquals(
      SurveyLifecycleState.PUBLISHED,
      SurveyLifecycleMapper.surveyStateFromProto(SurveyState.SURVEY_STATE_UNSPECIFIED),
    )
    assertEquals(
      SurveyLifecycleState.PUBLISHED,
      SurveyLifecycleMapper.surveyStateFromProto(SurveyState.DELETED),
    )
  }

  @Test
  fun everyFormAvailability_roundTrips_withBothWrittenAsUnset() {
    assertEquals(null, SurveyLifecycleMapper.formAvailabilityToProto(FormAvailability.BOTH))
    for (availability in FormAvailability.entries) {
      assertEquals(
        availability,
        SurveyLifecycleMapper.formAvailabilityFromProto(
          SurveyLifecycleMapper.formAvailabilityToProto(availability)
        ),
      )
    }
  }

  @Test
  fun formAvailabilityWithBothFlags_readsAsBoth() {
    assertEquals(
      FormAvailability.BOTH,
      SurveyLifecycleMapper.formAvailabilityFromProto(
        FormAvailabilityProto(web = true, mobile = true)
      ),
    )
  }
}
