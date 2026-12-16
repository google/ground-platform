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
package org.openforis.collectone.server.service

import io.grpc.StatusException
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyState
import org.openforis.collectone.server.data.CollectOneStoreReader
import org.openforis.collectone.server.web.checkPrecondition
import org.openforis.collectone.server.web.failedPrecondition

/** Fails with `FAILED_PRECONDITION` when survey [surveyId] is in Trash or was purged. */
internal fun CollectOneStoreReader.checkNotTrashed(surveyId: String) {
  val s = survey(surveyId)
  checkPrecondition(s?.trash_time == null && s?.state != SurveyState.SURVEY_STATE_DELETED) {
    "Survey $surveyId is in Trash"
  }
}

/** What a closed or archived survey refuses, worded as the end of its refusal message. */
internal enum class ClosedSurveyRefusal(val consequence: String) {
  /** Design, ACL, and invitation changes. */
  EDITS("read-only. Reopen it or switch it to draft to make changes."),
  DATA_CHANGES("no longer accepts data changes."),
  PLOT_LOCKS("no longer accepts plot locks."),
}

/** Whether this survey is closed or archived, so it no longer takes changes. */
internal val SurveyDef.isClosedOrArchived: Boolean
  get() = state == SurveyState.SURVEY_STATE_CLOSED || state == SurveyState.SURVEY_STATE_ARCHIVED

/** The `FAILED_PRECONDITION` error for a change that closed or archived [survey] refuses. */
internal fun closedSurveyError(survey: SurveyDef, refusal: ClosedSurveyRefusal): StatusException {
  val stateLabel = if (survey.state == SurveyState.SURVEY_STATE_ARCHIVED) "archived" else "closed"
  return failedPrecondition("This survey is $stateLabel and ${refusal.consequence}")
}

/** Fails with [closedSurveyError] when [survey] is closed or archived. */
internal fun checkNotClosed(survey: SurveyDef?, refusal: ClosedSurveyRefusal) {
  if (survey != null && survey.isClosedOrArchived) throw closedSurveyError(survey, refusal)
}
