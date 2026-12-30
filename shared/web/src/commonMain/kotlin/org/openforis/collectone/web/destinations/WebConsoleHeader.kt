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
package org.openforis.collectone.web.destinations

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.openforis.collectone.app.ui.session.collectActiveSurveyAccess
import org.openforis.collectone.web.navigation.ImpactRoute
import org.openforis.collectone.web.navigation.SurveysRoute
import org.openforis.collectone.web.navigation.WebPageNavigation
import org.openforis.collectone.web.ui.WebAppState
import org.openforis.collectone.web.ui.header.WebAppHeader
import org.openforis.collectone.web.ui.header.WebAppHeaderActions
import org.openforis.collectone.web.ui.header.WebAppHeaderUiState
import org.openforis.collectone.web.ui.header.WebSurveyToolbarUiState
import org.openforis.collectone.web.ui.header.WebTopToolbar
import org.openforis.collectone.web.ui.header.headerSaveStatus
import org.openforis.collectone.web.ui.organization.OrganizationImageryViewModel
import org.openforis.collectone.web.ui.organization.OrganizationLibraryViewModel
import org.openforis.collectone.web.ui.organization.OrganizationViewModel
import org.openforis.collectone.web.ui.sessionViewModel
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorViewModel

// Destinations of the web console's NavHost (see WebConsoleNavHost.kt): each gets its page's
// ViewModels from Koin (the ones several pages share with [sessionViewModel]) and the session's
// state from [WebAppState], renders the stateless page, and asks [WebPageNavigation] for page
// changes, so the rest of the console never sees ViewModels, [WebAppState], or the navigation
// library.

/** The [WebAppHeader] state of every console page, read from [web] and the session's ViewModels. */
@Composable
internal fun rememberWebAppHeaderUiState(web: WebAppState): WebAppHeaderUiState {
  val surveyEditorUiState by sessionViewModel<SurveyEditorViewModel>().uiState.collectAsState()
  val organizationUiState by sessionViewModel<OrganizationViewModel>().uiState.collectAsState()
  val outboxSaveStatus by web.dataHolder.saveStatus.collectAsState()
  val backendError by web.dataHolder.backendError.collectAsState()
  val settingsUiState by web.viewModels.settings.uiState.collectAsState()
  val onboardingUiState by web.viewModels.onboarding.uiState.collectAsState()
  val profile = onboardingUiState.profile
  return WebAppHeaderUiState(
    saveStatus =
      headerSaveStatus(
        isSavingLocally = surveyEditorUiState.session.isSaving || isSavingOrganizations(),
        outbox = outboxSaveStatus,
        // A rejected edit isn't retried (canRetry is false); the header says so until dismissed.
        hasUnacknowledgedRejection = backendError?.canRetry == false,
      ),
    languageCode = settingsUiState.languageCode,
    userName = profile.displayName,
    userEmail = profile.email,
    userInitials = profile.initials,
    userPhotoUrl = profile.photoUrl,
    userOrganizations =
      collectActiveSurveyAccess(web.viewModels, web.dataHolder.appData).affiliation,
    isPlatformAdmin = organizationUiState.isPlatformAdmin,
  )
}

/**
 * Whether a write to an organization, its memberships, its imagery sources, or its library is in
 * flight, from the session's organization ViewModels.
 */
@Composable
internal fun isSavingOrganizations(): Boolean {
  val organizationUiState by sessionViewModel<OrganizationViewModel>().uiState.collectAsState()
  val imageryUiState by sessionViewModel<OrganizationImageryViewModel>().uiState.collectAsState()
  val libraryUiState by sessionViewModel<OrganizationLibraryViewModel>().uiState.collectAsState()
  return organizationUiState.isSaving || imageryUiState.isSaving || libraryUiState.isSaving
}

/**
 * The [WebAppHeader] intents of every console page, applied to [web], the session's organizations,
 * and [navigation].
 */
@Composable
internal fun rememberWebAppHeaderActions(
  web: WebAppState,
  navigation: WebPageNavigation,
): WebAppHeaderActions {
  val organization = sessionViewModel<OrganizationViewModel>()
  return remember(web, navigation, organization) {
    object : WebAppHeaderActions {
      override fun openSurveys() {
        navigation.returnTo(SurveysRoute)
      }

      override fun updateLanguage(languageCode: String) {
        web.viewModels.settings.updateLanguage(languageCode)
      }

      override fun openOrganizations() {
        organization.openOrganizations()
      }

      override fun openAdminPanel() {
        if (organization.uiState.value.isPlatformAdmin) organization.openAdminPanel()
      }

      override fun openImpact() {
        navigation.open(ImpactRoute())
      }
    }
  }
}

/**
 * The [WebAppHeader] of a console page, with its state and intents read from [web] and
 * [navigation]; the other parameters are the page's own parts of the header.
 */
@Composable
internal fun WebConsoleHeader(
  web: WebAppState,
  navigation: WebPageNavigation,
  onSignOut: (() -> Unit)?,
  onLogoClick: (() -> Unit)? = { navigation.returnTo(SurveysRoute) },
  showLanguageSelector: Boolean = true,
  showSaveStatus: Boolean = true,
  showAppOverflowMenu: Boolean = true,
  compactSpacing: Boolean = false,
  navigationIcon: (@Composable () -> Unit)? = null,
  context: @Composable () -> Unit = {},
  actions: (@Composable RowScope.() -> Unit)? = null,
  overflowActions: (@Composable ColumnScope.(dismiss: () -> Unit) -> Unit)? = null,
  overflowContentDescription: String? = null,
) {
  WebAppHeader(
    uiState = rememberWebAppHeaderUiState(web),
    headerActions = rememberWebAppHeaderActions(web, navigation),
    onSignOut = onSignOut,
    onLogoClick = onLogoClick,
    showLanguageSelector = showLanguageSelector,
    showSaveStatus = showSaveStatus,
    showAppOverflowMenu = showAppOverflowMenu,
    compactSpacing = compactSpacing,
    navigationIcon = navigationIcon,
    context = context,
    actions = actions,
    overflowActions = overflowActions,
    overflowContentDescription = overflowContentDescription,
  )
}

/**
 * The active survey as the dashboard's [WebTopToolbar] shows it, read from [web] and the session's
 * ViewModels.
 */
@Composable
internal fun rememberWebSurveyToolbarUiState(web: WebAppState): WebSurveyToolbarUiState {
  val organizationUiState by sessionViewModel<OrganizationViewModel>().uiState.collectAsState()
  val appData by web.dataHolder.appData.collectAsState()
  val access = collectActiveSurveyAccess(web.viewModels, web.dataHolder.appData)
  return WebSurveyToolbarUiState(
    activeSurveyId = appData.activeSurveyId,
    activeSurvey = access.activeSurvey,
    organizationName = access.organization?.name,
    recentSurveys = web.recentSurveys(appData),
    canManageSurvey = access.canManageSurvey(organizationUiState.isPlatformAdmin),
    canCollectData = access.canCollectData,
  )
}
