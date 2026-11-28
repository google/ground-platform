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
package org.openforis.collectone.v2.app.ui.dashboard

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Opening and creating surveys from the web console. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DashboardSurveyHandler(private val core: DashboardState) : DashboardSurveyActions {
  private val createSurveyUseCase
    get() = core.createSurveyUseCase

  private val data
    get() = core.data

  private val mutableEvents
    get() = core.mutableEvents

  private val session
    get() = core.session

  private val surveyRepository
    get() = core.surveyRepository

  private val viewModelScope
    get() = core.scope

  // --- Surveys (web) ---

  /** Ignores surveys that aren't in the store (a stale link or a survey removed meanwhile). */
  override fun openSurveyOnWeb(surveyId: String) {
    if (data.value.surveys.none { it.id == surveyId }) return
    viewModelScope.launch { surveyRepository.setActiveSurveyId(surveyId) }
    session.update { it.withSurveyOpened() }
    mutableEvents.tryEmit(DashboardEvent.SurveyActivated(surveyId))
  }

  override fun createSurvey(
    title: String,
    organizationId: String?,
    purposeIds: List<String>,
    programIds: List<String>,
  ): String {
    val current = data.value
    // The survey (and its ID) is built now so the caller can open it; storing it runs after.
    val survey =
      createSurveyUseCase.newSurvey(
        title = title,
        existingSurveys = current.surveys,
        organization =
          organizationId?.let { id -> current.organizations.firstOrNull { it.id == id } },
        ownerEmail = current.profile.email,
      )
    viewModelScope.launch {
      createSurveyUseCase(
        survey,
        ownerName = current.profile.displayName,
        purposeIds = purposeIds,
        programIds = programIds,
      )
    }
    session.update { it.copy(selectedLayerDatasetId = null) }
    mutableEvents.tryEmit(DashboardEvent.SurveyActivated(survey.id))
    mutableEvents.tryEmit(DashboardEvent.Notice("Created survey \"${survey.title}\"."))
    return survey.id
  }
}
