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
package org.openforis.collectone.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import org.openforis.collectone.app.domain.repository.DeviceInfoProvider
import org.openforis.collectone.app.domain.repository.FeedbackRepository
import org.openforis.collectone.app.ui.common.ProvideAppLocale
import org.openforis.collectone.app.ui.common.device.LocalMobileTopInset
import org.openforis.collectone.mobile.ui.MobileAppState
import org.openforis.collectone.mobile.ui.feedback.FeedbackHost
import org.openforis.collectone.mobile.ui.navigation.feedbackElementId
import org.openforis.collectone.mobile.ui.onboarding.MobileScreenHost
import org.openforis.collectone.ui.AppTheme
import org.openforis.collectone.ui.LocalInteractivePointerIcon
import org.openforis.collectone.ui.controls.Surface

/**
 * Root of the Collect One mobile app, shared by every mobile host (`androidApp`, `iosApp`, and the
 * Wasm mobile build): `Sign In` → `Terms of Service` → `Download survey` → `Main Survey UI`.
 *
 * Hosts build [state] with [MobileAppSession], whose Koin graph the screens get their ViewModels
 * from. The screens are destinations of one navigation graph driven by [navController], which also
 * handles the system Back gesture; hosts pass their own controller to bind it to the browser
 * history. The root surface turns transparent while the basemap shows, because on web the Mapbox
 * basemap renders behind the Compose canvas. On the main map screen, the top safe-drawing inset is
 * transparent and passed down via [LocalMobileTopInset] so the map extends edge-to-edge behind the
 * status bar while floating overlays stay below the inset.
 *
 * Hover feedback (the pointing-hand cursor and the hover highlight around controls) is turned off
 * for the whole mobile app; it belongs to the web console, where a mouse hovers.
 *
 * The areas behind the system bars take the color of the container next to them
 * ([mobileSystemBarBackdrops]), so the top bar of a screen continues behind the status bar and its
 * bottom container (such as the map's bottom sheet) behind the navigation bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileApp(
  state: MobileAppState,
  navController: NavHostController = rememberNavController(),
) {
  val settingsUiState by state.viewModels.settings.uiState.collectAsState()
  val onboardingUiState by state.viewModels.onboarding.uiState.collectAsState()
  val dataCollectionUiState by state.viewModels.dataCollection.uiState.collectAsState()
  OpenSharedSurveyLinks(
    state = state,
    // Read here so the survey opens as soon as the user is past onboarding or closes a form.
    canOpen =
      onboardingUiState.isSignedIn &&
        onboardingUiState.hasAcceptedTerms &&
        !dataCollectionUiState.isDataCollectionFormOpen &&
        state.canOpenSharedSurvey(),
  )
  ProvideAppLocale(settingsUiState.languageCode) {
    // The mobile app is touch-first, including when it runs in a browser for testing: no hand
    // cursor and no hover highlight, which would stick to the last tapped control.
    AppTheme(
      darkTheme = settingsUiState.isDarkTheme,
      interactivePointerIcon = PointerIcon.Default,
    ) {
      CompositionLocalProvider(LocalRippleConfiguration provides TouchRippleConfiguration) {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color =
            if (state.isMapShowing(dataCollectionUiState)) Color.Transparent
            else MaterialTheme.colorScheme.surface,
        ) {
          val backdrops = currentSystemBarBackdrops(state, dataCollectionUiState)
          val safeDrawingInsets = WindowInsets.safeDrawing
          val isTopInsetTransparent = backdrops.top == SystemBarBackdrop.MAP
          val topInsetPadding =
            if (isTopInsetTransparent) {
              safeDrawingInsets.asPaddingValues().calculateTopPadding()
            } else {
              0.dp
            }
          // The strips below take the top and bottom insets; screens only see the top one where
          // they
          // draw behind the status bar themselves.
          val consumedInsets =
            if (isTopInsetTransparent) {
              safeDrawingInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            } else {
              safeDrawingInsets
            }
          CompositionLocalProvider(LocalMobileTopInset provides topInsetPadding) {
            Column(modifier = Modifier.fillMaxSize()) {
              if (!isTopInsetTransparent) {
                Spacer(
                  modifier =
                    Modifier.fillMaxWidth()
                      .windowInsetsTopHeight(safeDrawingInsets)
                      .background(backdrops.top.color())
                )
              }
              Box(
                modifier =
                  Modifier.weight(1f)
                    .fillMaxWidth()
                    .windowInsetsPadding(safeDrawingInsets.only(WindowInsetsSides.Horizontal))
                    .consumeWindowInsets(consumedInsets)
              ) {
                FeedbackHost(
                  feedbackRepository = state.dataHolder.koin.get<FeedbackRepository>(),
                  deviceInfoProvider = state.dataHolder.koin.get<DeviceInfoProvider>(),
                  fallbackElementId = { state.currentRoute.feedbackElementId() },
                  reporterName = { onboardingUiState.profile.displayName },
                  reporterEmail = { onboardingUiState.profile.email },
                ) {
                  MobileScreenHost(state, navController)
                }
              }
              Spacer(
                modifier =
                  Modifier.fillMaxWidth()
                    .windowInsetsBottomHeight(safeDrawingInsets)
                    .background(backdrops.bottom.color())
              )
            }
          }
        }
      }
    }
  }
}

/**
 * Opens the survey of a share link or QR code the host was opened with ([SurveyLinks]) as soon as
 * it [canOpen] ([MobileAppState.canOpenSharedSurvey]): right away for a signed-in user, or after
 * they sign in and accept the Terms of Service.
 */
@Composable
private fun OpenSharedSurveyLinks(state: MobileAppState, canOpen: Boolean) {
  val pendingSurveyId by SurveyLinks.pendingSurveyId.collectAsState()
  LaunchedEffect(state, pendingSurveyId, canOpen) {
    val surveyId = pendingSurveyId
    if (surveyId != null && canOpen && SurveyLinks.consume(surveyId)) {
      state.openSharedSurvey(surveyId)
    }
  }
}

/**
 * Turns hover feedback (the pointing-hand cursor and the hover highlight around controls) off for
 * [content]. [MobileApp] does this itself; hosts that show the mobile app's screens in their own
 * frame (a preview device in a browser) wrap the screens in this, so they behave as on a phone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileTouchFeedback(content: @Composable () -> Unit) {
  CompositionLocalProvider(
    LocalInteractivePointerIcon provides PointerIcon.Default,
    LocalRippleConfiguration provides TouchRippleConfiguration,
    content = content,
  )
}

/**
 * Material 3's ripple with its default pressed, focused, and dragged highlights and no hover
 * highlight.
 */
@OptIn(ExperimentalMaterial3Api::class)
internal val TouchRippleConfiguration =
  RippleConfiguration(
    rippleAlpha =
      RippleAlpha(
        draggedAlpha = 0.16f,
        focusedAlpha = 0.10f,
        hoveredAlpha = 0f,
        pressedAlpha = 0.10f,
      )
  )
