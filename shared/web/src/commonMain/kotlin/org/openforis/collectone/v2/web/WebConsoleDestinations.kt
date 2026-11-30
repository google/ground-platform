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
package org.openforis.collectone.v2.web

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.v2.app.ui.datacollection.BottomSheetSearchableListContent
import org.openforis.collectone.v2.app.ui.session.SurveyRecordsUiStates
import org.openforis.collectone.v2.app.ui.session.collectActiveSurveyAccess
import org.openforis.collectone.v2.app.ui.session.collectSurveyRecordsUiStates
import org.openforis.collectone.v2.app.ui.session.entityDetailsUiState
import org.openforis.collectone.v2.app.ui.session.searchableListUiState
import org.openforis.collectone.v2.app.ui.session.submissionDetailsUiState
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.web.domain.model.ImpactFormat
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.v2.web.navigation.CreateSurveyRoute
import org.openforis.collectone.v2.web.navigation.ImpactRoute
import org.openforis.collectone.v2.web.navigation.RouteSegments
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
import org.openforis.collectone.v2.web.resources.web_create_survey
import org.openforis.collectone.v2.web.resources.web_impact
import org.openforis.collectone.v2.web.resources.web_organization_count
import org.openforis.collectone.v2.web.resources.web_sign_in
import org.openforis.collectone.v2.web.resources.web_survey_count
import org.openforis.collectone.v2.web.resources.web_surveys
import org.openforis.collectone.v2.web.resources.web_surveys_header_summary
import org.openforis.collectone.v2.web.resources.web_terms_of_service_title
import org.openforis.collectone.v2.web.resources.wizard_impact_back_to_surveys
import org.openforis.collectone.v2.web.resources.wizard_impact_choose_organizations
import org.openforis.collectone.v2.web.resources.wizard_impact_page_title
import org.openforis.collectone.v2.web.resources.wizard_impact_published_by_followed
import org.openforis.collectone.v2.web.ui.WebAppState
import org.openforis.collectone.v2.web.ui.common.PlatformBeforeUnloadEffect
import org.openforis.collectone.v2.web.ui.common.WebHeaderButton
import org.openforis.collectone.v2.web.ui.common.WebHeaderContext
import org.openforis.collectone.v2.web.ui.common.WebHeaderSupportingText
import org.openforis.collectone.v2.web.ui.dashboard.DataCollectionExitGuard
import org.openforis.collectone.v2.web.ui.dashboard.DiscardDataCollectionFormDialog
import org.openforis.collectone.v2.web.ui.dashboard.GuardedDataCollectionActions
import org.openforis.collectone.v2.web.ui.dashboard.GuardedSearchableListActions
import org.openforis.collectone.v2.web.ui.dashboard.GuardedSurveyMapActions
import org.openforis.collectone.v2.web.ui.dashboard.GuardedWebPageNavigation
import org.openforis.collectone.v2.web.ui.dashboard.ImpactMessageSnackbar
import org.openforis.collectone.v2.web.ui.dashboard.WebDashboardActions
import org.openforis.collectone.v2.web.ui.dashboard.WebDashboardPage
import org.openforis.collectone.v2.web.ui.dashboard.WebDashboardUiState
import org.openforis.collectone.v2.web.ui.dashboard.isActivelyFillingForm
import org.openforis.collectone.v2.web.ui.datacollection.WebEntityDetailsCard
import org.openforis.collectone.v2.web.ui.datacollection.WebSubmissionDetailsCard
import org.openforis.collectone.v2.web.ui.header.WebAppHeader
import org.openforis.collectone.v2.web.ui.header.WebAppHeaderActions
import org.openforis.collectone.v2.web.ui.header.WebAppHeaderUiState
import org.openforis.collectone.v2.web.ui.header.WebSurveyToolbarUiState
import org.openforis.collectone.v2.web.ui.header.WebTopToolbar
import org.openforis.collectone.v2.web.ui.header.headerSaveStatus
import org.openforis.collectone.v2.web.ui.impact.ImpactDashboardFocus
import org.openforis.collectone.v2.web.ui.impact.ImpactDashboardPage
import org.openforis.collectone.v2.web.ui.impact.ImpactViewModel
import org.openforis.collectone.v2.web.ui.onboarding.WebSignInPage
import org.openforis.collectone.v2.web.ui.onboarding.WebTermsOfServicePage
import org.openforis.collectone.v2.web.ui.organization.OrganizationHeaderContext
import org.openforis.collectone.v2.web.ui.organization.OrganizationImageryViewModel
import org.openforis.collectone.v2.web.ui.organization.OrganizationLibraryViewModel
import org.openforis.collectone.v2.web.ui.organization.OrganizationMembersViewModel
import org.openforis.collectone.v2.web.ui.organization.OrganizationPage
import org.openforis.collectone.v2.web.ui.organization.OrganizationTab
import org.openforis.collectone.v2.web.ui.organization.OrganizationUiState
import org.openforis.collectone.v2.web.ui.organization.OrganizationViewModel
import org.openforis.collectone.v2.web.ui.organization.OrganizationsPage
import org.openforis.collectone.v2.web.ui.sessionCreateSurveyWizardViewModel
import org.openforis.collectone.v2.web.ui.sessionTimeSeriesViewModel
import org.openforis.collectone.v2.web.ui.sessionViewModel
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyDatasetsViewModel
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyDetailsViewModel
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyEditorPage
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyEditorViewModel
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyEditorViewModels
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyFormsViewModel
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveySharingViewModel
import org.openforis.collectone.v2.web.ui.surveys.SurveyOutcomePromptViewModel
import org.openforis.collectone.v2.web.ui.surveys.WebSurveysPage
import org.openforis.collectone.v2.web.ui.timeseries.TimeSeriesActions
import org.openforis.collectone.v2.web.ui.wizard.CreateSurveyWizardPage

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
        isSavingLocally = surveyEditorUiState.isSaving || isSavingOrganizations(),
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
    }
  }
}

/**
 * The [WebAppHeader] of a console page, with its state and intents read from [web] and
 * [navigation]; the other parameters are the page's own parts of the header.
 */
@Composable
private fun WebConsoleHeader(
  web: WebAppState,
  navigation: WebPageNavigation,
  onSignOut: (() -> Unit)?,
  onLogoClick: (() -> Unit)? = { navigation.returnTo(SurveysRoute) },
  showLanguageSelector: Boolean = true,
  showSaveStatus: Boolean = true,
  navigationIcon: (@Composable () -> Unit)? = null,
  context: @Composable () -> Unit = {},
  actions: (@Composable RowScope.() -> Unit)? = null,
) {
  WebAppHeader(
    uiState = rememberWebAppHeaderUiState(web),
    headerActions = rememberWebAppHeaderActions(web, navigation),
    onSignOut = onSignOut,
    onLogoClick = onLogoClick,
    showLanguageSelector = showLanguageSelector,
    showSaveStatus = showSaveStatus,
    navigationIcon = navigationIcon,
    context = context,
    actions = actions,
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

/** Destination of the [WebSurveysPage]: reads its state from [web] and sends its intents back. */
@Composable
internal fun WebSurveysDestination(
  web: WebAppState,
  navigation: WebPageNavigation,
  onSignOut: () -> Unit,
) {
  // Only this page shows the outcome prompt, so it lives in the page's back-stack entry.
  val outcomePromptViewModel = koinViewModel<SurveyOutcomePromptViewModel>()
  val uiState by web.viewModels.dashboardSurveys.uiState.collectAsState()
  val outcomePrompt by outcomePromptViewModel.uiState.collectAsState()
  val hasCompletedInitialSync by web.dataHolder.hasCompletedInitialSync.collectAsState()
  WebSurveysPage(
    uiState = uiState,
    onOpenSurvey = { surveyId -> navigation.open(SurveyDashboardRoute(surveyId)) },
    onCreateSurvey = { request -> navigation.open(SurveyEditorRoute(web.createSurvey(request))) },
    onOpenCreateSurveyWizard = { navigation.open(CreateSurveyRoute()) },
    outcomePrompt = outcomePrompt,
    outcomeActions = outcomePromptViewModel,
    isLoading = !hasCompletedInitialSync && uiState.surveys.isEmpty(),
    header = { onCreateSurveyClick ->
      WebConsoleHeader(
        web = web,
        navigation = navigation,
        onSignOut = onSignOut,
        showSaveStatus = false,
        context = {
          WebHeaderContext(title = stringResource(Res.string.web_surveys)) {
            val surveyCount = uiState.surveys.size
            val organizationCount = uiState.signedInUserOrganizations.size
            WebHeaderSupportingText(
              stringResource(
                Res.string.web_surveys_header_summary,
                pluralStringResource(Res.plurals.web_survey_count, surveyCount, surveyCount),
                pluralStringResource(
                  Res.plurals.web_organization_count,
                  organizationCount,
                  organizationCount,
                ),
              )
            )
          }
        },
        actions = {
          WebHeaderButton(
            text = stringResource(Res.string.web_impact),
            icon = Icons.Outlined.Insights,
            onClick = { navigation.open(ImpactRoute()) },
          )
          WebHeaderButton(
            text = stringResource(Res.string.web_create_survey),
            icon = Icons.Outlined.Add,
            onClick = onCreateSurveyClick,
            tonal = true,
          )
        },
      )
    },
  )
}

/**
 * Destination of the [ImpactDashboardPage]: reads its state from [web] and sends its intents back.
 * The organization it focuses on is part of its URL.
 */
@Composable
internal fun ImpactDashboardDestination(
  web: WebAppState,
  navigation: WebPageNavigation,
  onSignOut: () -> Unit,
) {
  val impact = sessionViewModel<ImpactViewModel>()
  val organization = sessionViewModel<OrganizationViewModel>()
  val uiState by impact.uiState.collectAsState()
  val dashboardState by web.viewModels.dashboard.uiState.collectAsState()
  Box(modifier = Modifier.fillMaxSize()) {
    ImpactDashboardPage(
      uiState = uiState,
      actions = impact,
      sidePanelWidthDp = dashboardState.layout.sidePanelWidthDp,
      onSidePanelWidthChange = web.viewModels.dashboard::updateSidePanelWidth,
      onFocus = { focus ->
        impact.focusDashboard(focus)
        navigation.update(
          ImpactRoute((focus as? ImpactDashboardFocus.OrganizationFocus)?.organizationId)
        )
      },
      onOpenOrganization = organization::openOrganization,
      header = { onChooseOrganizations ->
        WebConsoleHeader(
          web = web,
          navigation = navigation,
          onSignOut = onSignOut,
          showSaveStatus = false,
          navigationIcon = {
            IconButton(onClick = { navigation.returnTo(SurveysRoute) }) {
              Icon(
                Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(Res.string.wizard_impact_back_to_surveys),
              )
            }
          },
          context = {
            WebHeaderContext(title = stringResource(Res.string.wizard_impact_page_title)) {
              val followed = uiState.dashboard.selected.size
              WebHeaderSupportingText(
                pluralStringResource(
                  Res.plurals.wizard_impact_published_by_followed,
                  followed,
                  ImpactFormat.count(followed.toLong()),
                )
              )
            }
          },
          actions = {
            WebHeaderButton(
              text = stringResource(Res.string.wizard_impact_choose_organizations),
              icon = Icons.Outlined.Tune,
              onClick = onChooseOrganizations,
              tonal = true,
            )
          },
        )
      },
    )
    ImpactMessageSnackbar(
      message = uiState.message,
      onDismiss = impact::dismissMessage,
      modifier = Modifier.align(Alignment.BottomCenter),
    )
  }
}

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

/**
 * Destination of the [CreateSurveyWizardPage]: reads its state from [web] and sends its intents
 * back.
 */
@Composable
internal fun CreateSurveyWizardDestination(
  web: WebAppState,
  navigation: WebPageNavigation,
  onSignOut: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val wizard = sessionCreateSurveyWizardViewModel()
  val surveyEditorViewModels = sessionSurveyEditorViewModels()
  val surveyEditor = surveyEditorViewModels.editor
  val wizardState by wizard.uiState.collectAsState()
  val editorState by surveyEditor.uiState.collectAsState()
  val mapImagery by web.viewModels.surveyMapImagery.uiState.collectAsState()
  val settingsUiState by web.viewModels.settings.uiState.collectAsState()
  val hasCompletedInitialSync by web.dataHolder.hasCompletedInitialSync.collectAsState()

  CreateSurveyWizardPage(
    uiState = wizardState,
    isLibraryLoading = !hasCompletedInitialSync && wizardState.sortedPurposePacks.isEmpty(),
    actions = wizard,
    editorUiState = editorState,
    editorActions = surveyEditorViewModels,
    mapImagery = mapImagery,
    onToggleImagerySource = web.viewModels.surveyMapImagery::toggleImagerySource,
    isDarkTheme = settingsUiState.isDarkTheme,
    modifier = modifier,
    header = { navigationIcon, context ->
      WebConsoleHeader(
        web = web,
        navigation = navigation,
        onSignOut = onSignOut,
        navigationIcon = navigationIcon,
        context = context,
        actions = null,
      )
    },
  )
}

/** Destination of the [WebDashboardPage]: reads its state from [web] and sends its intents back. */
@Composable
internal fun WebDashboardDestination(
  web: WebAppState,
  navigation: WebPageNavigation,
  onSignOut: () -> Unit,
) {
  val viewModels = web.viewModels
  val timeSeries = sessionTimeSeriesViewModel(viewModels.surveyMapImagery)
  val impact = sessionViewModel<ImpactViewModel>()
  val records =
    collectSurveyRecordsUiStates(
      viewModels = viewModels,
      data = web.dataHolder.appData,
      notices = web.notices,
      isAlwaysOnline = true,
    )
  val timeSeriesUiState by timeSeries.uiState.collectAsState()
  val impactUiState by impact.uiState.collectAsState()
  val hasCompletedInitialSync by web.dataHolder.hasCompletedInitialSync.collectAsState()
  val guarded = rememberGuardedDashboardControllers(web, navigation, timeSeries, impact)
  PlatformBeforeUnloadEffect(enabled = records.dataCollection.isActivelyFillingForm)
  NavigationBackHandler(
    state = rememberNavigationEventState(NavigationEventInfo.None),
    isBackEnabled =
      !records.dataCollection.isActivelyFillingForm &&
        records.map.selection.selectedEntityId != null,
    onBackCompleted = { viewModels.surveyMap.selectEntity(null) },
  )
  val exportsUiState by viewModels.dashboardExports.uiState.collectAsState()
  val recordSharingUiState by viewModels.recordSharing.uiState.collectAsState()
  val hasGoogleEarthForms = exportsUiState.hasGoogleEarthForms
  WebDashboardPage(
    uiState =
      WebDashboardUiState(
        dashboard = records.dashboard,
        exports = exportsUiState,
        uploads = records.uploads,
        dataCollection = records.dataCollection,
        recordSharing = recordSharingUiState,
        map = records.map,
        mapImagery = viewModels.surveyMapImagery.uiState.collectAsState().value,
        timeSeries = timeSeriesUiState,
        impactMessage = impactUiState.message,
        hasCompletedInitialSync = hasCompletedInitialSync,
      ),
    actions = guarded.actions,
    onOpenInGoogleEarth =
      if (hasGoogleEarthForms) ({ openSurveyInGoogleEarth(viewModels.dashboardExports) }) else null,
    toolbar = {
      DashboardTopToolbar(
        web = web,
        navigation = guarded.navigation,
        dataCollection = records.dataCollection,
        dataCollectionActions = guarded.toolbarDataCollection,
        hasMapLayers = records.dashboard.survey.mapLayers.isNotEmpty(),
        onSignOut = { guarded.exitGuard.guardNavigation(onSignOut) },
      )
    },
    featureList = { modifier ->
      BottomSheetSearchableListContent(
        uiState = records.searchableListUiState(viewModels.surveyMapWayfinding),
        actions = guarded.searchableListActions,
        modifier = modifier,
        isSidePanel = true,
      )
    },
    entityDetailsCard = { entity, onCollapse, modifier ->
      DashboardEntityDetailsCard(web, records, entity, onCollapse, modifier)
    },
    submissionDetailsCard = { submission, onCollapse, modifier ->
      WebSubmissionDetailsCard(
        details = records.submissionDetailsUiState(submission, viewModels.surveyMapWayfinding),
        dataCollection = viewModels.dataCollection,
        recordSharing = viewModels.recordSharing,
        onCollapse = onCollapse,
        modifier = modifier,
      )
    },
  )
  DiscardDataCollectionFormDialog(guard = guarded.exitGuard)
}

/** The dashboard's details card of [entity], with its state from [records]. */
@Composable
private fun DashboardEntityDetailsCard(
  web: WebAppState,
  records: SurveyRecordsUiStates,
  entity: GeospatialEntityItem,
  onCollapse: () -> Unit,
  modifier: Modifier,
) {
  val viewModels = web.viewModels
  WebEntityDetailsCard(
    details = records.entityDetailsUiState(entity, onWeb = true, viewModels.surveyMapWayfinding),
    actions = web.entityDetailsActions,
    dashboard = viewModels.dashboard,
    exports = viewModels.dashboardExports,
    dataCollection = viewModels.dataCollection,
    recordSharing = viewModels.recordSharing,
    surveyId = records.dataCollection.survey.activeSurveyId,
    onCollapse = onCollapse,
    modifier = modifier,
  )
}

private class GuardedDashboardControllers(
  val exitGuard: DataCollectionExitGuard,
  val navigation: WebPageNavigation,
  val searchableListActions: GuardedSearchableListActions,
  val toolbarDataCollection: GuardedDataCollectionActions,
  val actions: WebDashboardActions,
)

@Composable
private fun rememberGuardedDashboardControllers(
  web: WebAppState,
  navigation: WebPageNavigation,
  timeSeries: TimeSeriesActions,
  impact: ImpactViewModel,
): GuardedDashboardControllers {
  val viewModels = web.viewModels
  val exitGuard =
    remember(viewModels) {
      DataCollectionExitGuard(
        currentState = { viewModels.dataCollection.uiState.value },
        closeForm = { viewModels.dataCollection.closeActiveFormRunner() },
      )
    }
  val guardedNavigation =
    remember(navigation, exitGuard) { GuardedWebPageNavigation(navigation, exitGuard) }
  val guardedSearchableListActions =
    remember(web.searchableListActions, exitGuard) {
      GuardedSearchableListActions(web.searchableListActions, exitGuard)
    }
  val guardedToolbarDataCollection =
    remember(viewModels.dataCollection, exitGuard) {
      GuardedDataCollectionActions(viewModels.dataCollection, exitGuard)
    }
  val actions =
    remember(web, timeSeries, impact, exitGuard) {
      WebDashboardActions(
        dashboard = viewModels.dashboard,
        exports = viewModels.dashboardExports,
        dataCollection = viewModels.dataCollection,
        recordSharing = viewModels.recordSharing,
        map = GuardedSurveyMapActions(viewModels.surveyMap, exitGuard),
        mapImagery = viewModels.surveyMapImagery,
        timeSeries = timeSeries,
        dismissImpactMessage = impact::dismissMessage,
        requestCloseForm = exitGuard::requestCloseForm,
      )
    }
  return remember(
    exitGuard,
    guardedNavigation,
    guardedSearchableListActions,
    guardedToolbarDataCollection,
    actions,
  ) {
    GuardedDashboardControllers(
      exitGuard = exitGuard,
      navigation = guardedNavigation,
      searchableListActions = guardedSearchableListActions,
      toolbarDataCollection = guardedToolbarDataCollection,
      actions = actions,
    )
  }
}

@Composable
private fun DashboardTopToolbar(
  web: WebAppState,
  navigation: WebPageNavigation,
  dataCollection: org.openforis.collectone.v2.app.ui.datacollection.DataCollectionUiState,
  dataCollectionActions: org.openforis.collectone.v2.app.ui.datacollection.DataCollectionActions =
    web.viewModels.dataCollection,
  hasMapLayers: Boolean,
  onSignOut: () -> Unit,
) {
  val viewModels = web.viewModels
  val surveyEditor = sessionViewModel<SurveyEditorViewModel>()
  val surveyToolbar = rememberWebSurveyToolbarUiState(web)
  WebTopToolbar(
    header = rememberWebAppHeaderUiState(web),
    headerActions = rememberWebAppHeaderActions(web, navigation),
    survey = surveyToolbar,
    dataCollection = dataCollection,
    dataCollectionActions = dataCollectionActions,
    onOpenSurvey = { surveyId -> navigation.open(SurveyDashboardRoute(surveyId)) },
    onOpenSurveyEditor = {
      navigation.open(SurveyEditorRoute(web.dataHolder.appData.value.activeSurveyId))
    },
    onSignOut = onSignOut,
    onOpenFormsInSurveyEditor = {
      val surveyId = web.dataHolder.appData.value.activeSurveyId
      val firstFormKey = surveyEditor.uiState.value.forms.firstOrNull()?.key
      if (firstFormKey != null) {
        surveyEditor.formEditor(firstFormKey).editor.selectPreviewTarget(FormPreviewTarget.WEB)
      }
      navigation.open(
        SurveyEditorRoute(
          surveyId = surveyId,
          section = firstFormKey?.let { RouteSegments.of(SurveyEditorSection.Form(it)) },
        )
      )
    },
    onDownloadSurveyKml =
      if (hasMapLayers) ({ downloadAllLayersKml(viewModels.dashboardExports) }) else null,
  )
}

private fun openSurveyInGoogleEarth(
  exports: org.openforis.collectone.v2.app.ui.dashboard.DashboardExportActions
) {
  exports
    .googleEarthOpenUrl(
      balloonAppUrl = org.openforis.collectone.v2.web.ui.common.platformBalloonAppUrl(),
      serviceUrl = org.openforis.collectone.v2.web.ui.common.platformServiceUrl(),
    )
    ?.let { url ->
      org.openforis.collectone.v2.web.ui.common.openGoogleEarthDeepLink(earthUrl = url)
    }
}

private fun downloadAllLayersKml(
  exports: org.openforis.collectone.v2.app.ui.dashboard.DashboardExportActions
) {
  exports
    .exportSurveyKml(
      balloonAppUrl = org.openforis.collectone.v2.web.ui.common.platformBalloonAppUrl(),
      serviceUrl = org.openforis.collectone.v2.web.ui.common.platformServiceUrl(),
    )
    ?.let { file ->
      org.openforis.collectone.v2.web.ui.common.downloadTextFile(
        fileName = file.fileName,
        mimeType = file.mimeType,
        content = file.content,
      )
    }
}

@Composable
private fun sessionSurveyEditorViewModels(): SurveyEditorViewModels =
  SurveyEditorViewModels(
    editor = sessionViewModel<SurveyEditorViewModel>(),
    details = sessionViewModel<SurveyDetailsViewModel>(),
    sharing = sessionViewModel<SurveySharingViewModel>(),
    datasets = sessionViewModel<SurveyDatasetsViewModel>(),
    forms = sessionViewModel<SurveyFormsViewModel>(),
  )

/**
 * Destination of the [SurveyEditorPage] of the active survey: reads its state from the session's
 * split Survey editor ViewModels and renders the page with the shared [WebAppHeader].
 */
@Composable
internal fun SurveyEditorDestination(
  web: WebAppState,
  navigation: WebPageNavigation,
  onSignOut: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val surveyEditorViewModels = sessionSurveyEditorViewModels()
  val uiState by surveyEditorViewModels.editor.uiState.collectAsState()
  val settingsUiState by web.viewModels.settings.uiState.collectAsState()
  val hasCompletedInitialSync by web.dataHolder.hasCompletedInitialSync.collectAsState()
  LaunchedEffect(uiState.surveyId) {
    if (uiState.surveyId.isNotBlank()) {
      surveyEditorViewModels.editor.onEditorOpened()
    }
  }
  SurveyEditorPage(
    viewModels = surveyEditorViewModels,
    isDarkTheme = settingsUiState.isDarkTheme,
    isLoading = !hasCompletedInitialSync && uiState.forms.isEmpty(),
    modifier = modifier,
    header = { _, context, headerActions ->
      WebConsoleHeader(
        web = web,
        navigation = navigation,
        onSignOut = onSignOut,
        context = context,
        actions = { headerActions() },
      )
    },
  )
}
