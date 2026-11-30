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

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import org.openforis.collectone.v2.app.domain.repository.AuthRepository
import org.openforis.collectone.v2.app.domain.repository.LibraryRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.domain.repository.OutboxSyncRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyEditorRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.domain.usecase.CreateSurveyUseCase
import org.openforis.collectone.v2.app.domain.usecase.ExportSurveyDataUseCase
import org.openforis.collectone.v2.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.v2.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.v2.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.v2.web.data.repository.WizardDraftSeeder
import org.openforis.collectone.v2.web.data.repository.WizardSessionRepository
import org.openforis.collectone.v2.web.domain.repository.SurveyDraftEditingRepository
import org.openforis.collectone.v2.web.domain.usecase.CheckWizardSurveyQuotaUseCase
import org.openforis.collectone.v2.web.domain.usecase.ConfigureWizardSurveyDraftUseCase
import org.openforis.collectone.v2.web.domain.usecase.DraftSamplePlotGenerator
import org.openforis.collectone.v2.web.domain.usecase.EvaluateWizardImpactReadinessUseCase
import org.openforis.collectone.v2.web.domain.usecase.FindUnfinishedWizardSurveyUseCase
import org.openforis.collectone.v2.web.domain.usecase.GenerateSamplePlotsUseCase
import org.openforis.collectone.v2.web.domain.usecase.SaveSurveyDraftUseCase
import org.openforis.collectone.v2.web.domain.usecase.SurveyDraftSessionUseCase

/**
 * Coordinates the 6-step Collect One Survey Creation Wizard (`CreateSurveyWizardPage`) by composing
 * its per-step ViewModels ([session], [overview], [purpose], [mapFeatures], [sharing]) over the
 * shared `WizardSessionRepository` and `SurveyDraftEditingRepository`.
 */
class CreateSurveyWizardViewModel(
  val session: WizardSessionViewModel,
  val overview: WizardOverviewViewModel,
  val purpose: WizardPurposeViewModel,
  val mapFeatures: WizardMapFeaturesViewModel,
  val sharing: WizardSharingViewModel,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
) :
  ViewModel(viewModelScopeOn(dispatcher)),
  CreateSurveyWizardActions,
  WizardSessionActions by session,
  WizardOverviewActions by overview,
  WizardPurposeActions by purpose,
  WizardMapFeaturesActions by mapFeatures,
  WizardSharingActions by sharing {

  val events: Flow<CreateSurveyWizardEvent>
    get() = session.events

  val uiState: StateFlow<CreateSurveyWizardUiState>
    get() = session.uiState

  companion object {
    /** Builds the wizard's per-step ViewModels and facade outside Koin (e.g. unit tests). */
    fun create(
      surveyRepository: SurveyRepository,
      surveyEditorRepository: SurveyEditorRepository,
      organizationRepository: OrganizationRepository,
      authRepository: AuthRepository,
      libraryRepository: LibraryRepository,
      createSurveyUseCase: CreateSurveyUseCase,
      draftEditing: SurveyDraftEditingRepository,
      dispatcher: CoroutineDispatcher = ViewModelDispatcher,
      resolveLibraryUseCase: ResolveLibraryUseCase = ResolveLibraryUseCase(),
      exportSurveyDataUseCase: ExportSurveyDataUseCase = ExportSurveyDataUseCase(),
      evaluateImpactReadiness: EvaluateWizardImpactReadinessUseCase =
        EvaluateWizardImpactReadinessUseCase(exportSurveyDataUseCase),
      configureWizardSurveyDraft: ConfigureWizardSurveyDraftUseCase =
        ConfigureWizardSurveyDraftUseCase(),
      findUnfinishedWizardSurvey: FindUnfinishedWizardSurveyUseCase =
        FindUnfinishedWizardSurveyUseCase(surveyEditorRepository),
      checkWizardSurveyQuota: CheckWizardSurveyQuotaUseCase = CheckWizardSurveyQuotaUseCase(),
      outboxSyncRepository: OutboxSyncRepository? = null,
      sampleGenerator: DraftSamplePlotGenerator =
        DraftSamplePlotGenerator(
          draftEditing,
          GenerateSamplePlotsUseCase(),
          organizationRepository,
          CoroutineScope(SupervisorJob() + dispatcher),
        ),
      draftSession: SurveyDraftSessionUseCase =
        SurveyDraftSessionUseCase(
          draftEditing,
          sampleGenerator,
          SaveSurveyDraftUseCase(surveyEditorRepository),
        ),
    ): CreateSurveyWizardViewModel {
      val wizardSession =
        WizardSessionRepository(
          scope = CoroutineScope(SupervisorJob() + dispatcher),
          surveyRepository = surveyRepository,
          organizationRepository = organizationRepository,
          authRepository = authRepository,
          libraryRepository = libraryRepository,
          draftEditing = draftEditing,
          resolveLibraryUseCase = resolveLibraryUseCase,
          evaluateImpactReadiness = evaluateImpactReadiness,
        )
      val seeder =
        WizardDraftSeeder(
          wizardSession = wizardSession,
          surveyEditorRepository = surveyEditorRepository,
          configureWizardSurveyDraft = configureWizardSurveyDraft,
        )
      return CreateSurveyWizardViewModel(
        session =
          WizardSessionViewModel(
            wizardSession = wizardSession,
            seeder = seeder,
            surveyRepository = surveyRepository,
            surveyEditorRepository = surveyEditorRepository,
            organizationRepository = organizationRepository,
            authRepository = authRepository,
            createSurveyUseCase = createSurveyUseCase,
            draftSession = draftSession,
            findUnfinishedWizardSurvey = findUnfinishedWizardSurvey,
            checkWizardSurveyQuota = checkWizardSurveyQuota,
            outboxSyncRepository = outboxSyncRepository,
            dispatcher = dispatcher,
          ),
        overview = WizardOverviewViewModel(wizardSession, dispatcher),
        purpose = WizardPurposeViewModel(wizardSession, seeder, dispatcher),
        mapFeatures = WizardMapFeaturesViewModel(wizardSession, seeder, dispatcher),
        sharing = WizardSharingViewModel(wizardSession, evaluateImpactReadiness, dispatcher),
        dispatcher = dispatcher,
      )
    }
  }
}
