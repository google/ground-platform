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
package org.openforis.collectone.v2.web.destinations

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.web.navigation.WebPageNavigation
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.web_sign_in
import org.openforis.collectone.v2.web.resources.web_terms_of_service_title
import org.openforis.collectone.v2.web.ui.WebAppState
import org.openforis.collectone.v2.web.ui.common.WebHeaderContext
import org.openforis.collectone.v2.web.ui.onboarding.WebSignInPage
import org.openforis.collectone.v2.web.ui.onboarding.WebTermsOfServicePage

// Destinations of the web console's NavHost (see WebConsoleNavHost.kt): each gets its page's
// ViewModels from Koin (the ones several pages share with [sessionViewModel]) and the session's
// state from [WebAppState], renders the stateless page, and asks [WebPageNavigation] for page
// changes, so the rest of the console never sees ViewModels, [WebAppState], or the navigation
// library.

/** Destination of the [WebSignInPage]: reads its state from [web] and sends its intents back. */
@Composable
internal fun WebSignInDestination(web: WebAppState, navigation: WebPageNavigation) {
  val onboarding = web.viewModels.onboarding
  val onboardingUiState by onboarding.uiState.collectAsState()
  val settingsUiState by web.viewModels.settings.uiState.collectAsState()
  val notice by web.notices.notice.collectAsState()
  WebSignInPage(
    uiState = onboardingUiState,
    actions = onboarding,
    languageCode = settingsUiState.languageCode,
    notice = notice,
    // The web console is always online.
    onSignIn = { onboarding.signInWithGoogle(ignoreOffline = true) },
    onLanguageChange = web.viewModels.settings::updateLanguage,
    header = { headerActions ->
      WebConsoleHeader(
        web = web,
        navigation = navigation,
        onSignOut = null,
        showLanguageSelector = false,
        showSaveStatus = false,
        context = { WebHeaderContext(title = stringResource(Res.string.web_sign_in)) },
        actions = headerActions,
      )
    },
  )
}

/**
 * Destination of the [WebTermsOfServicePage]: reads its state from [web] and sends its intents
 * back.
 */
@Composable
internal fun WebTermsOfServiceDestination(web: WebAppState, navigation: WebPageNavigation) {
  val onboarding = web.viewModels.onboarding
  val onboardingUiState by onboarding.uiState.collectAsState()
  val settingsUiState by web.viewModels.settings.uiState.collectAsState()
  WebTermsOfServicePage(
    uiState = onboardingUiState,
    actions = onboarding,
    languageCode = settingsUiState.languageCode,
    onLanguageChange = web.viewModels.settings::updateLanguage,
    header = { headerActions ->
      WebConsoleHeader(
        web = web,
        navigation = navigation,
        onSignOut = null,
        showLanguageSelector = false,
        showSaveStatus = false,
        context = {
          WebHeaderContext(title = stringResource(Res.string.web_terms_of_service_title))
        },
        actions = headerActions,
      )
    },
  )
}
