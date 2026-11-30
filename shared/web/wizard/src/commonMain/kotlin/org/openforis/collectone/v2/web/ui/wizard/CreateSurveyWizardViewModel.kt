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
import org.openforis.collectone.v2.web.domain.usecase.CheckWizardSurveyQuotaUseCase
import org.openforis.collectone.v2.web.domain.usecase.ConfigureWizardSurveyDraftUseCase
import org.openforis.collectone.v2.web.domain.usecase.EvaluateWizardImpactReadinessUseCase
import org.openforis.collectone.v2.web.domain.usecase.FindUnfinishedWizardSurveyUseCase
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyEditorViewModels

/**
 * Coordinates the 6-step Collect One Survey Creation Wizard (`CreateSurveyWizardPage`) and keeps
 * its working survey synchronized with [SurveyEditorViewModel] so the embedded Survey area,
 * Sampling design, Form editor, and Sharing components operate on the live draft.
 *
 * This class only assembles the wizard and exposes it. The session and screen state are
 * [CreateSurveyWizardStore]'s; starting, stepping, and finishing are [WizardSessionHandler]'s; each
 * step's intents are implemented by its handler ([WizardOverviewHandler], [WizardPurposeHandler],
 * [WizardMapFeaturesHandler], [WizardSharingStepHandler]); and [WizardDraftSeeder] applies to the
 * draft what the steps' choices call for.
 */
class CreateSurveyWizardViewModel private constructor(private val parts: CreateSurveyWizardParts) :
  ViewModel(parts.core.scope),
  CreateSurveyWizardActions,
  WizardSessionActions by parts.session,
  WizardOverviewActions by parts.overview,
  WizardPurposeActions by parts.purpose,
  WizardMapFeaturesActions by parts.mapFeatures,
  WizardSharingActions by parts.sharing {

  constructor(
    surveyRepository: SurveyRepository,
    surveyEditorRepository: SurveyEditorRepository,
    organizationRepository: OrganizationRepository,
    authRepository: AuthRepository,
    libraryRepository: LibraryRepository,
    createSurveyUseCase: CreateSurveyUseCase,
    surveyEditor: SurveyEditorViewModels,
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
    /**
     * The sync engine's outbox, to wait until the server has accepted the new survey before leaving
     * the wizard; `null` when there's no sync engine (changes are then saved once stored locally).
     */
    outboxSyncRepository: OutboxSyncRepository? = null,
  ) : this(
    CreateSurveyWizardStore(
        scope = viewModelScopeOn(dispatcher),
        surveyRepository = surveyRepository,
        organizationRepository = organizationRepository,
        libraryRepository = libraryRepository,
        surveyEditor = surveyEditor,
        resolveLibraryUseCase = resolveLibraryUseCase,
        evaluateImpactReadiness = evaluateImpactReadiness,
      )
      .let { core ->
        val seeder =
          WizardDraftSeeder(
            core,
            surveyEditorRepository = surveyEditorRepository,
            surveyEditor = surveyEditor,
            configureWizardSurveyDraft = configureWizardSurveyDraft,
          )
        val overview = WizardOverviewHandler(core, surveyEditor = surveyEditor)
        val sharing =
          WizardSharingStepHandler(
            core,
            surveyEditor = surveyEditor,
            evaluateImpactReadiness = evaluateImpactReadiness,
          )
        val session =
          WizardSessionHandler(
            core,
            overviewHandler = overview,
            seederHandler = seeder,
            sharingHandler = sharing,
            surveyRepository = surveyRepository,
            surveyEditorRepository = surveyEditorRepository,
            organizationRepository = organizationRepository,
            authRepository = authRepository,
            createSurveyUseCase = createSurveyUseCase,
            surveyEditor = surveyEditor,
            findUnfinishedWizardSurvey = findUnfinishedWizardSurvey,
            checkWizardSurveyQuota = checkWizardSurveyQuota,
            outboxSyncRepository = outboxSyncRepository,
          )
        val mapFeatures =
          WizardMapFeaturesHandler(core, seederHandler = seeder, surveyEditor = surveyEditor)
        val purpose =
          WizardPurposeHandler(
            core,
            mapFeaturesHandler = mapFeatures,
            seederHandler = seeder,
            surveyEditor = surveyEditor,
          )
        CreateSurveyWizardParts(core, seeder, session, overview, purpose, mapFeatures, sharing)
      }
  )

  val events: Flow<CreateSurveyWizardEvent>
    get() = parts.session.events

  val uiState: StateFlow<CreateSurveyWizardUiState>
    get() = parts.core.uiState
}
