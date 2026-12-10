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
package org.openforis.collectone.web

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.di.AppDataHolder
import org.openforis.collectone.app.di.requireUserDataServiceUrl
import org.openforis.collectone.app.ui.common.DevToolsFooterBar
import org.openforis.collectone.app.domain.repository.DeviceInfoProvider
import org.openforis.collectone.app.domain.repository.FeedbackRepository
import org.openforis.collectone.app.ui.common.ProvideAppLocale
import org.openforis.collectone.web.ui.common.LocalOpenWebFeedback
import org.openforis.collectone.web.ui.common.WebFeedbackDialog
import org.openforis.collectone.app.ui.common.currentAppEnvironment
import org.openforis.collectone.app.ui.session.BackendErrorBanner
import org.openforis.collectone.app.ui.session.UserDataSyncErrorBanner
import org.openforis.collectone.ui.AppTheme
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.clickable
import org.openforis.collectone.web.navigation.BrowserHistory
import org.openforis.collectone.web.navigation.BrowserHistoryBinding
import org.openforis.collectone.web.navigation.MemoryBrowserHistory
import org.openforis.collectone.web.navigation.NavigationNotice
import org.openforis.collectone.web.navigation.OrganizationRoute
import org.openforis.collectone.web.navigation.SurveyDashboardRoute
import org.openforis.collectone.web.navigation.SurveyEditorRoute
import org.openforis.collectone.web.navigation.SurveysRoute
import org.openforis.collectone.web.navigation.WebLink
import org.openforis.collectone.web.navigation.WebNavigator
import org.openforis.collectone.web.navigation.WebRoute
import org.openforis.collectone.web.navigation.WebUrls
import org.openforis.collectone.web.navigation.navigate
import org.openforis.collectone.web.navigation.toWebRoute
import org.openforis.collectone.web.navigation.webNavigationRequests
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.web_open_mobile_app
import org.openforis.collectone.web.ui.InviteDeepLink
import org.openforis.collectone.web.ui.ProvideWebSession
import org.openforis.collectone.web.ui.WebAppState
import org.openforis.collectone.web.ui.common.WebDevToolsDialog
import org.openforis.collectone.web.ui.common.openExternalUrl
import org.openforis.collectone.web.ui.common.platformBackendDebugUrl
import org.openforis.collectone.web.ui.common.platformMobileWebUrl
import org.openforis.collectone.web.ui.dashboard.ImpactMessageSnackbar
import org.openforis.collectone.web.ui.organization.OrganizationEvent
import org.openforis.collectone.web.ui.organization.OrganizationImageryViewModel
import org.openforis.collectone.web.ui.organization.OrganizationLibraryViewModel
import org.openforis.collectone.web.ui.organization.OrganizationMembersViewModel
import org.openforis.collectone.web.ui.organization.OrganizationViewModel
import org.openforis.collectone.web.ui.sessionCreateSurveyWizardViewModel
import org.openforis.collectone.web.ui.sessionViewModel
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorViewModel

/**
 * Root of the Collect One web console: the pages of [WebConsoleNavHost] (the surveys list,
 * organizations, Impact, a survey's dashboard and Survey editor, and the survey creation wizard),
 * each at its own URL of [browserHistory] (see [WebUrls]).
 *
 * The first page is the one the URL names (or, after a reload, the back stack stored with the
 * history entry). A link to a page that doesn't exist opens the surveys list with a notice, and an
 * invitation link opens its survey or organization once the user signed in and accepted it.
 */
@Composable
fun WebConsoleApp(
  state: WebAppState = remember {
    WebAppState(dataHolder = AppDataHolder(userDataServiceUrl = requireUserDataServiceUrl()))
  },
  browserHistory: BrowserHistory = remember { MemoryBrowserHistory() },
) {
  ProvideWebSession(state) { WebConsoleContent(state, browserHistory) }
}

@Composable
private fun WebConsoleContent(state: WebAppState, browserHistory: BrowserHistory) {
  val organization = sessionViewModel<OrganizationViewModel>()
  val organizationMembers = sessionViewModel<OrganizationMembersViewModel>()
  // The organization pages' other ViewModels start with the session, as the pages' data does.
  val organizationImagery = sessionViewModel<OrganizationImageryViewModel>()
  sessionViewModel<OrganizationLibraryViewModel>()
  val surveyEditor = sessionViewModel<SurveyEditorViewModel>()
  val createSurveyWizard = sessionCreateSurveyWizardViewModel()
  val initialLink =
    remember(browserHistory) { WebUrls.parse(browserHistory.path, browserHistory.hash) }
  val initialBackStack =
    remember(browserHistory) { BrowserHistoryBinding.initialBackStack(browserHistory, initialLink) }
  val navController = rememberNavController()
  val navigator = remember(navController) { WebNavigator(navController) }
  val currentEntry by navController.currentBackStackEntryAsState()
  val routeUpdates by navigator.updatedRoutes.collectAsState()
  val currentRoute = currentEntry?.let { routeUpdates[it.id] ?: it.toWebRoute() }

  LaunchedEffect(navigator, browserHistory) {
    // Invitations are redeemed in the background; their pages open here, on the main thread.
    val redeemedInvites = Channel<WebRoute>(Channel.UNLIMITED)
    fun openLink(link: WebLink) {
      when (link) {
        is WebLink.Page -> navigator.open(link.route)
        is WebLink.Invite ->
          state.redeemInviteDeepLink(link.invite, organization) {
            redeemedInvites.trySend(link.invite.route)
          }
        WebLink.Unknown -> navigator.redirect(SurveysRoute, NavigationNotice.LINK_UNAVAILABLE)
      }
    }
    // Navigating needs the graph the NavHost sets when it first composes. In the browser that
    // happens after this effect starts, and navigating before it fails.
    navController.currentBackStack.first { it.isNotEmpty() }
    navigator.restore(initialBackStack)
    if (initialLink !is WebLink.Page) openLink(initialLink)
    launch { for (route in redeemedInvites) navigator.open(route) }
    launch {
      webNavigationRequests(
          organizationEvents = merge(organization.events, organizationMembers.events),
          surveyEditorEvents = surveyEditor.events,
          createSurveyWizardEvents = createSurveyWizard.events,
          activeSurveyId = { state.dataHolder.appData.value.activeSurveyId },
          currentRoute = { navigator.currentRoute },
        )
        .collect(navigator::navigate)
    }
    BrowserHistoryBinding(browserHistory, navigator)
      .bind(keepInitialUrl = initialLink is WebLink.Invite, onLinkOpened = ::openLink)
  }
  SessionEffects(state, organizationImagery, surveyEditor, currentRoute)
  // The Mapbox basemap renders behind the Compose canvas, so the root surface must stay transparent
  // while the dashboard shows it.
  val onboardingUiState by state.viewModels.onboarding.uiState.collectAsState()
  val isMapShowing =
    currentRoute is SurveyDashboardRoute &&
      onboardingUiState.isSignedIn &&
      onboardingUiState.hasAcceptedTerms

  val settingsUiState by state.viewModels.settings.uiState.collectAsState()
  var isFeedbackOpen by remember { mutableStateOf(false) }

  ProvideAppLocale(settingsUiState.languageCode) {
    AppTheme(darkTheme = settingsUiState.isDarkTheme) {
      androidx.compose.runtime.CompositionLocalProvider(
        LocalOpenWebFeedback provides { isFeedbackOpen = true }
      ) {
        WebConsoleScaffold(
          state = state,
          navController = navController,
          navigator = navigator,
          startRoute = initialBackStack.first(),
          isMapShowing = isMapShowing,
          isDarkTheme = settingsUiState.isDarkTheme,
          isFeedbackOpen = isFeedbackOpen,
          onDismissFeedback = { isFeedbackOpen = false },
        )
      }
    }
  }
}

@Composable
private fun WebConsoleScaffold(
  state: WebAppState,
  navController: androidx.navigation.NavHostController,
  navigator: WebNavigator,
  startRoute: WebRoute,
  isMapShowing: Boolean,
  isDarkTheme: Boolean,
  isFeedbackOpen: Boolean,
  onDismissFeedback: () -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxSize(),
    color =
      if (isMapShowing) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLowest,
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      Column(modifier = Modifier.fillMaxSize()) {
        WebConsoleNavHost(
          web = state,
          navController = navController,
          navigator = navigator,
          startRoute = startRoute,
          onSignOut = {
            state.signOut()
            navigator.resetTo(SurveysRoute)
          },
          modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        WebFooterWithDevTools(state = state, isDarkTheme = isDarkTheme)
      }
      SyncErrorBanners(state.dataHolder, Modifier.align(Alignment.TopCenter))
      val notice by navigator.notice.collectAsState()
      ImpactMessageSnackbar(
        message = notice?.let { stringResource(it.message) },
        onDismiss = navigator::dismissNotice,
        modifier = Modifier.align(Alignment.BottomCenter),
      )
      if (isFeedbackOpen) {
        val onboardingUiState by state.viewModels.onboarding.uiState.collectAsState()
        WebFeedbackDialog(
          feedbackRepository = state.dataHolder.koin.get<FeedbackRepository>(),
          deviceInfoProvider = state.dataHolder.koin.get<DeviceInfoProvider>(),
          uiElementId = "web.header.overflow.feedback",
          reporterName = onboardingUiState.profile.displayName,
          reporterEmail = onboardingUiState.profile.email,
          onDismiss = onDismissFeedback,
          onSubmitted = onDismissFeedback,
        )
      }
    }
  }
}

/** Test tag on the non-production debug footer link that opens the mobile web app. */
internal const val WEB_FOOTER_MOBILE_LINK_TAG = "web_footer_mobile_link"

/**
 * Non-production footer bar with the Developer Tools trigger, optional mobile web link, and its
 * dialog, for the web console. Hidden in production builds ([AppEnvironment.PROD]).
 */
@Composable
private fun WebFooterWithDevTools(state: WebAppState, isDarkTheme: Boolean) {
  val environment = currentAppEnvironment()
  val mobileWebUrl = platformMobileWebUrl(environment)
  var isDevToolsOpen by remember { mutableStateOf(false) }
  DevToolsFooterBar(
    onOpenDevTools = { isDevToolsOpen = true },
    environment = environment,
    extraActions = {
      if (mobileWebUrl != null) {
        val tint = MaterialTheme.colorScheme.primary
        Row(
          modifier =
            Modifier.testTag(WEB_FOOTER_MOBILE_LINK_TAG)
              .clip(MaterialTheme.shapes.extraSmall)
              .clickable(role = Role.Button) { openExternalUrl(mobileWebUrl) },
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Outlined.Smartphone,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = stringResource(Res.string.web_open_mobile_app),
            style =
              MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                lineHeight = 12.sp,
              ),
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    },
  )
  if (isDevToolsOpen && environment.isNonProduction) {
    WebDevToolsDialog(
      environment = environment,
      isDarkTheme = isDarkTheme,
      backendBaseUrl = platformBackendDebugUrl(state.dataHolder.userDataServiceUrl),
      onToggleDarkTheme = state.viewModels.settings::toggleDarkTheme,
      onDismiss = { isDevToolsOpen = false },
    )
  }
}

/** The banners of [dataHolder]'s sync and backend errors, each with its retry. */
@Composable
private fun SyncErrorBanners(dataHolder: AppDataHolder, modifier: Modifier = Modifier) {
  val syncState by dataHolder.userDataSyncState.collectAsState()
  val backendError by dataHolder.backendError.collectAsState()
  Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    UserDataSyncErrorBanner(state = syncState, onRetry = dataHolder::retryUserDataSync)
    BackendErrorBanner(
      error = backendError,
      onRetry = dataHolder::retryBackendSync,
      onDismiss = dataHolder::dismissBackendError,
    )
  }
}

/**
 * What the session does as pages change and its ViewModels report outcomes, with [currentRoute] the
 * page that shows.
 */
@Composable
private fun SessionEffects(
  state: WebAppState,
  organizationImagery: OrganizationImageryViewModel,
  surveyEditor: SurveyEditorViewModel,
  currentRoute: WebRoute?,
) {
  // Turns off an imagery source on the survey map when its organization removes it.
  LaunchedEffect(organizationImagery) {
    organizationImagery.events.filterIsInstance<OrganizationEvent.ImagerySourceRemoved>().collect {
      state.onImagerySourceRemoved(it.sourceId)
    }
  }
  // Poll for collaborators' changes more often while a survey's dashboard or editor is open.
  val isCollaborativePage =
    currentRoute is SurveyDashboardRoute || currentRoute is SurveyEditorRoute
  LaunchedEffect(isCollaborativePage) {
    state.dataHolder.setCollaborativeView(isCollaborativePage)
  }
  val isSurveyEditorOpen = currentRoute is SurveyEditorRoute
  LaunchedEffect(isSurveyEditorOpen) {
    if (isSurveyEditorOpen) surveyEditor.onEditorOpened()
  }
}

/** The page an accepted invitation opens. */
private val InviteDeepLink.route: WebRoute
  get() =
    when (kind) {
      InviteDeepLink.Kind.SURVEY -> SurveyDashboardRoute(targetId)
      InviteDeepLink.Kind.ORGANIZATION -> OrganizationRoute(targetId)
    }
