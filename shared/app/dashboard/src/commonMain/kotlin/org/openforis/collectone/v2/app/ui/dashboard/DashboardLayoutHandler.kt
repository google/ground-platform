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

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.app.ui.navigation.EntityDetailsPane

/**
 * What the dashboard shows: its side and details panels, the bottom table and time series sheet,
 * and the selection.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DashboardLayoutHandler(private val core: DashboardState) :
  DashboardSidePanelActions,
  DashboardDetailsPanelActions,
  DashboardTableActions,
  DashboardSelectionActions,
  DashboardListActions {
  private val data
    get() = core.data

  private val session
    get() = core.session

  /**
   * Follows a map feature selection made on the map or in a list: clears the layer selection,
   * returns the details pane to the properties, switches the bottom table to the feature's dataset,
   * and shows the details panel.
   */
  fun onEntitySelected(entityId: String?) {
    val datasetId = entityId?.let { id ->
      data.value.content.entities.firstOrNull { it.id == id }?.datasetId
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

  // --- Left-hand side panel ---

  override fun toggleSidePanel() {
    session.update { it.withSidePanelExpanded(!it.isSidePanelExpanded) }
  }

  override fun expandSidePanel() = updateSidePanelExpanded(true)

  override fun collapseSidePanel() = updateSidePanelExpanded(false)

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

  override fun expandDetailsPanel() = updateDetailsPanelExpanded(true)

  override fun collapseDetailsPanel() = updateDetailsPanelExpanded(false)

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

  override fun showEntitySubmissions() = selectEntityDetailsTab(EntityDetailsPane.SUBMISSIONS)

  override fun showEntityProperties() = selectEntityDetailsTab(EntityDetailsPane.PROPERTIES)

  override fun selectEntityDetailsTab(pane: EntityDetailsPane) {
    session.update { it.copy(entityDetailsPane = pane) }
  }

  // --- Searchable list ---

  override fun toggleListDatasetCollapsed(datasetId: String) {
    session.update { it.withListDatasetCollapsedToggled(datasetId) }
  }
}
