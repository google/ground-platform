/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */
package org.openforis.collectone.v2.app.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.app.domain.repository.SurveyContent
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.ui.navigation.EntityDetailsPane
import org.openforis.collectone.v2.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.v2.app.ui.viewmodel.viewModelScopeOn

/** The left-hand side panel. */
interface DashboardSidePanelActions {
  fun toggleSidePanel()

  fun expandSidePanel() = updateSidePanelExpanded(true)

  fun collapseSidePanel() = updateSidePanelExpanded(false)

  fun updateSidePanelExpanded(expanded: Boolean)

  /**
   * Sets the left-hand panel width to [widthDp], clamped to
   * [DashboardUiState.MIN_SIDE_PANEL_WIDTH_DP]..[DashboardUiState.MAX_SIDE_PANEL_WIDTH_DP].
   * Non-finite values are ignored.
   */
  fun updateSidePanelWidth(widthDp: Float)
}

/** The right-hand details panel. */
interface DashboardDetailsPanelActions {
  fun toggleDetailsPanel()

  fun expandDetailsPanel() = updateDetailsPanelExpanded(true)

  fun collapseDetailsPanel() = updateDetailsPanelExpanded(false)

  fun updateDetailsPanelExpanded(expanded: Boolean)
}

/** The bottom data table and the time series sheet. */
interface DashboardTableActions {
  /**
   * Expands or collapses the bottom data table. Expanding docks the right-hand panel, closes the
   * dedicated time series sheet (if open), and collapses the left-hand side panel; collapsing
   * restores the left-hand side panel to its prior state.
   */
  fun updateDashboardTableExpanded(expanded: Boolean)

  fun toggleDashboardTableExpanded()

  /** Activates the bottom data table tab for the dataset with [datasetId]. */
  fun selectDashboardTable(datasetId: String)

  /**
   * Opens the dedicated "Time series & imagery" bottom sheet (from a map feature's details card).
   */
  fun showTimeSeries() {}

  /** Closes the dedicated "Time series & imagery" bottom sheet. */
  fun closeTimeSeries() {}

  /** Expands or collapses the "Time series & imagery" bottom sheet while it is open. */
  fun updateTimeSeriesExpanded(expanded: Boolean) {}

  /** Toggles whether the open "Time series & imagery" bottom sheet is expanded or collapsed. */
  fun toggleTimeSeriesExpanded() {}

  /** "Show in table": expands the bottom data table on the selected layer. */
  fun showSelectedLayerInTable()

  /** "Show in table": expands the bottom data table on [datasetId] (the selected entity's). */
  fun showDatasetInTable(datasetId: String)
}

/** The selected layer and the tabs of the entity details pane. */
interface DashboardSelectionActions {
  /**
   * Selects the map layer or data table of the entity dataset with [datasetId], opening its details
   * card; `null` clears the layer selection. The shell clears the selected map feature, submission,
   * and place alongside.
   */
  fun selectLayer(datasetId: String?)

  /** Shows the selected entity's `1:N` submissions in its details surface. */
  fun showEntitySubmissions() = selectEntityDetailsTab(EntityDetailsPane.SUBMISSIONS)

  /** Returns the selected entity's details surface to its properties. */
  fun showEntityProperties() = selectEntityDetailsTab(EntityDetailsPane.PROPERTIES)

  /** Selects a tab of the entity details card (`Data` or `History`) without other side effects. */
  fun selectEntityDetailsTab(pane: EntityDetailsPane)
}

/** The searchable list. */
interface DashboardListActions {
  /** Collapses or expands the map features of the entity dataset with [datasetId] in the list. */
  fun toggleListDatasetCollapsed(datasetId: String)
}

/**
 * User intents of the web dashboard's panels, tables and selection, and of the searchable list's
 * groups. Implemented by [DashboardViewModel].
 */
interface DashboardActions :
  DashboardSidePanelActions,
  DashboardDetailsPanelActions,
  DashboardTableActions,
  DashboardSelectionActions,
  DashboardListActions

/**
 * ViewModel of what the survey dashboard shows around the map: its side and details panels, the
 * bottom data table and time series sheet, the selected layer, and the collapsed groups of the
 * searchable list.
 *
 * It observes the active survey's content and keeps the layout and selection as a
 * [DashboardSession] that lasts as long as the ViewModel.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
  surveyRepository: SurveyRepository,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
) : ViewModel(viewModelScopeOn(dispatcher)), DashboardActions {
  private val content: StateFlow<SurveyContent> =
    surveyRepository
      .observeActiveSurveyId()
      .flatMapLatest { id -> surveyRepository.observeSurveyContent(id) }
      .stateIn(viewModelScope, SharingStarted.Eagerly, SurveyContent())

  private val session = MutableStateFlow(DashboardSession())

  val uiState: StateFlow<DashboardUiState> =
    combine(content, session, ::buildUiState)
      .stateIn(viewModelScope, SharingStarted.Eagerly, DashboardUiState())

  private fun buildUiState(content: SurveyContent, session: DashboardSession): DashboardUiState =
    DashboardUiState(
      survey =
        DashboardDataState(
          entities = content.entities,
          mapLayers = content.mapLayers,
        ),
      layout =
        DashboardLayoutState(
          isSidePanelExpanded = session.isSidePanelExpanded,
          sidePanelWidthDp = session.sidePanelWidthDp,
          isDetailsPanelExpanded = session.isDetailsPanelExpanded,
          isDashboardTableExpanded = session.isDashboardTableExpanded,
          dashboardTableDatasetId = session.dashboardTableDatasetId,
          isTimeSeriesOpen = session.isTimeSeriesOpen,
          isTimeSeriesExpanded = session.isTimeSeriesExpanded,
          selectedLayerDatasetId = session.selectedLayerDatasetId,
          entityDetailsPane = session.entityDetailsPane,
          collapsedListDatasetIds = session.collapsedListDatasetIds,
        ),
    )

  /** Returns the layout and selection to their defaults (used by the workbench's Reset). */
  fun reset() {
    session.value = DashboardSession()
  }

  /**
   * Follows a map feature selection made on the map or in a list: clears the layer selection,
   * returns the details pane to the properties, switches the bottom table to the feature's dataset,
   * and shows the details panel.
   */
  fun onEntitySelected(entityId: String?) {
    val datasetId = entityId?.let { id ->
      content.value.entities.firstOrNull { it.id == id }?.datasetId
    }
    session.update { it.withEntitySelected(entityId, datasetId) }
  }

  /**
   * Follows a submission being opened for inspection: clears the layer selection, shows the
   * submissions pane (closing the submission returns to the feature's submissions list), switches
   * the bottom table to [tableDatasetId] when given, expands the right-hand panel, and docks the
   * bottom data table.
   */
  fun onSubmissionOpened(tableDatasetId: String? = null) {
    session.update { it.withSubmissionOpened(tableDatasetId) }
  }

  /**
   * Follows a data collection form opening in the right-hand panel: expands it, auto-collapses the
   * left-hand panel, and replaces the bottom data table with a collapsed Analyze imagery sheet.
   */
  fun onFormOpened() {
    session.update { it.withFormOpened() }
  }

  /**
   * Follows the active data collection form closing or completing: restores the normal bottom data
   * table and restores the left-hand panel if it was open before starting data collection.
   */
  fun onFormClosed() {
    session.update { it.withFormClosed() }
  }

  /** Clears the layer selection when the active survey changes outside this slice. */
  fun clearLayerSelection() {
    session.update { it.withLayerSelected(null) }
  }

  /**
   * Resets the open-survey panels when a survey is opened or created from the Surveys directory.
   */
  fun onSurveyOpened() {
    session.update { it.withSurveyOpened() }
  }

  // --- Left-hand side panel ---

  override fun toggleSidePanel() {
    session.update { it.withSidePanelExpanded(!it.isSidePanelExpanded) }
  }

  override fun updateSidePanelExpanded(expanded: Boolean) {
    session.update { it.withSidePanelExpanded(expanded) }
  }

  override fun updateSidePanelWidth(widthDp: Float) {
    session.update { it.withSidePanelWidth(widthDp) }
  }

  // --- Right-hand details panel ---

  override fun toggleDetailsPanel() {
    session.update { it.withDetailsPanelExpanded(!it.isDetailsPanelExpanded) }
  }

  override fun updateDetailsPanelExpanded(expanded: Boolean) {
    session.update { it.withDetailsPanelExpanded(expanded) }
  }

  // --- Bottom data table & time series sheet ---

  override fun updateDashboardTableExpanded(expanded: Boolean) {
    session.update { it.withTableExpanded(expanded) }
  }

  override fun toggleDashboardTableExpanded() =
    updateDashboardTableExpanded(!session.value.isDashboardTableExpanded)

  override fun selectDashboardTable(datasetId: String) {
    session.update { it.copy(dashboardTableDatasetId = datasetId) }
  }

  override fun showTimeSeries() {
    session.update { it.withTimeSeriesOpen(true) }
  }

  override fun closeTimeSeries() {
    session.update { it.withTimeSeriesOpen(false) }
  }

  override fun updateTimeSeriesExpanded(expanded: Boolean) {
    session.update { it.withTimeSeriesExpanded(expanded) }
  }

  override fun toggleTimeSeriesExpanded() {
    session.update { it.withTimeSeriesExpanded(!it.isTimeSeriesExpanded) }
  }

  override fun showSelectedLayerInTable() {
    val datasetId = session.value.selectedLayerDatasetId ?: return
    showDatasetInTable(datasetId)
  }

  override fun showDatasetInTable(datasetId: String) {
    selectDashboardTable(datasetId)
    updateDashboardTableExpanded(expanded = true)
  }

  // --- Layer selection & entity details pane ---

  override fun selectLayer(datasetId: String?) {
    session.update { it.withLayerSelected(datasetId) }
  }

  override fun selectEntityDetailsTab(pane: EntityDetailsPane) {
    session.update { it.copy(entityDetailsPane = pane) }
  }

  // --- Searchable list ---

  override fun toggleListDatasetCollapsed(datasetId: String) {
    session.update { it.withListDatasetCollapsedToggled(datasetId) }
  }
}
