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
package org.openforis.collectone.app.data.mapper

import com.squareup.wire.ofEpochSecond
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.openforis.collectone.app.data.mapper.survey.ProtoSurveyMapper
import org.openforis.collectone.app.data.mapper.survey.SurveyOverviewMapper
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyState

/**
 * The domain models keep lifecycle times as ISO 8601 UTC text, while the protos store them as
 * `google.protobuf.Timestamp` fields. These tests pin the mapping between the two.
 */
class ProtoTimestampMappingTest {
  /** 2026-05-04T10:20:30Z. */
  private val closedAtSeconds = 1_777_890_030L
  private val closedAtIso = "2026-05-04T10:20:30Z"

  private fun survey(closedAt: String?) =
    SurveyPreviewItem(
      id = "survey-1",
      title = "Shade tree monitoring",
      description = "",
      location = "",
      isDownloaded = false,
      entityCount = 0,
      state = if (closedAt == null) SurveyLifecycleState.PUBLISHED else SurveyLifecycleState.CLOSED,
      closedAt = closedAt,
    )

  private fun surveyDefOf(survey: SurveyPreviewItem): SurveyDef =
    ProtoSurveyMapper.surveyToProto(
        survey = survey,
        forms = emptyList(),
        mapLayers = emptyList(),
        config = null,
        editorDraft = null,
      )
      .first

  @Test
  fun closedAt_isWrittenAsTheClosedAtTimestamp() {
    val surveyDef = surveyDefOf(survey(closedAt = closedAtIso))

    assertEquals(ofEpochSecond(closedAtSeconds, 0L), surveyDef.closed_at)
  }

  @Test
  fun closedAt_isReadFromTheClosedAtTimestamp() {
    val surveyDef =
      SurveyDef(
        survey_id = "survey-1",
        state = SurveyState.SURVEY_STATE_CLOSED,
        closed_at = ofEpochSecond(closedAtSeconds, 0L),
      )

    val survey = SurveyOverviewMapper.surveyPreviewFromProto(surveyDef, acl = null)

    assertEquals(closedAtIso, survey.closedAt)
  }

  @Test
  fun closedAt_isNullWithoutAClosedAtTimestamp() {
    val surveyDef = SurveyDef(survey_id = "survey-1", state = SurveyState.SURVEY_STATE_PUBLISHED)

    val survey = SurveyOverviewMapper.surveyPreviewFromProto(surveyDef, acl = null)

    assertNull(survey.closedAt)
  }

  @Test
  fun dateOrIso_atUtcMidnight_isJustTheDate() {
    // 2026-05-04T00:00:00Z.
    assertEquals("2026-05-04", formatInstantDateOrIso(ofEpochSecond(1_777_852_800L, 0L)))
  }

  @Test
  fun dateOrIso_atAnyOtherTime_isTheDateTimeToTheSecond() {
    assertEquals(closedAtIso, formatInstantDateOrIso(ofEpochSecond(closedAtSeconds, 500_000_000L)))
  }

  @Test
  fun dateOrIso_withoutATimestamp_isEmpty() {
    assertEquals("", formatInstantDateOrIso(null))
  }
}
