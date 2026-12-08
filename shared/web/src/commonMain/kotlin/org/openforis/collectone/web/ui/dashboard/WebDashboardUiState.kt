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
package org.openforis.collectone.web.ui.dashboard

import org.openforis.collectone.app.ui.dashboard.DashboardActions
import org.openforis.collectone.app.ui.dashboard.DashboardExportActions
import org.openforis.collectone.app.ui.dashboard.DashboardExportsUiState
import org.openforis.collectone.app.ui.dashboard.DashboardUiState
import org.openforis.collectone.app.ui.dashboard.UploadsUiState
import org.openforis.collectone.app.ui.datacollection.DataCollectionActions
import org.openforis.collectone.app.ui.datacollection.DataCollectionUiState
import org.openforis.collectone.app.ui.datacollection.RecordShareActions
import org.openforis.collectone.app.ui.datacollection.RecordSharingUiState
import org.openforis.collectone.app.ui.map.SurveyMapActions
import org.openforis.collectone.app.ui.map.SurveyMapImageryActions
import org.openforis.collectone.app.ui.map.SurveyMapImageryUiState
import org.openforis.collectone.app.ui.map.SurveyMapUiState
import org.openforis.collectone.web.ui.datacollection.WebFormMapActions
import org.openforis.collectone.web.ui.datacollection.WebFormMapUiState
import org.openforis.collectone.web.ui.timeseries.TimeSeriesActions
import org.openforis.collectone.web.ui.timeseries.TimeSeriesUiState

/**
 * What the [WebDashboardPage] shows: its own layout ([dashboard]), how each dataset can be exported
 * ([exports]), the changes waiting to upload ([uploads]), the selected record and open form
 * ([dataCollection]), the record sharing dialogs ([recordSharing]), the survey map ([map]) and its
 * basemap and imagery ([mapImagery]), and the dedicated "Time series & imagery" bottom sheet
 * ([timeSeries]).
 */
internal data class WebDashboardUiState(
  val dashboard: DashboardUiState,
  val exports: DashboardExportsUiState,
  val uploads: UploadsUiState,
  val dataCollection: DataCollectionUiState,
  val recordSharing: RecordSharingUiState,
  val map: SurveyMapUiState,
  val mapImagery: SurveyMapImageryUiState,
  val timeSeries: TimeSeriesUiState,
  /** Framing and question-focus requests between the main map and the open web form panel. */
  val formMap: WebFormMapUiState = WebFormMapUiState(),
  /** Confirmation of an impact summary download, shown in a snackbar until dismissed. */
  val impactMessage: String? = null,
  val hasCompletedInitialSync: Boolean = true,
  /**
   * Whether the signed-in user can collect data on the active survey (controls the map `+` FAB).
   */
  val canCollectData: Boolean = false,
) {
  /** Whether the survey's map features are still loading, so tables show a spinner. */
  val isLoading: Boolean
    get() = !hasCompletedInitialSync && dashboard.survey.entities.isEmpty()
}

/**
 * The feature intents the [WebDashboardPage] sends, one interface per part of
 * [WebDashboardUiState].
 */
internal class WebDashboardActions(
  val dashboard: DashboardActions,
  val exports: DashboardExportActions,
  val dataCollection: DataCollectionActions,
  val recordSharing: RecordShareActions,
  val map: SurveyMapActions,
  val mapImagery: SurveyMapImageryActions,
  val timeSeries: TimeSeriesActions,
  val formMap: WebFormMapActions,
  val dismissImpactMessage: () -> Unit,
  val requestCloseForm: () -> Unit = { dataCollection.closeActiveFormRunner() },
  val onManageForms: (() -> Unit)? = null,
)
