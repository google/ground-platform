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
package org.openforis.collectone.web.domain.usecase

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.app.domain.model.editor.isoUtc

class SurveyLifecycleUseCaseTest {
  private val surveyId = "00000036-1a1c-5c51-997f-28b67d813aa3"

  @Test
  fun close_setsClosedTime() {
    val f = SurveyLifecycleFixture()
    runNow { f.lifecycle.setState(surveyId, SurveyLifecycleState.CLOSED) }

    val survey = f.survey(surveyId)
    assertEquals(SurveyLifecycleState.CLOSED, survey.state)
    assertEquals(isoUtc(f.clock.now()), survey.closedAt)
  }

  @Test
  fun archiveAfterClose_keepsClosedTime() {
    val f = SurveyLifecycleFixture()
    runNow { f.lifecycle.setState(surveyId, SurveyLifecycleState.CLOSED) }
    val closedAt = f.survey(surveyId).closedAt
    f.clock.advanceBy(1.days)

    runNow { f.lifecycle.setState(surveyId, SurveyLifecycleState.ARCHIVED) }

    assertEquals(SurveyLifecycleState.ARCHIVED, f.survey(surveyId).state)
    assertEquals(closedAt, f.survey(surveyId).closedAt)
  }

  @Test
  fun archivePublished_stopsCollecting() {
    val f = SurveyLifecycleFixture()
    runNow { f.lifecycle.setState(surveyId, SurveyLifecycleState.ARCHIVED) }
    assertEquals(SurveyLifecycleState.ARCHIVED, f.survey(surveyId).state)
    assertEquals(isoUtc(f.clock.now()), f.survey(surveyId).closedAt)
  }

  @Test
  fun reopen_clearsClosedTime_andSameStateIsANoOp() {
    val f = SurveyLifecycleFixture()
    runNow { f.lifecycle.setState(surveyId, SurveyLifecycleState.CLOSED) }
    val closedAt = f.survey(surveyId).closedAt
    f.clock.advanceBy(1.days)
    runNow { f.lifecycle.setState(surveyId, SurveyLifecycleState.CLOSED) }
    assertEquals(closedAt, f.survey(surveyId).closedAt)

    runNow { f.lifecycle.setState(surveyId, SurveyLifecycleState.PUBLISHED) }

    val survey = f.survey(surveyId)
    assertEquals(SurveyLifecycleState.PUBLISHED, survey.state)
    assertNull(survey.closedAt)
  }

  @Test
  fun draftToPublishedAndBack_keepsClosedTimeNull() {
    val f = SurveyLifecycleFixture()
    runNow { f.lifecycle.setState(surveyId, SurveyLifecycleState.DRAFT) }
    assertEquals(SurveyLifecycleState.DRAFT, f.survey(surveyId).state)
    assertNull(f.survey(surveyId).closedAt)

    runNow { f.lifecycle.setState(surveyId, SurveyLifecycleState.PUBLISHED) }
    assertEquals(SurveyLifecycleState.PUBLISHED, f.survey(surveyId).state)
    assertNull(f.survey(surveyId).closedAt)
  }

  @Test
  fun unknownSurvey_isIgnored() {
    val f = SurveyLifecycleFixture()
    val before = runNow { f.surveyRepository.getSurveys() }
    runNow { f.lifecycle.setState("missing", SurveyLifecycleState.CLOSED) }
    assertEquals(before, runNow { f.surveyRepository.getSurveys() })
  }
}
