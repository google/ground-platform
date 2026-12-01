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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.v2.app.ui.datacollection.searchablelist.BottomSheetSearchableListContent
import org.openforis.collectone.v2.app.ui.session.SurveyRecordsUiStates
import org.openforis.collectone.v2.app.ui.session.collectSurveyRecordsUiStates
import org.openforis.collectone.v2.app.ui.session.entityDetailsUiState
import org.openforis.collectone.v2.app.ui.session.searchableListUiState
import org.openforis.collectone.v2.app.ui.session.submissionDetailsUiState
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.v2.web.navigation.RouteSegments
import org.openforis.collectone.v2.web.navigation.SurveyDashboardRoute
import org.openforis.collectone.v2.web.navigation.SurveyEditorRoute
import org.openforis.collectone.v2.web.navigation.WebPageNavigation
import org.openforis.collectone.v2.web.ui.WebAppState
import org.openforis.collectone.v2.web.ui.common.PlatformBeforeUnloadEffect
import org.openforis.collectone.v2.web.ui.dashboard.DataCollectionExitGuard
import org.openforis.collectone.v2.web.ui.dashboard.DiscardDataCollectionFormDialog
import org.openforis.collectone.v2.web.ui.dashboard.GuardedDataCollectionActions
import org.openforis.collectone.v2.web.ui.dashboard.GuardedSearchableListActions
import org.openforis.collectone.v2.web.ui.dashboard.GuardedSurveyMapActions
import org.openforis.collectone.v2.web.ui.dashboard.GuardedWebPageNavigation
import org.openforis.collectone.v2.web.ui.dashboard.WebDashboardActions
import org.openforis.collectone.v2.web.ui.dashboard.WebDashboardPage
import org.openforis.collectone.v2.web.ui.dashboard.WebDashboardUiState
import org.openforis.collectone.v2.web.ui.dashboard.isActivelyFillingForm
import org.openforis.collectone.v2.web.ui.datacollection.WebEntityDetailsCard
import org.openforis.collectone.v2.web.ui.datacollection.WebSubmissionDetailsCard
import org.openforis.collectone.v2.web.ui.header.WebTopToolbar
import org.openforis.collectone.v2.web.ui.impact.ImpactViewModel
import org.openforis.collectone.v2.web.ui.sessionTimeSeriesViewModel
import org.openforis.collectone.v2.web.ui.sessionViewModel
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyEditorViewModel
import org.openforis.collectone.v2.web.ui.timeseries.TimeSeriesActions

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
