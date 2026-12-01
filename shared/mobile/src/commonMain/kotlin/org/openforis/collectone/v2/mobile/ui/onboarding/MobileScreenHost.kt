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
package org.openforis.collectone.v2.mobile.ui.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.ui.common.DemoBadge
import org.openforis.collectone.v2.app.ui.common.device.LocalMobileTopInset
import org.openforis.collectone.v2.app.ui.session.BackendErrorBanner
import org.openforis.collectone.v2.app.ui.session.UserDataSyncErrorBanner
import org.openforis.collectone.v2.core.version.MobileUpdateStatus
import org.openforis.collectone.v2.mobile.ui.MobileAppState
import org.openforis.collectone.v2.mobile.ui.navigation.MobileNavHost
import org.openforis.collectone.v2.mobile.ui.navigation.MobileRoute
import org.openforis.collectone.v2.mobile.ui.version.MobileUpdateRequiredScreen
import org.openforis.collectone.v2.mobile.ui.version.MobileUpdateSuggestedBanner

/**
 * Host of the Collect One mobile app's screens ([MobileNavHost], driven by [navController]) with
 * the sync and backend error banners over them. Nothing sits below the screens, so each one reaches
 * the bottom of the display; the app's version and attribution are in the navigation drawer. The
 * screens:
 * 1. Sign In Screen (Sign in with Google only)
 * 2. Terms of Service Screen
 * 3. Download Survey Screen (with search by name or location, map thumbnail, and downloaded
 *    indicator)
 * 4. Main Survey UI (Map & List Views, Layers toggle, simplestyle-spec Marker Progression ○ → ◐ →
 *    ✓, and Navigation Drawer), its drawer pages, and the data collection form
 */
@Composable
fun MobileScreenHost(
  state: MobileAppState,
  navController: NavHostController = rememberNavController(),
) {
  val topInset = LocalMobileTopInset.current
  val clientVersionRepository = state.dataHolder.clientVersionRepository
  val updateStatus by clientVersionRepository.updateStatus.collectAsState()
  val isSuggestionDismissed by clientVersionRepository.isSuggestionDismissed.collectAsState()
  val scope = rememberCoroutineScope()
  var isCheckingUpdate by remember { mutableStateOf(false) }

  LaunchedEffect(clientVersionRepository) { clientVersionRepository.refreshPolicy() }

  Box(modifier = Modifier.fillMaxSize()) {
    MobileNavHost(state, navController)
    val syncState by state.dataHolder.userDataSyncState.collectAsState()
    val backendError by state.dataHolder.backendError.collectAsState()
    val isOnline by state.dataHolder.connectivityRepository.observeIsOnline().collectAsState()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val onDownloadSurvey =
      backStackEntry?.destination?.hasRoute(MobileRoute.DownloadSurvey::class) == true
    val isUpdateRequired = updateStatus is MobileUpdateStatus.Required
    if (!isUpdateRequired) {
      Column(
        modifier = Modifier.align(Alignment.TopCenter).padding(top = topInset),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        val suggested = updateStatus as? MobileUpdateStatus.Suggested
        if (suggested != null && !isSuggestionDismissed) {
          MobileUpdateSuggestedBanner(
            status = suggested,
            onDismiss = clientVersionRepository::dismissSuggestion,
          )
        }
        if (
          showsUserDataSyncErrorBanner(isOnline = isOnline, onDownloadSurvey = onDownloadSurvey)
        ) {
          UserDataSyncErrorBanner(
            state = syncState,
            onRetry = state.dataHolder::retryUserDataSync,
          )
        }
        BackendErrorBanner(
          error = backendError,
          onRetry = state.dataHolder::retryBackendSync,
          onDismiss = state.dataHolder::dismissBackendError,
        )
      }
    }
    DemoBadge(modifier = Modifier.align(Alignment.TopEnd).padding(top = topInset))
    val required = updateStatus as? MobileUpdateStatus.Required
    if (required != null) {
      MobileUpdateRequiredScreen(
        status = required,
        isChecking = isCheckingUpdate,
        onCheckAgain = {
          if (!isCheckingUpdate) {
            isCheckingUpdate = true
            scope.launch {
              try {
                clientVersionRepository.refreshPolicy()
                state.dataHolder.retryUserDataSync()
              } finally {
                isCheckingUpdate = false
              }
            }
          }
        },
      )
    }
  }
}
