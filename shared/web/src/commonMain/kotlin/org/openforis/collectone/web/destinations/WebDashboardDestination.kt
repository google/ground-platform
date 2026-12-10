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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.app.ui.datacollection.searchablelist.BottomSheetSearchableListContent
import org.openforis.collectone.app.ui.session.SurveyRecordsUiStates
import org.openforis.collectone.app.ui.session.collectSurveyRecordsUiStates
import org.openforis.collectone.app.ui.session.entityDetailsUiState
import org.openforis.collectone.app.ui.session.searchableListUiState
import org.openforis.collectone.app.ui.session.submissionDetailsUiState
import org.openforis.collectone.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.web.navigation.RouteSegments
import org.openforis.collectone.web.navigation.SurveyDashboardRoute
import org.openforis.collectone.web.navigation.SurveyEditorRoute
import org.openforis.collectone.web.navigation.WebPageNavigation
import org.openforis.collectone.web.ui.WebAppState
import org.openforis.collectone.web.ui.common.PlatformBeforeUnloadEffect
import org.openforis.collectone.web.ui.dashboard.DataCollectionExitGuard
import org.openforis.collectone.web.ui.dashboard.DiscardDataCollectionFormDialog
import org.openforis.collectone.web.ui.dashboard.GuardedSearchableListActions
import org.openforis.collectone.web.ui.dashboard.GuardedSurveyMapActions
import org.openforis.collectone.web.ui.dashboard.GuardedWebPageNavigation
import org.openforis.collectone.web.ui.dashboard.WebDashboardActions
import org.openforis.collectone.web.ui.dashboard.WebDashboardPage
import org.openforis.collectone.web.ui.dashboard.WebDashboardUiState
import org.openforis.collectone.web.ui.dashboard.isActivelyFillingForm
import org.openforis.collectone.web.ui.datacollection.WebDataCollectionCard
import org.openforis.collectone.web.ui.datacollection.WebEntityDetailsCard
import org.openforis.collectone.web.ui.datacollection.WebSubmissionDetailsCard
import org.openforis.collectone.web.ui.header.WebSurveyToolbarUiState
import org.openforis.collectone.web.ui.header.WebTopToolbar
import org.openforis.collectone.web.ui.impact.ImpactViewModel
import org.openforis.collectone.web.ui.sessionTimeSeriesViewModel
import org.openforis.collectone.web.ui.sessionViewModel
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorViewModel
import org.openforis.collectone.web.ui.timeseries.TimeSeriesActions

// Destinations of the web console's NavHost (see WebConsoleNavHost.kt): each gets its page's
// ViewModels from Koin (the ones several pages share with [sessionViewModel]) and the session's
// state from [WebAppState], renders the stateless page, and asks [WebPageNavigation] for page
// changes, so the rest of the console never sees ViewModels, [WebAppState], or the navigation
// library.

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
  val surveyToolbar = rememberWebSurveyToolbarUiState(web)
  val uiState =
    collectWebDashboardUiState(
      web = web,
      records = records,
      timeSeries = timeSeries,
      impact = impact,
      canCollectData = surveyToolbar.canCollectData,
    )
  val guarded =
    rememberGuardedDashboardControllers(
      web = web,
      navigation = navigation,
      timeSeries = timeSeries,
      impact = impact,
      canManageSurvey = surveyToolbar.canManageSurvey,
      surveyEditor = sessionViewModel<SurveyEditorViewModel>(),
    )
  PlatformBeforeUnloadEffect(enabled = records.dataCollection.isActivelyFillingForm)
  NavigationBackHandler(
    state = rememberNavigationEventState(NavigationEventInfo.None),
    isBackEnabled =
      !records.dataCollection.isActivelyFillingForm &&
        records.map.selection.selectedEntityId != null,
    onBackCompleted = { viewModels.surveyMap.selectEntity(null) },
  )
  val canOpenInGoogleEarth = uiState.exports.canOpenInGoogleEarth
  WebDashboardPage(
    uiState = uiState,
    actions = guarded.actions,
    drawingHost = web.formMap.drawingHost,
    onOpenInGoogleEarth =
      if (canOpenInGoogleEarth) ({ openSurveyInGoogleEarth(viewModels.dashboardExports) })
      else null,
    toolbar = {
      DashboardTopToolbar(
        web = web,
        navigation = guarded.navigation,
        surveyToolbar = surveyToolbar,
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
    dataCollectionCard = { onCollapse, modifier ->
      DashboardDataCollectionCard(web, uiState, guarded.actions, onCollapse, modifier)
    },
  )
  DiscardDataCollectionFormDialog(guard = guarded.exitGuard)
}

@Composable
private fun collectWebDashboardUiState(
  web: WebAppState,
  records: SurveyRecordsUiStates,
  timeSeries: org.openforis.collectone.web.ui.timeseries.TimeSeriesViewModel,
  impact: ImpactViewModel,
  canCollectData: Boolean,
): WebDashboardUiState {
  val viewModels = web.viewModels
  val timeSeriesUiState by timeSeries.uiState.collectAsState()
  val impactUiState by impact.uiState.collectAsState()
  val hasCompletedInitialSync by web.dataHolder.hasCompletedInitialSync.collectAsState()
  val exportsUiState by viewModels.dashboardExports.uiState.collectAsState()
  val recordSharingUiState by viewModels.recordSharing.uiState.collectAsState()
  val formMapUiState by web.formMap.uiState.collectAsState()
  return WebDashboardUiState(
    dashboard = records.dashboard,
    exports = exportsUiState,
    uploads = records.uploads,
    dataCollection = records.dataCollection,
    recordSharing = recordSharingUiState,
    map = records.map,
    mapImagery = viewModels.surveyMapImagery.uiState.collectAsState().value,
    timeSeries = timeSeriesUiState,
    formMap = formMapUiState,
    impactMessage = impactUiState.message,
    hasCompletedInitialSync = hasCompletedInitialSync,
    canCollectData = canCollectData,
  )
}

/** The dashboard's open form card, wired to [web]'s active form runner. */
@Composable
private fun DashboardDataCollectionCard(
  web: WebAppState,
  uiState: WebDashboardUiState,
  actions: WebDashboardActions,
  onCollapse: () -> Unit,
  modifier: Modifier,
) {
  val runner by web.viewModels.dataCollection.activeFormRunner.collectAsState()
  val activeRunner = runner ?: return
  WebDataCollectionCard(
    uiState = uiState.dataCollection,
    formRunner = activeRunner,
    drawingHost = web.formMap.drawingHost,
    focusRequest = uiState.formMap.focusRequest,
    actions = actions.dataCollection,
    userGpsCoordinatesLabel = uiState.map.camera.userGpsCoordinatesLabel,
    onCollapse = onCollapse,
    onRequestClose = actions.requestCloseForm,
    modifier = modifier,
  )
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
  val actions: WebDashboardActions,
)

@Composable
private fun rememberGuardedDashboardControllers(
  web: WebAppState,
  navigation: WebPageNavigation,
  timeSeries: TimeSeriesActions,
  impact: ImpactViewModel,
  canManageSurvey: Boolean,
  surveyEditor: SurveyEditorViewModel,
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
  val onManageForms: (() -> Unit)? =
    if (canManageSurvey) {
      {
        val surveyId = web.dataHolder.appData.value.activeSurveyId
        val firstFormKey = surveyEditor.uiState.value.forms.firstOrNull()?.key
        if (firstFormKey != null) {
          surveyEditor.formEditor(firstFormKey).editor.selectPreviewTarget(FormPreviewTarget.WEB)
        }
        guardedNavigation.open(
          SurveyEditorRoute(
            surveyId = surveyId,
            section = firstFormKey?.let { RouteSegments.of(SurveyEditorSection.Form(it)) },
          )
        )
      }
    } else {
      null
    }
  val actions =
    remember(web, timeSeries, impact, exitGuard, canManageSurvey, surveyEditor) {
      WebDashboardActions(
        dashboard = viewModels.dashboard,
        exports = viewModels.dashboardExports,
        dataCollection = web.dataCollectionActions,
        recordSharing = viewModels.recordSharing,
        map = GuardedSurveyMapActions(viewModels.surveyMap, exitGuard),
        mapImagery = viewModels.surveyMapImagery,
        timeSeries = timeSeries,
        formMap = web.formMap,
        dismissImpactMessage = impact::dismissMessage,
        requestCloseForm = exitGuard::requestCloseForm,
        onManageForms = onManageForms,
      )
    }
  return remember(exitGuard, guardedNavigation, guardedSearchableListActions, actions) {
    GuardedDashboardControllers(
      exitGuard = exitGuard,
      navigation = guardedNavigation,
      searchableListActions = guardedSearchableListActions,
      actions = actions,
    )
  }
}

@Composable
private fun DashboardTopToolbar(
  web: WebAppState,
  navigation: WebPageNavigation,
  surveyToolbar: WebSurveyToolbarUiState,
  onSignOut: () -> Unit,
) {
  WebTopToolbar(
    header = rememberWebAppHeaderUiState(web),
    headerActions = rememberWebAppHeaderActions(web, navigation),
    survey = surveyToolbar,
    onOpenSurvey = { surveyId -> navigation.open(SurveyDashboardRoute(surveyId)) },
    onOpenSurveyEditor = {
      navigation.open(SurveyEditorRoute(web.dataHolder.appData.value.activeSurveyId))
    },
    onSignOut = onSignOut,
  )
}

private fun openSurveyInGoogleEarth(
  exports: org.openforis.collectone.app.ui.dashboard.DashboardExportActions
) {
  exports
    .googleEarthOpenUrl(
      balloonAppUrl = org.openforis.collectone.web.ui.common.platformBalloonAppUrl(),
      serviceUrl = org.openforis.collectone.web.ui.common.platformServiceUrl(),
    )
    ?.let { url ->
      org.openforis.collectone.web.ui.common.openGoogleEarthDeepLink(earthUrl = url)
    }
}
