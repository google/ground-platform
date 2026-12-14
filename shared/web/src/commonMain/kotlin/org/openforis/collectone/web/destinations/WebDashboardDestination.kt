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
import androidx.compose.ui.Modifier
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.ui.datacollection.searchablelist.BottomSheetSearchableListContent
import org.openforis.collectone.app.ui.session.SurveyRecordsUiStates
import org.openforis.collectone.app.ui.session.collectSurveyRecordsUiStates
import org.openforis.collectone.app.ui.session.entityDetailsUiState
import org.openforis.collectone.app.ui.session.searchableListUiState
import org.openforis.collectone.app.ui.session.submissionDetailsUiState
import org.openforis.collectone.web.navigation.SurveyDashboardRoute
import org.openforis.collectone.web.navigation.SurveyEditorRoute
import org.openforis.collectone.web.navigation.WebPageNavigation
import org.openforis.collectone.web.ui.WebAppState
import org.openforis.collectone.web.ui.dashboard.WebDashboardActions
import org.openforis.collectone.web.ui.dashboard.WebDashboardPage
import org.openforis.collectone.web.ui.dashboard.WebDashboardUiState
import org.openforis.collectone.web.ui.datacollection.WebEntityDetailsCard
import org.openforis.collectone.web.ui.datacollection.WebSubmissionDetailsCard
import org.openforis.collectone.web.ui.header.WebSurveyToolbarUiState
import org.openforis.collectone.web.ui.header.WebTopToolbar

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
  val records =
    collectSurveyRecordsUiStates(
      viewModels = viewModels,
      data = web.dataHolder.appData,
      notices = web.notices,
      isAlwaysOnline = true,
    )
  val surveyToolbar = rememberWebSurveyToolbarUiState(web)
  val uiState = collectWebDashboardUiState(web = web, records = records)
  val actions =
    remember(web) {
      WebDashboardActions(
        dashboard = viewModels.dashboard,
        exports = viewModels.dashboardExports,
        dataCollection = viewModels.dataCollection,
        recordSharing = viewModels.recordSharing,
        map = viewModels.surveyMap,
        mapImagery = viewModels.surveyMapImagery,
      )
    }
  NavigationBackHandler(
    state = rememberNavigationEventState(NavigationEventInfo.None),
    isBackEnabled = records.map.selection.selectedEntityId != null,
    onBackCompleted = { viewModels.surveyMap.selectEntity(null) },
  )
  WebDashboardPage(
    uiState = uiState,
    actions = actions,
    toolbar = {
      DashboardTopToolbar(
        web = web,
        navigation = navigation,
        surveyToolbar = surveyToolbar,
        onSignOut = onSignOut,
      )
    },
    featureList = { modifier ->
      BottomSheetSearchableListContent(
        uiState = records.searchableListUiState(viewModels.surveyMapWayfinding),
        actions = web.searchableListActions,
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
}

@Composable
private fun collectWebDashboardUiState(
  web: WebAppState,
  records: SurveyRecordsUiStates,
): WebDashboardUiState {
  val viewModels = web.viewModels
  val hasCompletedInitialSync by web.dataHolder.hasCompletedInitialSync.collectAsState()
  val exportsUiState by viewModels.dashboardExports.uiState.collectAsState()
  val recordSharingUiState by viewModels.recordSharing.uiState.collectAsState()
  return WebDashboardUiState(
    dashboard = records.dashboard,
    exports = exportsUiState,
    uploads = records.uploads,
    dataCollection = records.dataCollection,
    recordSharing = recordSharingUiState,
    map = records.map,
    mapImagery = viewModels.surveyMapImagery.uiState.collectAsState().value,
    hasCompletedInitialSync = hasCompletedInitialSync,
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
