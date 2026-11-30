/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.v2.app.di

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.openforis.collectone.v2.app.ui.dashboard.DashboardExportsViewModel
import org.openforis.collectone.v2.app.ui.dashboard.DashboardSurveysViewModel
import org.openforis.collectone.v2.app.ui.dashboard.DashboardViewModel
import org.openforis.collectone.v2.app.ui.dashboard.UploadsViewModel

/**
 * The dashboard feature's part of the app's dependency graph: its ViewModels, which views get with
 * `koinViewModel()`. `appModules` (in `:shared:app`) includes it.
 */
val dashboardModule: Module = module {
  viewModel { DashboardViewModel(surveyRepository = get()) }
  viewModel {
    DashboardSurveysViewModel(
      surveyRepository = get(),
      organizationRepository = get(),
      authRepository = get(),
      createSurveyUseCase = get(),
      libraryRepository = get(),
      resolveLibraryUseCase = get(),
    )
  }
  viewModel {
    DashboardExportsViewModel(
      surveyRepository = get(),
      libraryRepository = get(),
      resolveLibraryUseCase = get(),
      surveyEditorRepository = get(),
      exportSurveyData = get(),
      entityTableRepository = getOrNull(),
    )
  }
  viewModel {
    UploadsViewModel(
      surveyRepository = get(),
      mutationRepository = get(),
      syncMutationsUseCase = get(),
      impactEventRepository = get(),
    )
  }
}
