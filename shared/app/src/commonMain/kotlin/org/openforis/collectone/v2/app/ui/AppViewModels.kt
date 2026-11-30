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
package org.openforis.collectone.v2.app.ui

import androidx.compose.runtime.Composable
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import org.openforis.collectone.v2.app.di.AppDataHolder
import org.openforis.collectone.v2.app.ui.dashboard.DashboardExportsViewModel
import org.openforis.collectone.v2.app.ui.dashboard.DashboardSurveysViewModel
import org.openforis.collectone.v2.app.ui.dashboard.DashboardViewModel
import org.openforis.collectone.v2.app.ui.dashboard.UploadsViewModel
import org.openforis.collectone.v2.app.ui.datacollection.DataCollectionViewModel
import org.openforis.collectone.v2.app.ui.datacollection.RecordSharingViewModel
import org.openforis.collectone.v2.app.ui.listsearch.ListSearchViewModel
import org.openforis.collectone.v2.app.ui.map.SurveyMapImageryViewModel
import org.openforis.collectone.v2.app.ui.map.SurveyMapViewModel
import org.openforis.collectone.v2.app.ui.map.SurveyMapWayfindingViewModel
import org.openforis.collectone.v2.app.ui.onboarding.OnboardingViewModel
import org.openforis.collectone.v2.app.ui.settings.SettingsViewModel

/**
 * The feature ViewModels of one client session, which both clients use and a
 * [org.openforis.collectone.v2.app.ui.session.SessionCoordinator] wires together.
 */
data class AppViewModels(
  val settings: SettingsViewModel,
  val onboarding: OnboardingViewModel,
  val surveyMap: SurveyMapViewModel,
  val surveyMapWayfinding: SurveyMapWayfindingViewModel,
  val surveyMapImagery: SurveyMapImageryViewModel,
  val dashboard: DashboardViewModel,
  val dashboardSurveys: DashboardSurveysViewModel,
  val dashboardExports: DashboardExportsViewModel,
  val uploads: UploadsViewModel,
  val dataCollection: DataCollectionViewModel,
  val recordSharing: RecordSharingViewModel,
  val listSearch: ListSearchViewModel,
) {
  companion object {
    /**
     * New ViewModels from [dataHolder]'s graph that no `ViewModelStoreOwner` keeps, for sessions
     * built outside composition (tests and the workbench). Each session gets its own selection and
     * navigation repositories so sessions sharing [dataHolder] stay isolated.
     */
    fun create(dataHolder: AppDataHolder, isAlwaysOnline: Boolean = false): AppViewModels {
      val selectionRepository = dataHolder.newSelectionRepository()
      val navigationRepository = dataHolder.newNavigationRepository()
      return AppViewModels(
        settings = dataHolder.newViewModel(),
        onboarding = dataHolder.newViewModel(),
        surveyMap = dataHolder.newViewModel(selectionRepository, navigationRepository),
        surveyMapWayfinding = dataHolder.newViewModel(selectionRepository, navigationRepository),
        surveyMapImagery = dataHolder.newViewModel(),
        dashboard = dataHolder.newViewModel(),
        dashboardSurveys = dataHolder.newViewModel(),
        dashboardExports = dataHolder.newViewModel(),
        uploads = dataHolder.newViewModel(),
        dataCollection = dataHolder.newViewModel(selectionRepository),
        recordSharing = dataHolder.newViewModel(),
        listSearch = dataHolder.newViewModel(isAlwaysOnline),
      )
    }
  }
}

/**
 * The [AppViewModels] of the current `ViewModelStoreOwner` (the Android activity, or the browser
 * window), from the Koin graph: they outlive configuration changes and restore their saved state
 * after Android process death.
 */
@Composable
fun koinAppViewModels(isAlwaysOnline: Boolean = false): AppViewModels =
  AppViewModels(
    settings = koinViewModel(),
    onboarding = koinViewModel(),
    surveyMap = koinViewModel(),
    surveyMapWayfinding = koinViewModel(),
    surveyMapImagery = koinViewModel(),
    dashboard = koinViewModel(),
    dashboardSurveys = koinViewModel(),
    dashboardExports = koinViewModel(),
    uploads = koinViewModel(),
    dataCollection = koinViewModel(),
    recordSharing = koinViewModel(),
    listSearch = koinViewModel { parametersOf(isAlwaysOnline) },
  )
