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
package org.openforis.collectone.web.di

import org.koin.core.module.Module
import org.koin.core.module.dsl.onClose
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.withOptions
import org.koin.dsl.module
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.web.data.repository.InMemorySurveyDraftEditingRepository
import org.openforis.collectone.web.domain.repository.SurveyDraftEditingRepository
import org.openforis.collectone.web.domain.usecase.DraftSamplePlotGenerator
import org.openforis.collectone.web.ui.surveyeditor.SurveyDatasetsViewModel
import org.openforis.collectone.web.ui.surveyeditor.SurveyDetailsViewModel
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorViewModel
import org.openforis.collectone.web.ui.surveyeditor.SurveyFormsViewModel
import org.openforis.collectone.web.ui.surveyeditor.SurveySharingViewModel

/**
 * The Survey editor's ViewModels, and the working copy of the survey draft they edit: one for the
 * graph's lifetime (the web session), so everything that edits the draft sees the same one.
 *
 * A new module each time it's read: a Koin module keeps the instances of its `single` definitions,
 * so one module loaded into several graphs would make them share a working copy.
 */
val surveyEditorModule: Module
  get() = module {
    single<SurveyDraftEditingRepository> {
        InMemorySurveyDraftEditingRepository(
          surveyRepository = get(),
          surveyEditorRepository = get(),
          impactEventRepository = get(),
        )
      }
      .withOptions { onClose { (it as? AutoCloseable)?.close() } }
    single {
      DraftSamplePlotGenerator(
        draftEditing = get(),
        generateSamplePlots = get(),
        organizationRepository = get(),
        scope = viewModelScopeOn(ViewModelDispatcher),
      )
    }
      .withOptions { onClose { it?.close() } }
    viewModel {
      SurveyEditorViewModel(
        surveyRepository = get(),
        surveyEditorRepository = get(),
        organizationRepository = get(),
        authRepository = get(),
        placeRepository = get(),
        draftEditing = get(),
        generateSamplePlots = get(),
        libraryRepository = get(),
        manageLibraryUseCase = get(),
        resolveLibraryUseCase = get(),
        surveyLifecycle = get(),
        entityTableRepository = getOrNull(),
        settingsRepository = get(),
        sampleGenerator = get(),
      )
    }
    viewModel {
      SurveyDetailsViewModel(
        draftEditing = get(),
        organizationRepository = get(),
        authRepository = get(),
        placeRepository = get(),
        libraryRepository = get(),
        settingsRepository = get(),
      )
    }
    viewModel {
      SurveySharingViewModel(
        draftEditing = get(),
        organizationRepository = get(),
        authRepository = get(),
        surveyEditorRepository = get(),
        inviteCollaboratorUseCase = get(),
      )
    }
    viewModel {
      SurveyDatasetsViewModel(
        draftEditing = get(),
        sampleGenerator = get(),
        generateSamplePlots = get(),
        entityTableRepository = getOrNull(),
        settingsRepository = get(),
      )
    }
    viewModel {
      SurveyFormsViewModel(
        draftEditing = get(),
        organizationRepository = get(),
        authRepository = get(),
        libraryRepository = get(),
        settingsRepository = get(),
      )
    }
  }
