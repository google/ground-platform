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
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import org.openforis.collectone.v2.app.domain.repository.AuthRepository
import org.openforis.collectone.v2.app.domain.repository.LibraryRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.domain.repository.OutboxSyncRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyEditorRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.domain.usecase.CreateSurveyUseCase
import org.openforis.collectone.v2.app.domain.usecase.ExportSurveyDataUseCase
import org.openforis.collectone.v2.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.v2.web.domain.usecase.CheckWizardSurveyQuotaUseCase
import org.openforis.collectone.v2.web.domain.usecase.ConfigureWizardSurveyDraftUseCase
import org.openforis.collectone.v2.web.domain.usecase.EvaluateWizardImpactReadinessUseCase
import org.openforis.collectone.v2.web.domain.usecase.FindUnfinishedWizardSurveyUseCase
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyEditorViewModel

/**
 * What the Survey Creation Wizard's parts share: the wizard's own session (what the working draft
 * can't record), its screen state, the events it publishes, and the repositories, use cases, and
 * [SurveyEditorViewModel] it works through. The working draft itself lives in the Survey editor.
 */
internal class CreateSurveyWizardState(
  val scope: CoroutineScope,
  val surveyRepository: SurveyRepository,
  val surveyEditorRepository: SurveyEditorRepository,
  val organizationRepository: OrganizationRepository,
  val authRepository: AuthRepository,
  val libraryRepository: LibraryRepository,
  val createSurveyUseCase: CreateSurveyUseCase,
  val surveyEditor: SurveyEditorViewModel,
  val resolveLibraryUseCase: ResolveLibraryUseCase = ResolveLibraryUseCase(),
  val exportSurveyDataUseCase: ExportSurveyDataUseCase = ExportSurveyDataUseCase(),
  val evaluateImpactReadiness: EvaluateWizardImpactReadinessUseCase =
    EvaluateWizardImpactReadinessUseCase(exportSurveyDataUseCase),
  val configureWizardSurveyDraft: ConfigureWizardSurveyDraftUseCase =
    ConfigureWizardSurveyDraftUseCase(),
  val findUnfinishedWizardSurvey: FindUnfinishedWizardSurveyUseCase =
    FindUnfinishedWizardSurveyUseCase(surveyEditorRepository),
  val checkWizardSurveyQuota: CheckWizardSurveyQuotaUseCase = CheckWizardSurveyQuotaUseCase(),
  /**
   * The sync engine's outbox, to wait until the server has accepted the new survey before leaving
   * the wizard; `null` when there's no sync engine (changes are then saved once stored locally).
   */
  val outboxSyncRepository: OutboxSyncRepository? = null,
) {
  private val viewModelScope
    get() = scope

  val session = MutableStateFlow(CreateSurveyWizardSession())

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

  var defaultOrganizationJob: Job? = null
}
