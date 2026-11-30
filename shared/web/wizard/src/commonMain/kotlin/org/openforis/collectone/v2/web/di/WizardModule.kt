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
package org.openforis.collectone.v2.web.di

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.openforis.collectone.v2.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.v2.web.data.repository.WizardDraftSeeder
import org.openforis.collectone.v2.web.data.repository.WizardSessionRepository
import org.openforis.collectone.v2.web.domain.usecase.CheckWizardSurveyQuotaUseCase
import org.openforis.collectone.v2.web.domain.usecase.ConfigureWizardSurveyDraftUseCase
import org.openforis.collectone.v2.web.domain.usecase.EvaluateWizardImpactReadinessUseCase
import org.openforis.collectone.v2.web.domain.usecase.FindUnfinishedWizardSurveyUseCase
import org.openforis.collectone.v2.web.domain.usecase.SaveSurveyDraftUseCase
import org.openforis.collectone.v2.web.domain.usecase.SurveyDraftSessionUseCase
import org.openforis.collectone.v2.web.ui.wizard.CreateSurveyWizardViewModel
import org.openforis.collectone.v2.web.ui.wizard.WizardMapFeaturesViewModel
import org.openforis.collectone.v2.web.ui.wizard.WizardOverviewViewModel
import org.openforis.collectone.v2.web.ui.wizard.WizardPurposeViewModel
import org.openforis.collectone.v2.web.ui.wizard.WizardSessionViewModel
import org.openforis.collectone.v2.web.ui.wizard.WizardSharingViewModel

/**
 * The Survey Creation Wizard's session repository and per-step ViewModels, editing through the
 * session's shared `SurveyDraftEditingRepository`.
 */
val wizardModule: Module
  get() = module {
    single {
      WizardSessionRepository(
        scope = CoroutineScope(SupervisorJob() + ViewModelDispatcher),
        surveyRepository = get(),
        organizationRepository = get(),
        authRepository = get(),
        libraryRepository = get(),
        draftEditing = get(),
        resolveLibraryUseCase = get(),
        evaluateImpactReadiness = EvaluateWizardImpactReadinessUseCase(get()),
      )
    }
    single {
      WizardDraftSeeder(
        wizardSession = get(),
        surveyEditorRepository = get(),
        configureWizardSurveyDraft = ConfigureWizardSurveyDraftUseCase(),
      )
    }
    viewModel {
      val surveyEditorRepository =
        get<org.openforis.collectone.v2.app.domain.repository.SurveyEditorRepository>()
      WizardSessionViewModel(
        wizardSession = get(),
        seeder = get(),
        surveyRepository = get(),
        surveyEditorRepository = surveyEditorRepository,
        organizationRepository = get(),
        authRepository = get(),
        createSurveyUseCase = get(),
        draftSession =
          SurveyDraftSessionUseCase(
            draftEditing = get(),
            sampleGenerator = get(),
            saveSurveyDraft = SaveSurveyDraftUseCase(surveyEditorRepository),
          ),
        findUnfinishedWizardSurvey = FindUnfinishedWizardSurveyUseCase(surveyEditorRepository),
        checkWizardSurveyQuota = CheckWizardSurveyQuotaUseCase(),
        outboxSyncRepository = getOrNull(),
      )
    }
    viewModel { WizardOverviewViewModel(wizardSession = get()) }
    viewModel { WizardPurposeViewModel(wizardSession = get(), seeder = get()) }
    viewModel { WizardMapFeaturesViewModel(wizardSession = get(), seeder = get()) }
    viewModel {
      WizardSharingViewModel(
        wizardSession = get(),
        evaluateImpactReadiness = EvaluateWizardImpactReadinessUseCase(get()),
      )
    }
    viewModel {
      CreateSurveyWizardViewModel(
        session = get(),
        overview = get(),
        purpose = get(),
        mapFeatures = get(),
        sharing = get(),
      )
    }
  }
