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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.web.navigation.CreateSurveyRoute
import org.openforis.collectone.v2.web.navigation.ImpactRoute
import org.openforis.collectone.v2.web.navigation.SurveyDashboardRoute
import org.openforis.collectone.v2.web.navigation.SurveyEditorRoute
import org.openforis.collectone.v2.web.navigation.SurveysRoute
import org.openforis.collectone.v2.web.navigation.WebPageNavigation
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.org_back_to_organizations
import org.openforis.collectone.v2.web.resources.org_back_to_surveys
import org.openforis.collectone.v2.web.resources.org_create_organization
import org.openforis.collectone.v2.web.resources.org_create_survey
import org.openforis.collectone.v2.web.resources.org_directory_summary
import org.openforis.collectone.v2.web.resources.org_impact
import org.openforis.collectone.v2.web.resources.org_organization_label
import org.openforis.collectone.v2.web.resources.org_organizations_title
import org.openforis.collectone.v2.web.resources.org_view_impact
import org.openforis.collectone.v2.web.ui.WebAppState
import org.openforis.collectone.v2.web.ui.common.WebHeaderButton
import org.openforis.collectone.v2.web.ui.common.WebHeaderContext
import org.openforis.collectone.v2.web.ui.common.WebHeaderSupportingText
import org.openforis.collectone.v2.web.ui.organization.OrganizationHeaderContext
import org.openforis.collectone.v2.web.ui.organization.OrganizationImageryViewModel
import org.openforis.collectone.v2.web.ui.organization.OrganizationLibraryViewModel
import org.openforis.collectone.v2.web.ui.organization.OrganizationMembersViewModel
import org.openforis.collectone.v2.web.ui.organization.OrganizationPage
import org.openforis.collectone.v2.web.ui.organization.OrganizationTab
import org.openforis.collectone.v2.web.ui.organization.OrganizationUiState
import org.openforis.collectone.v2.web.ui.organization.OrganizationViewModel
import org.openforis.collectone.v2.web.ui.organization.OrganizationsPage
import org.openforis.collectone.v2.web.ui.sessionViewModel

// Destinations of the web console's NavHost (see WebConsoleNavHost.kt): each gets its page's
// ViewModels from Koin (the ones several pages share with [sessionViewModel]) and the session's
// state from [WebAppState], renders the stateless page, and asks [WebPageNavigation] for page
// changes, so the rest of the console never sees ViewModels, [WebAppState], or the navigation
// library.

/**
 * Destination of the [OrganizationsPage]: reads its state from [web] and sends its intents back.
 */
@Composable
internal fun OrganizationsDestination(
  web: WebAppState,
  navigation: WebPageNavigation,
  onSignOut: () -> Unit,
) {
  val organization = sessionViewModel<OrganizationViewModel>()
  val members = sessionViewModel<OrganizationMembersViewModel>()
  val uiState by organization.uiState.collectAsState()
  val hasCompletedInitialSync by web.dataHolder.hasCompletedInitialSync.collectAsState()
  OrganizationsPage(
    uiState = uiState,
    actions = organization,
    membershipActions = members,
    isLoading = !hasCompletedInitialSync && uiState.organizations.isEmpty(),
    isSaving = isSavingOrganizations(),
    header = { onCreateOrganizationClick ->
      WebConsoleHeader(
        web = web,
        navigation = navigation,
        onSignOut = onSignOut,
        navigationIcon = {
          IconButton(onClick = { navigation.returnTo(SurveysRoute) }) {
            Icon(
              Icons.AutoMirrored.Outlined.ArrowBack,
              contentDescription = stringResource(Res.string.org_back_to_surveys),
            )
          }
        },
        context = {
          WebHeaderContext(title = stringResource(Res.string.org_organizations_title)) {
            WebHeaderSupportingText(
              stringResource(
                Res.string.org_directory_summary,
                uiState.signedInUserOrganizations.size,
                uiState.organizations.size,
              )
            )
          }
        },
        actions = {
          WebHeaderButton(
            text = stringResource(Res.string.org_impact),
            icon = Icons.Outlined.Insights,
            onClick = { navigation.open(ImpactRoute()) },
          )
          WebHeaderButton(
            text = stringResource(Res.string.org_create_organization),
            icon = Icons.Outlined.Add,
            onClick = onCreateOrganizationClick,
            tonal = true,
          )
        },
      )
    },
  )
}

/**
 * Destination of the [OrganizationPage] (also the admin panel): reads its state from [web] and
 * sends its intents back. It opens on [initialTab] (or the page's default tab), and reports the tab
 * the user picks to [onTabChange] so it can be part of the URL.
 */
@Composable
internal fun OrganizationDestination(
  web: WebAppState,
  navigation: WebPageNavigation,
  onSignOut: () -> Unit,
  initialTab: OrganizationTab? = null,
  onTabChange: (OrganizationTab) -> Unit = {},
) {
  val organizationViewModel = sessionViewModel<OrganizationViewModel>()
  val membersViewModel = sessionViewModel<OrganizationMembersViewModel>()
  val imageryViewModel = sessionViewModel<OrganizationImageryViewModel>()
  val libraryViewModel = sessionViewModel<OrganizationLibraryViewModel>()
  val uiState by organizationViewModel.uiState.collectAsState()
  val libraryUiState by libraryViewModel.uiState.collectAsState()
  val dashboardState by web.viewModels.dashboard.uiState.collectAsState()
  val dashboardSurveysState by web.viewModels.dashboardSurveys.uiState.collectAsState()
  val hasCompletedInitialSync by web.dataHolder.hasCompletedInitialSync.collectAsState()
  val isLoading = !hasCompletedInitialSync
  Box(modifier = Modifier.fillMaxSize()) {
    androidx.compose.runtime.CompositionLocalProvider(
      org.openforis.collectone.v2.web.ui.organization.LocalClientVersionRepository provides
        web.dataHolder.clientVersionRepository
    ) {
      OrganizationPage(
        uiState = uiState,
        library = libraryUiState,
        actions = organizationViewModel,
        membershipActions = membersViewModel,
        imageryActions = imageryViewModel,
        libraryActions = libraryViewModel,
        isSaving = isSavingOrganizations(),
        onOpenImpact = { organizationId -> navigation.open(ImpactRoute(organizationId)) },
        sidePanelWidthDp = dashboardState.layout.sidePanelWidthDp,
        onSidePanelWidthChange = web.viewModels.dashboard::updateSidePanelWidth,
        onOpenSurvey = { surveyId -> navigation.open(SurveyDashboardRoute(surveyId)) },
        onCreateSurvey = { request ->
          navigation.open(SurveyEditorRoute(web.createSurvey(request)))
        },
        onOpenCreateSurveyWizard = { organizationId ->
          navigation.open(CreateSurveyRoute(organizationId))
        },
        surveyLibrary = dashboardSurveysState::surveyLibrary,
        isLoading = isLoading,
        initialTab = initialTab,
        onTabChange = onTabChange,
        header = { onCreateSurveyClick ->
          OrganizationPageHeader(
            web = web,
            navigation = navigation,
            onSignOut = onSignOut,
            uiState = uiState,
            onBack = organizationViewModel::openOrganizations,
            onCreateSurveyClick = onCreateSurveyClick,
          )
        },
      )
    }
  }
}

/** The header of the [OrganizationPage]: the open organization of [uiState] and its buttons. */
@Composable
private fun OrganizationPageHeader(
  web: WebAppState,
  navigation: WebPageNavigation,
  onSignOut: () -> Unit,
  uiState: OrganizationUiState,
  onBack: () -> Unit,
  onCreateSurveyClick: () -> Unit,
) {
  val organization = uiState.openOrganization
  WebConsoleHeader(
    web = web,
    navigation = navigation,
    onSignOut = onSignOut,
    navigationIcon = {
      IconButton(onClick = { onBack() }) {
        Icon(
          Icons.AutoMirrored.Outlined.ArrowBack,
          contentDescription = stringResource(Res.string.org_back_to_organizations),
        )
      }
    },
    context = {
      if (organization != null) {
        OrganizationHeaderContext(
          organization = organization,
          surveyCount = uiState.surveyCountInOrganization(organization.id),
        )
      } else {
        WebHeaderContext(title = stringResource(Res.string.org_organization_label))
      }
    },
    actions = {
      if (organization != null && !organization.isSynthetic) {
        WebHeaderButton(
          text = stringResource(Res.string.org_view_impact),
          icon = Icons.Outlined.Insights,
          onClick = { navigation.open(ImpactRoute(organization.id)) },
        )
      }
      // Nobody creates surveys in "All users": isMemberOf is false for it.
      if (organization != null && uiState.isMemberOf(organization)) {
        WebHeaderButton(
          text = stringResource(Res.string.org_create_survey),
          icon = Icons.Outlined.Add,
          onClick = onCreateSurveyClick,
          tonal = true,
        )
      }
    },
  )
}
