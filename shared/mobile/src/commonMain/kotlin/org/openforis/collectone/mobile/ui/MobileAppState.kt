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
package org.openforis.collectone.mobile.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.openforis.collectone.app.di.AppDataHolder
import org.openforis.collectone.app.domain.repository.NoticeRepository
import org.openforis.collectone.app.ui.AppViewModels
import org.openforis.collectone.app.ui.datacollection.DataCollectionUiState
import org.openforis.collectone.app.ui.map.pluralText
import org.openforis.collectone.app.ui.navigation.AppScreen
import org.openforis.collectone.app.ui.navigation.DownloadSurveyEntryOrigin
import org.openforis.collectone.app.ui.navigation.MainSurveyViewMode
import org.openforis.collectone.app.ui.session.ActiveSurveyAccess
import org.openforis.collectone.app.ui.session.SessionCoordinator
import org.openforis.collectone.app.ui.session.SessionEntityDetailsActions
import org.openforis.collectone.app.ui.session.SessionSearchableListActions
import org.openforis.collectone.app.ui.session.SessionShell
import org.openforis.collectone.app.ui.text.toUiText
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.map.LngLatBounds
import org.openforis.collectone.mobile.resources.Res
import org.openforis.collectone.mobile.resources.mobile_notice_device_offline
import org.openforis.collectone.mobile.resources.mobile_notice_device_online
import org.openforis.collectone.mobile.ui.navigation.MainSurveyActions
import org.openforis.collectone.mobile.ui.navigation.MainSurveyPage
import org.openforis.collectone.mobile.ui.navigation.MainSurveyViewModel
import org.openforis.collectone.mobile.ui.navigation.MobileNavigator
import org.openforis.collectone.mobile.ui.navigation.MobileRoute
import org.openforis.collectone.mobile.ui.navigation.appScreen
import org.openforis.collectone.mobile.ui.navigation.toRoute
import org.openforis.collectone.mobile.ui.offlinemaps.OfflineAreaSelectionViewModel
import org.openforis.collectone.mobile.ui.state.MobileWorkbenchHooks

/**
 * Shell of the Collect One mobile app: where the user is (a back stack of [MobileRoute]s in
 * [navigator]), the Main Survey's map or list [mainViewMode], the navigation drawer and the user
 * profile panel, the session's notice, and reactions to device connectivity (reported by the host's
 * [org.openforis.collectone.mobile.services.ConnectivityMonitor], or mocked by the workbench's
 * airplane mode).
 *
 * The feature ViewModels ([viewModels]) own the app's state, and the screens read it from them; a
 * [SessionCoordinator] wires them together and tells this shell (a [SessionShell]) which screen to
 * show.
 */
class MobileAppState(
  initialRoute: MobileRoute = MobileRoute.SignIn,
  val dataHolder: AppDataHolder = AppDataHolder(),
  /**
   * The feature ViewModels of the session. Hosts pass the ones `koinAppViewModels()` returns, so
   * they outlive the session across configuration changes; by default the session gets its own.
   */
  val viewModels: AppViewModels = AppViewModels.create(dataHolder),
  /**
   * The Main Survey's map or list view, kept across Android process death. Hosts pass the one
   * `koinViewModel()` returns; by default the session gets its own.
   */
  private val mainSurvey: MainSurveyViewModel = MainSurveyViewModel(),
  /**
   * The area selection mode, where the user frames an area of the main map to save for offline use.
   * Hosts pass the one `koinViewModel()` returns; by default the session gets its own.
   */
  val offlineAreaSelection: OfflineAreaSelectionViewModel =
    OfflineAreaSelectionViewModel(
      offlineMapRepository = dataHolder.koin.get(),
      estimateOfflineArea = dataHolder.koin.get(),
      saveOfflineArea = dataHolder.koin.get(),
    ),
  /**
   * Whether a route shown before the launch (restored after Android process death, or named by the
   * browser history on a reload) may be shown again; see [MobileNavigator.mayRestore].
   */
  mayRestoreRoute: (MobileRoute) -> Boolean = { true },
) : MainSurveyActions, AutoCloseable {

  /**
   * Where the user is: the back stack of routes, starting at [initialRoute]. The app's `NavHost`
   * attaches to it, so the system Back gesture and the browser history move through it too.
   */
  val navigator =
    MobileNavigator(
      initialRoute,
      onRouteChanged = ::onRouteChanged,
      mayRestoreRoute = mayRestoreRoute,
    )

  /** The route on top of the back stack, whoever navigated there. */
  val currentRoute: MobileRoute
    get() = navigator.currentRoute

  private var previousRoute = initialRoute

  /** The drawer page the area selection mode was started from, to return to when it closes. */
  private var offlineAreaSelectionOrigin: MobileRoute? = null

  /** The session's notice, which the outcomes of every feature replace or clear. */
  val notices = dataHolder.koin.get<NoticeRepository>()

  /** Owns the mutually exclusive drawer and user profile overlay flags. */
  val shellViewModel: MobileShellViewModel = MobileShellViewModel()

  /** Whether the navigation drawer is open; never at the same time as the profile panel. */
  val isDrawerOpen: Boolean
    get() = shellViewModel.uiState.value.isDrawerOpen

  /** Whether the user profile panel is open; never at the same time as the drawer. */
  val isUserProfileOpen: Boolean
    get() = shellViewModel.uiState.value.isUserProfileOpen

  /**
   * The workbench's hooks (survey activation and mock uploads), or `null` when the app runs outside
   * the workbench: the sync status badges are then inert and Retry uploads for real. Set once by
   * `WorkbenchState` right after construction, before the app is composed.
   */
  var workbenchHooks: MobileWorkbenchHooks? = null

  /** Intents of the Main Survey's searchable list of map features and places. */
  val searchableListActions = SessionSearchableListActions(viewModels)

  /** Intents of the map feature details in the Main Survey's bottom sheet. */
  val entityDetailsActions =
    SessionEntityDetailsActions(
      viewModels,
      onCycleEntitySyncStatus = { workbenchHooks?.cycleEntitySyncStatus(it) },
      onCycleSubmissionSyncStatus = { workbenchHooks?.cycleSubmissionSyncStatus(it) },
    )

  /**
   * Scope of this shell's own reactions to the ViewModels. [close] cancels it. Uses
   * [ViewModelDispatcher] so navigation triggered by ViewModel state changes stays on the UI
   * thread.
   */
  private val scope = CoroutineScope(SupervisorJob() + ViewModelDispatcher)

  /** Reactions to cross-feature events from [SessionCoordinator]. */
  private val sessionShell =
    object : SessionShell {
      override fun onSurveyActivated(surveyId: String) {
        workbenchHooks?.onSurveyActivated(surveyId)
      }

      override fun onScreenRequested(screen: AppScreen) {
        if (screen == AppScreen.SIGN_IN) closeDrawerAndProfile()
        navigator.resetTo(screen.toRoute())
      }

      override fun onSurveyOpened() {
        closeDrawerAndProfile()
        showMainSurvey()
      }

      override fun onReturnToSurveyList() {
        closeDrawerAndProfile()
        showMainSurvey(MobileRoute.DownloadedSurveys)
      }

      override fun onSignedOut() {
        closeDrawerAndProfile()
      }

      override fun onSignedOutElsewhere() {
        if (currentRoute == MobileRoute.SignIn) return
        closeDrawerAndProfile()
        notices.clear()
        navigator.resetTo(MobileRoute.SignIn)
      }

      override fun onMapShown() {
        mainViewMode = MainSurveyViewMode.MAP
      }

      override fun onNavigationStarted() {
        closeDrawerAndProfile()
        mainViewMode = MainSurveyViewMode.MAP
        showMainSurvey()
      }

      override fun onUploadsOpened() {
        closeDrawerAndProfile()
        showMainSurvey(MobileRoute.Uploads)
      }

      override fun onFormsSheetOpened() {
        closeDrawerAndProfile()
      }

      override fun onListShown() {
        mainViewMode = MainSurveyViewMode.LIST
      }

      override fun onFormOpened() {
        closeDrawerAndProfile()
      }
    }

  /** Routes the ViewModels' cross-feature events, telling this shell what to show. */
  private val coordinator =
    SessionCoordinator(
      dataHolder,
      viewModels,
      notices,
      shell = sessionShell,
      dispatcher = ViewModelDispatcher,
    )

  init {
    dataHolder.setSurveyListOpen(initialRoute == MobileRoute.DownloadSurvey)
    scope.launch {
      viewModels.dataCollection.uiState
        .map { it.isDataCollectionFormOpen }
        .distinctUntilChanged()
        .collect(::onFormShownChanged)
    }
  }

  /** Stops following the ViewModels. Hosts call it when the session leaves composition. */
  override fun close() {
    scope.cancel()
    coordinator.close()
  }

  /** What the signed-in user may do in the active survey, from the latest data and sign-in. */
  val activeSurveyAccess: ActiveSurveyAccess
    get() = ActiveSurveyAccess.of(dataHolder.appData.value, viewModels.onboarding.uiState.value)

  /**
   * Follows the visible screen, whoever changed it: the list of surveys to download is kept current
   * only while it's shown, and leaving the form (for example with the browser's Back button) closes
   * it.
   */
  private fun onRouteChanged(route: MobileRoute) {
    dataHolder.setSurveyListOpen(route == MobileRoute.DownloadSurvey)
    val left = previousRoute
    previousRoute = route
    if (route != MobileRoute.MainSurvey && offlineAreaSelection.uiState.value.isActive) {
      // Left the map (e.g. with the browser's Back button) while framing an area.
      offlineAreaSelectionOrigin = null
      stopOfflineAreaSelection()
    }
    val dataCollection = viewModels.dataCollection
    if (
      left == MobileRoute.DataCollection &&
        route != MobileRoute.DataCollection &&
        dataCollection.uiState.value.isDataCollectionFormOpen
    ) {
      dataCollection.closeActiveFormRunner()
    }
  }

  /** Shows the data collection form over the Main Survey while it's open, and leaves it after. */
  private fun onFormShownChanged(isShown: Boolean) {
    if (isShown) {
      if (currentRoute != MobileRoute.DataCollection) {
        showMainSurvey()
        navigator.navigate(MobileRoute.DataCollection)
      }
    } else if (currentRoute == MobileRoute.DataCollection) {
      navigator.back()
    }
  }

  /**
   * Returns to the Main Survey, keeping its place on the back stack, and opens [page] over it (or
   * returns to [page] when it's already open).
   */
  private fun showMainSurvey(page: MainSurveyPage? = null) {
    if (page != null && navigator.popBackTo(page)) return
    if (!navigator.popBackTo(MobileRoute.MainSurvey)) navigator.resetTo(MobileRoute.MainSurvey)
    page?.let(navigator::navigate)
  }

  /**
   * Whether the Main Survey shows the map or the list. Kept by [MainSurveyViewModel] so it survives
   * process death; only this shell changes it, in reaction to navigation and cross-feature events.
   */
  var mainViewMode: MainSurveyViewMode
    get() = mainSurvey.viewMode.value
    private set(value) {
      mainSurvey.setViewMode(value)
    }

  // --- Uploads ---

  /**
   * Retries every failed upload of the active survey: changes the server rejected go back into the
   * upload queue and sync now. In the workbench, its [workbenchHooks] simulate the retry instead.
   */
  override fun retryFailedUploads() {
    workbenchHooks?.retryFailedUploads() ?: viewModels.uploads.syncAllOutboxMutations()
  }

  private fun closeDrawerAndProfile() {
    shellViewModel.closeOverlays()
  }

  // --- Device connectivity and workbench tools ---

  /**
   * Applies a report from the host's
   * [org.openforis.collectone.mobile.services.ConnectivityMonitor]: when the device's connectivity
   * changed, updates the app's connectivity and reacts as [onConnectivityChanged].
   */
  fun updateDeviceConnectivity(isOnline: Boolean) {
    val connectivity = dataHolder.connectivityRepository
    if (connectivity.isOnline() == isOnline) return
    connectivity.setOnline(isOnline)
    onConnectivityChanged(isOnline)
  }

  /**
   * Notices a change of the device connectivity (already applied to the app's connectivity, which
   * the list search follows on its own). Download survey and Sign in show their own offline
   * messages, so the Places API offline and back-online notices are skipped there; returning online
   * on Sign in clears any prior sign-in notice cleanly.
   */
  fun onConnectivityChanged(isOnline: Boolean) {
    when (currentRoute) {
      MobileRoute.DownloadSurvey -> return
      MobileRoute.SignIn -> {
        if (isOnline) notices.clear()
        return
      }
      else -> Unit
    }
    if (!isOnline) {
      val countNoun = viewModels.surveyMap.uiState.value.survey.activeEntitiesCountNoun
      showLocalizedNotice(Res.string.mobile_notice_device_offline, countNoun.pluralText)
    } else {
      showLocalizedNotice(Res.string.mobile_notice_device_online)
    }
  }

  /**
   * Shows the notice [resource], formatted with [args] (a [UiText] argument is localized too), once
   * its text is loaded.
   */
  private fun showLocalizedNotice(resource: StringResource, vararg args: Any) {
    dataHolder.launch { notices.show(resource.toUiText(*args).resolveString()) }
  }

  /**
   * Resets the app to Sign in with every ViewModel and the shell at their defaults, as when the
   * workbench resets the store to its sample data.
   */
  fun reset() {
    navigator.resetTo(MobileRoute.SignIn)
    coordinator.reset()
    mainViewMode = MainSurveyViewMode.MAP
    shellViewModel.closeOverlays()
    offlineAreaSelectionOrigin = null
    stopOfflineAreaSelection()
  }

  // --- Navigation ---

  /**
   * Switches between the collapsed Map peek state (`MAP`) and the expanded Searchable List state
   * (`LIST`) inside the unified persistent bottom sheet on the Main Survey screen. The list shows
   * expanded with nothing selected; the map collapses the sheet.
   */
  fun setMainSurveyViewMode(mode: MainSurveyViewMode) {
    mainViewMode = mode
    if (currentRoute is MainSurveyPage) navigator.popBackTo(MobileRoute.MainSurvey)
    val surveyMap = viewModels.surveyMap
    if (mode == MainSurveyViewMode.LIST) {
      viewModels.dataCollection.clearSelection()
      surveyMap.updateEntityBottomSheetExpanded(true)
      surveyMap.updateLayersSheetOpen(false)
    } else {
      surveyMap.updateEntityBottomSheetExpanded(false)
    }
  }

  /** Opening the drawer closes the profile panel: the two slide in over each other. */
  override fun updateDrawerOpen(open: Boolean) {
    shellViewModel.updateDrawerOpen(open)
  }

  /** Opening the profile panel closes the drawer: the two slide in over each other. */
  override fun updateUserProfileOpen(open: Boolean) {
    shellViewModel.updateUserProfileOpen(open)
  }

  // --- Hamburger Navigation Drawer Actions ---

  /** Drawer option Surveys: the surveys on the device, opened over the Main Survey. */
  override fun drawerSwitchSurveys() {
    shellViewModel.updateDrawerOpen(false)
    showMainSurvey(MobileRoute.DownloadedSurveys)
  }

  /**
   * Opens Download survey from the Surveys page. Records that it was opened from there, so Back
   * returns to the survey list instead of asking to sign out, as it does during the first run.
   */
  fun openDownloadMoreSurveysScreen() {
    shellViewModel.updateDrawerOpen(false)
    viewModels.onboarding.setEntryOrigin(DownloadSurveyEntryOrigin.SURVEY_LIST)
    navigator.navigate(MobileRoute.DownloadSurvey)
  }

  // --- Surveys opened from a share link or QR code ---

  /**
   * Whether a survey named by a share link can open now ([openSharedSurvey]): once the user is
   * signed in and has accepted the Terms of Service, and not while they are filling in a form,
   * which opening another survey would take them out of.
   */
  fun canOpenSharedSurvey(): Boolean {
    val onboarding = viewModels.onboarding.uiState.value
    return onboarding.isSignedIn &&
      onboarding.hasAcceptedTerms &&
      currentRoute !in ROUTES_THAT_DEFER_SHARED_SURVEYS &&
      !viewModels.dataCollection.uiState.value.isDataCollectionFormOpen
  }

  /**
   * Opens the survey a share link or QR code names. A survey the user already has (on the device or
   * in their list) opens in the Main Survey, downloading first if needed. Any other survey is
   * looked up on Download survey, where the user downloads it; the lookup finds it only if its
   * sharing settings let them in.
   */
  fun openSharedSurvey(surveyId: String) {
    val onboarding = viewModels.onboarding
    if (onboarding.uiState.value.surveys.any { it.id == surveyId }) {
      onboarding.openSurvey(surveyId)
      return
    }
    if (currentRoute != MobileRoute.DownloadSurvey) openDownloadMoreSurveysScreen()
    onboarding.updateSearchQuery(surveyId)
  }

  override fun drawerManageOfflineMaps() {
    shellViewModel.updateDrawerOpen(false)
    showMainSurvey(MobileRoute.OfflineMaps)
  }

  // --- Map areas saved for offline use ---

  /**
   * Starts the area selection mode on the main map, from the layers sheet or Offline maps: closes
   * the drawer, the profile panel, and any drawer page first, so the map shows (and stays mounted).
   * Does nothing on devices that can't save map areas.
   */
  override fun startOfflineAreaSelection() {
    if (!offlineAreaSelection.canSaveAreas) return
    offlineAreaSelectionOrigin = currentRoute.takeIf { it == MobileRoute.OfflineMaps }
    closeDrawerAndProfile()
    mainViewMode = MainSurveyViewMode.MAP
    showMainSurvey()
    val surveyMap = viewModels.surveyMap
    surveyMap.updateLayersSheetOpen(false)
    surveyMap.updateEntityBottomSheetExpanded(false)
    surveyMap.setOfflineAreaSelectionActive(true)
    offlineAreaSelection.start()
  }

  /**
   * Leaves the area selection mode (Close, Back, Cancel, Hide, or Done) and returns to where it was
   * started; a save in progress continues.
   */
  override fun closeOfflineAreaSelection() {
    val origin = offlineAreaSelectionOrigin
    offlineAreaSelectionOrigin = null
    stopOfflineAreaSelection()
    if (origin == MobileRoute.OfflineMaps) showMainSurvey(MobileRoute.OfflineMaps)
  }

  private fun stopOfflineAreaSelection() {
    offlineAreaSelection.stop()
    viewModels.surveyMap.setOfflineAreaSelectionActive(false)
  }

  /** Shows the saved area [bounds] on the main map, from Offline maps. */
  fun showOfflineAreaOnMap(bounds: LngLatBounds) {
    closeDrawerSubView()
    mainViewMode = MainSurveyViewMode.MAP
    viewModels.surveyMap.updateEntityBottomSheetExpanded(false)
    viewModels.surveyMap.frameBounds(bounds)
  }

  override fun drawerOpenSettings() {
    shellViewModel.updateDrawerOpen(false)
    showMainSurvey(MobileRoute.Settings)
  }

  /**
   * Drawer option Uploads, with no map feature filter. Its ViewModel reports it and the coordinator
   * calls [onUploadsOpened], which navigates, so Uploads opened from a feature's details goes
   * through the same path.
   */
  override fun drawerOpenUploads() = viewModels.uploads.showUploads(null)

  /** Drawer option About: what the app is for, its version, and its contributors. */
  override fun drawerOpenAbout() {
    shellViewModel.updateDrawerOpen(false)
    showMainSurvey(MobileRoute.About)
  }

  /**
   * Closes the open drawer page (Surveys, Uploads, Offline maps, Settings, or About) and returns to
   * the survey. Also drops the map feature filter Uploads may have been opened with, so the
   * drawer's Uploads opens unfiltered next time.
   */
  fun closeDrawerSubView() {
    navigator.popBackTo(MobileRoute.MainSurvey)
    viewModels.uploads.clearUploadsEntityFilter()
  }

  /**
   * Drawer option Terms of Service. Pushed over the current route rather than opened as a drawer
   * page, so Back returns to where the user was.
   */
  override fun drawerViewTermsOfService() {
    shellViewModel.updateDrawerOpen(false)
    navigator.navigate(MobileRoute.TermsOfService)
  }

  /**
   * Returns to Sign in when a signed-out user is on a survey screen, as the browser's Back and
   * Forward buttons can restore after signing out.
   */
  fun returnToSignInIfSignedOut() {
    val isSignedIn = viewModels.onboarding.uiState.value.isSignedIn
    if (!isSignedIn && currentRoute.appScreen == AppScreen.MAIN_SURVEY) {
      navigator.resetTo(MobileRoute.SignIn)
    }
  }

  /** Signs out from the account menu: closes the drawer and any page, then shows Sign in. */
  override fun signOut() {
    shellViewModel.updateDrawerOpen(false)
    viewModels.onboarding.signOut()
    notices.clear()
    navigator.resetTo(MobileRoute.SignIn)
  }

  // --- Basemap visibility ---

  /**
   * Whether the current screen is the main survey map screen (with no drawer page or data
   * collection form open) given [dataCollection]. When true, the top status bar / top inset is
   * rendered transparent over the map and the map extends behind the top inset.
   */
  fun isMainMapScreenShowing(
    dataCollection: DataCollectionUiState = viewModels.dataCollection.uiState.value
  ): Boolean = currentRoute == MobileRoute.MainSurvey && !dataCollection.isDataCollectionFormOpen

  /**
   * Whether the current screen shows the survey basemap given [dataCollection]. On web the Mapbox
   * basemap renders behind the Compose canvas, so hosts keep their root surface transparent while
   * this is true.
   */
  fun isMapShowing(
    dataCollection: DataCollectionUiState = viewModels.dataCollection.uiState.value
  ): Boolean {
    val isEntityRefMapShowing =
      dataCollection.isDataCollectionFormOpen &&
        dataCollection.isCurrentFormStepEntityRef &&
        dataCollection.openForm.entityRefSelectorViewMode == MainSurveyViewMode.MAP
    val isSurveyRoute =
      currentRoute == MobileRoute.MainSurvey || currentRoute == MobileRoute.DataCollection
    return isSurveyRoute &&
      (!dataCollection.isDataCollectionFormOpen ||
        dataCollection.isCurrentFormStepGeoPoint ||
        isEntityRefMapShowing)
  }
}

/**
 * The screens a survey named by a share link waits behind: sign-in and the Terms of Service, which
 * come first, and a form being filled in.
 */
private val ROUTES_THAT_DEFER_SHARED_SURVEYS =
  setOf(MobileRoute.SignIn, MobileRoute.TermsOfService, MobileRoute.DataCollection)
