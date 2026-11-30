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
package org.openforis.collectone.v2.web.ui.wizard

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.app.domain.repository.LibraryRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.v2.web.domain.usecase.EvaluateWizardImpactReadinessUseCase
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyEditorViewModels

/**
 * The state of the Survey Creation Wizard, for its ViewModel's parts: the wizard's own session
 * (what the working draft can't record) and its screen state. The session is immutable; parts read
 * it and replace it through [update]. The working draft itself lives in the Survey editor.
 */
internal class CreateSurveyWizardStore(
  val scope: CoroutineScope,
  private val surveyRepository: SurveyRepository,
  private val organizationRepository: OrganizationRepository,
  private val libraryRepository: LibraryRepository,
  private val surveyEditor: SurveyEditorViewModels,
  private val resolveLibraryUseCase: ResolveLibraryUseCase,
  private val evaluateImpactReadiness: EvaluateWizardImpactReadinessUseCase,
) {
  private val viewModelScope
    get() = scope

  private val mutableSession = MutableStateFlow(CreateSurveyWizardSession())

  /** The session state, which only [update] replaces. */
  val session: StateFlow<CreateSurveyWizardSession> = mutableSession.asStateFlow()

  /** Replaces the session state with [transform] of it. */
  fun update(transform: (CreateSurveyWizardSession) -> CreateSurveyWizardSession) =
    mutableSession.update(transform)

  val uiState: StateFlow<CreateSurveyWizardUiState> =
    combine(
        session,
        surveyEditor.uiState,
        surveyRepository.observeSurveys(),
        organizationRepository.observeOrganizations(),
        libraryRepository.observeLibraries(),
      ) { s, editorUi, surveys, organizations, libraries ->
        buildCreateSurveyWizardUiState(
          s,
          editorUi,
          surveys,
          organizations,
          libraries,
          resolveLibraryUseCase,
          evaluateImpactReadiness,
        )
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, CreateSurveyWizardUiState())
}
