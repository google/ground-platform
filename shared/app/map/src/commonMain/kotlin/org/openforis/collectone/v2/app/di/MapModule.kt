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
package org.openforis.collectone.v2.app.di

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.openforis.collectone.v2.app.domain.repository.NavigationRepository
import org.openforis.collectone.v2.app.domain.repository.SelectionRepository
import org.openforis.collectone.v2.app.ui.map.SurveyMapImageryViewModel
import org.openforis.collectone.v2.app.ui.map.SurveyMapViewModel
import org.openforis.collectone.v2.app.ui.map.SurveyMapWayfindingViewModel

/**
 * The survey map feature's part of the app's dependency graph: its ViewModels, which views get with
 * `koinViewModel()`. `appModules` (in `:shared:app`) includes it.
 */
val mapModule: Module = module {
  viewModel { params ->
    SurveyMapViewModel(
      surveyRepository = get(),
      organizationRepository = get(),
      settingsRepository = get(),
      locationRepository = get(),
      placeRepository = get(),
      connectivityRepository = get(),
      clusterMapFeatures = get(),
      computeWayfindingNavigation = get(),
      selectionRepository = params.getOrNull<SelectionRepository>() ?: get(),
      navigationRepository = params.getOrNull<NavigationRepository>() ?: get(),
      offlineMapRepository = get(),
    )
  }
  viewModel { params ->
    SurveyMapWayfindingViewModel(
      surveyRepository = get(),
      settingsRepository = get(),
      locationRepository = get(),
      selectionRepository = params.getOrNull<SelectionRepository>() ?: get(),
      navigationRepository = params.getOrNull<NavigationRepository>() ?: get(),
      computeWayfindingNavigation = get(),
    )
  }
  viewModel {
    SurveyMapImageryViewModel(
      surveyRepository = get(),
      organizationRepository = get(),
      overlayTileUrls = getOrNull(),
    )
  }
}
