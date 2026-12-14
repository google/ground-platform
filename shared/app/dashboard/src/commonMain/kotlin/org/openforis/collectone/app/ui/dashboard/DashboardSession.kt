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
package org.openforis.collectone.app.ui.dashboard

import org.openforis.collectone.app.ui.navigation.EntityDetailsPane

/**
 * The dashboard's screen state that isn't stored anywhere: the web dashboard's panel layout and
 * selections, and the searchable list's collapsed datasets. It lasts as long as the
 * [DashboardViewModel] and is lost with it (the workbench's Reset returns it to these defaults).
 *
 * The transitions are pure so the rules that tie the panels together can be tested on their own:
 * - The bottom data table and the right-hand panel (details card or open form) are mutually
 *   exclusive: expanding the bottom data table docks the right-hand panel, and expanding the
 *   right-hand panel (or selecting a feature, layer, submission, or form) docks the bottom data
 *   table.
 * - Entering data collection mode auto-collapses the left-hand side panel (remembering its prior
 *   state in [wasSidePanelExpandedBeforeForm]) and docks the bottom data table. Completing or
 *   closing the form restores the left-hand side panel.
 * - Expanding the bottom data table collapses the left-hand side panel and remembers how it was
 *   ([wasSidePanelExpandedBeforeTable]), so closing it (or opening another survey) restores the
 *   side panel, while any explicit side panel change forgets the remembered state.
 */
internal data class DashboardSession(
  val isSidePanelExpanded: Boolean = true,
  /**
   * How the side panel was before the expanded bottom data table collapsed it, or `null` when the
   * table isn't holding it collapsed (it is closed, or the user changed the side panel since).
   */
  val wasSidePanelExpandedBeforeTable: Boolean? = null,
  /** Whether a data collection form is currently open in the right-hand panel. */
  val isFormOpen: Boolean = false,
  /**
   * How the side panel was before entering data collection mode collapsed it, or `null` when no
   * form is holding it collapsed (or the user changed the side panel since).
   */
  val wasSidePanelExpandedBeforeForm: Boolean? = null,
  val sidePanelWidthDp: Float = DashboardUiState.DEFAULT_SIDE_PANEL_WIDTH_DP,
  val isDetailsPanelExpanded: Boolean = true,
  val isDashboardTableExpanded: Boolean = false,
  val dashboardTableDatasetId: String? = null,
  val selectedLayerDatasetId: String? = null,
  val entityDetailsPane: EntityDetailsPane = EntityDetailsPane.PROPERTIES,
  val collapsedListDatasetIds: Set<String> = emptySet(),
) {
  /**
   * The user expanded or collapsed the side panel; the bottom data table and forms no longer decide
   * how it returns.
   */
  fun withSidePanelExpanded(expanded: Boolean) =
    copy(
      isSidePanelExpanded = expanded,
      wasSidePanelExpandedBeforeTable = null,
      wasSidePanelExpandedBeforeForm = null,
    )

  /** Non-finite widths (from a drag that produced no size) are ignored. */
  fun withSidePanelWidth(widthDp: Float): DashboardSession {
    if (!widthDp.isFinite()) return this
    return copy(
      sidePanelWidthDp =
        widthDp.coerceIn(
          DashboardUiState.MIN_SIDE_PANEL_WIDTH_DP,
          DashboardUiState.MAX_SIDE_PANEL_WIDTH_DP,
        )
    )
  }

  /**
   * Expands or docks the right-hand panel (details card or open form). Expanding docks the bottom
   * data table (and restores the side panel it collapsed), so only one of the two is visible at a
   * time.
   */
  fun withDetailsPanelExpanded(expanded: Boolean): DashboardSession =
    if (expanded) {
      withTableExpanded(false).copy(isDetailsPanelExpanded = true)
    } else {
      copy(isDetailsPanelExpanded = false)
    }

  /**
   * Expanding the table (from closed) docks the right-hand panel and collapses the side panel
   * (remembering its state); closing it restores the side panel. Setting the state the table is
   * already in changes nothing.
   */
  fun withTableExpanded(expanded: Boolean): DashboardSession {
    val wasExpanded = isDashboardTableExpanded
    return when {
      expanded && !wasExpanded ->
        copy(
          isSidePanelExpanded = false,
          wasSidePanelExpandedBeforeTable = isSidePanelExpanded,
          isDetailsPanelExpanded = false,
          isDashboardTableExpanded = true,
        )
      !expanded && wasExpanded ->
        copy(
          isSidePanelExpanded = wasSidePanelExpandedBeforeTable ?: isSidePanelExpanded,
          wasSidePanelExpandedBeforeTable = null,
          isDashboardTableExpanded = false,
        )
      else -> this
    }
  }

  /**
   * Another survey opened on the web: its tables and layers are different, so any open form or the
   * bottom data table closes (restoring the side panel it collapsed) and table and layer selections
   * are dropped.
   */
  fun withSurveyOpened() =
    withFormClosed()
      .withTableExpanded(false)
      .copy(
        selectedLayerDatasetId = null,
        dashboardTableDatasetId = null,
        isDetailsPanelExpanded = true,
      )

  /**
   * A layer selection (or `null` to clear it). Selecting a layer opens its details on the
   * properties pane, docks the bottom data table, and follows the layer in the bottom table;
   * clearing it leaves the table and panels as they are.
   */
  fun withLayerSelected(datasetId: String?) =
    if (datasetId == null) {
      copy(selectedLayerDatasetId = null)
    } else {
      withTableExpanded(false)
        .copy(
          selectedLayerDatasetId = datasetId,
          entityDetailsPane = EntityDetailsPane.PROPERTIES,
          dashboardTableDatasetId = datasetId,
          isDetailsPanelExpanded = true,
        )
    }

  /**
   * A map feature selected elsewhere (map, list, or table), in dataset [datasetId] when known. A
   * selection replaces the layer selection, expands the right-hand details panel, and docks the
   * bottom data table. Clearing it (`entityId == null`) leaves the table and details panel as they
   * were.
   */
  fun withEntitySelected(entityId: String?, datasetId: String?) =
    if (entityId != null) {
      withTableExpanded(false)
        .copy(
          selectedLayerDatasetId = null,
          entityDetailsPane = EntityDetailsPane.PROPERTIES,
          dashboardTableDatasetId = datasetId ?: dashboardTableDatasetId,
          isDetailsPanelExpanded = true,
        )
    } else {
      copy(
        selectedLayerDatasetId = null,
        entityDetailsPane = EntityDetailsPane.PROPERTIES,
      )
    }

  /**
   * A submission opened for inspection: expands the right-hand panel on its feature's submissions
   * pane and docks the bottom data table.
   */
  fun withSubmissionOpened(tableDatasetId: String?) =
    withTableExpanded(false)
      .copy(
        selectedLayerDatasetId = null,
        entityDetailsPane = EntityDetailsPane.SUBMISSIONS,
        dashboardTableDatasetId = tableDatasetId ?: dashboardTableDatasetId,
        isDetailsPanelExpanded = true,
      )

  /**
   * A data collection form opened in the right-hand panel: expands the right-hand panel,
   * auto-collapses the left-hand panel (remembering its prior state), and docks the bottom data
   * table.
   */
  fun withFormOpened(): DashboardSession {
    val priorSidePanel =
      if (isFormOpen) {
        wasSidePanelExpandedBeforeForm
      } else {
        wasSidePanelExpandedBeforeTable ?: isSidePanelExpanded
      }
    return copy(
      isFormOpen = true,
      isSidePanelExpanded = false,
      wasSidePanelExpandedBeforeForm = priorSidePanel,
      wasSidePanelExpandedBeforeTable = null,
      isDetailsPanelExpanded = true,
      isDashboardTableExpanded = false,
    )
  }

  /**
   * The active data collection form finished or closed: restores the left-hand panel if it was open
   * before starting data collection.
   */
  fun withFormClosed(): DashboardSession {
    if (!isFormOpen) return this
    return copy(
      isFormOpen = false,
      isSidePanelExpanded = wasSidePanelExpandedBeforeForm ?: isSidePanelExpanded,
      wasSidePanelExpandedBeforeForm = null,
      wasSidePanelExpandedBeforeTable = null,
    )
  }

  fun withListDatasetCollapsedToggled(datasetId: String) =
    copy(
      collapsedListDatasetIds =
        if (datasetId in collapsedListDatasetIds) collapsedListDatasetIds - datasetId
        else collapsedListDatasetIds + datasetId
    )
}
