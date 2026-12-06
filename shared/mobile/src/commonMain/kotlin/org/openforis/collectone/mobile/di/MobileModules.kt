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
package org.openforis.collectone.mobile.di

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.openforis.collectone.app.di.AppConfig
import org.openforis.collectone.app.di.appModules
import org.openforis.collectone.app.di.platformModule
import org.openforis.collectone.app.domain.repository.AuthRepository
import org.openforis.collectone.app.domain.repository.UserDataSyncRepository
import org.openforis.collectone.core.version.ClientVersionHeaders
import org.openforis.collectone.mobile.MobileLaunchViewModel
import org.openforis.collectone.mobile.ui.debug.DebugViewModel
import org.openforis.collectone.mobile.ui.navigation.MainSurveyViewModel
import org.openforis.collectone.mobile.ui.offlinemaps.OfflineAreaSelectionViewModel
import org.openforis.collectone.mobile.ui.offlinemaps.OfflineMapsViewModel

/**
 * The mobile app's dependency graph for the user data service at [userDataServiceUrl]: the shared
 * modules, keeping only the surveys the user downloaded, plus [mobileViewModelModule].
 */
fun mobileModules(userDataServiceUrl: String, platform: Module = platformModule()): List<Module> =
  appModules(
    AppConfig(
      userDataServiceUrl = userDataServiceUrl,
      syncDownloadedSurveysOnly = true,
      clientPlatform = ClientVersionHeaders.PLATFORM_MOBILE,
    ),
    platform,
  ) + mobileViewModelModule

/** ViewModels only the mobile app uses. */
val mobileViewModelModule: Module = module {
  viewModel { MainSurveyViewModel(savedState = get()) }
  viewModel { DebugViewModel(debugRepository = get()) }
  viewModel {
    OfflineAreaSelectionViewModel(
      offlineMapRepository = get(),
      estimateOfflineArea = get(),
      saveOfflineArea = get(),
    )
  }
  viewModel {
    OfflineMapsViewModel(
      offlineMapRepository = get(),
      mutationRepository = get(),
      surveyRepository = get(),
      estimateDeviceStorage = get(),
    )
  }
  viewModel {
    MobileLaunchViewModel(
      restoredSession = get<AuthRepository>().observeRestoredSession(),
      hasLoadedLocalData = get<UserDataSyncRepository>().hasLoadedLocalData,
      surveyRepository = get(),
    )
  }
}
