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

import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.MapLayerItem
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.v2.app.domain.model.entityDatasetLayersIn
import org.openforis.collectone.v2.app.domain.model.relatedEntityForPropertyValue
import org.openforis.collectone.v2.app.domain.usecase.ResolvedLibrary
import org.openforis.collectone.v2.app.ui.navigation.EntityDetailsPane

/**
 * Screen state of the web dashboard (panel layout, data tables, layer selection, entity details
 * pane), the web Surveys landing page, and the searchable list's collapsed datasets, observed as an
 * immutable snapshot.
 */
data class DashboardUiState(
  /** The surveys, organizations, and the active survey's records, from the local data store. */
  val survey: DashboardDataState = DashboardDataState(),
  /**
   * Which panels of the web dashboard are open and how large, and which groups of the list are
   * collapsed.
   */
  val layout: DashboardLayoutState = DashboardLayoutState(),
) {
  // --- Surveys ---

  /** Whether the active survey exists in the store, so survey pages can open it. */
  val hasOpenableActiveSurvey: Boolean
    get() = survey.surveys.any { it.id == survey.activeSurveyId }

  /**
   * Resolved library of a new survey in [organizationId] (or a personal survey when `null`): its
   * pickable Purpose Packs are the organization's, then the global ones not hidden.
   */
  fun surveyLibrary(organizationId: String?): ResolvedLibrary =
    survey.surveyLibraries[organizationId.orEmpty()]
      ?: ResolvedLibrary(organizationId = organizationId)

  /** Organizations the signed-in user is an active member of. */
  val signedInUserOrganizations: List<Organization>
    get() = survey.organizations.filter { it.isMember(survey.signedInUserEmail) }

  fun organization(organizationId: String?): Organization? = organizationId?.let { id ->
    survey.organizations.firstOrNull { it.id == id }
  }

  // --- Datasets & list ---

  /** Layers backed by an entity dataset that own map features in the active survey. */
  val entityDatasetLayers: List<MapLayerItem>
    get() = survey.entities.entityDatasetLayersIn(survey.mapLayers)

  val visibleEntityDatasetLayers: List<MapLayerItem>
    get() = entityDatasetLayers.filter { it.isVisible }

  /** Resolves a property [value] of [entity] that references another record, if any. */
  fun relatedEntityForPropertyValue(
    entity: GeospatialEntityItem,
    value: String,
  ): GeospatialEntityItem? = survey.entities.relatedEntityForPropertyValue(entity, value)

  companion object {
    /** Default width of the web dashboard's left-hand panel, in dp. */
    const val DEFAULT_SIDE_PANEL_WIDTH_DP = 300f

    /** Narrowest the web dashboard's left-hand panel can be dragged, in dp. */
    const val MIN_SIDE_PANEL_WIDTH_DP = 240f

    /** Widest the web dashboard's left-hand panel can be dragged, in dp. */
    const val MAX_SIDE_PANEL_WIDTH_DP = 560f
  }
}

/** The surveys, organizations, and the active survey's records, from the local data store. */
data class DashboardDataState(
  val surveys: List<SurveyPreviewItem> = emptyList(),
  val activeSurveyId: String = "",
  val organizations: List<Organization> = emptyList(),
  val signedInUserEmail: String = "",
  /**
   * Resolved library of a new survey in each organization the signed-in user belongs to, keyed by
   * organization ID (`""` for a personal survey), for the Create survey dialog's Purpose Packs.
   */
  val surveyLibraries: Map<String, ResolvedLibrary> = emptyMap(),
  /** Map features of the active survey (every record, with or without geometry). */
  val entities: List<GeospatialEntityItem> = emptyList(),
  /** The active survey's map layers, styled with the published Survey editor draft (if any). */
  val mapLayers: List<MapLayerItem> = emptyList(),
)

/**
 * Which panels of the web dashboard are open and how large, and which groups of the list are
 * collapsed.
 */
data class DashboardLayoutState(
  /**
   * Whether the left-hand panel (searchable list) is expanded; collapsing gives a full-width map.
   */
  val isSidePanelExpanded: Boolean = true,
  /** Width of the left-hand panel when expanded, in dp (kept while collapsed). */
  val sidePanelWidthDp: Float = DashboardUiState.DEFAULT_SIDE_PANEL_WIDTH_DP,
  /**
   * Whether the right-hand floating panel (details card or open form) is expanded (vs. a compact
   * pill).
   */
  val isDetailsPanelExpanded: Boolean = true,
  /** Whether the bottom data table panel is expanded. It never expands automatically. */
  val isDashboardTableExpanded: Boolean = false,
  /** Entity dataset whose table is active in the bottom panel, or `null` for the first one. */
  val dashboardTableDatasetId: String? = null,
  /**
   * Whether the dedicated "Time series & imagery" bottom sheet is open (triggered from the selected
   * map feature's details card, or replacing the table bar while in data collection mode).
   */
  val isTimeSeriesOpen: Boolean = false,
  /**
   * Whether the "Time series & imagery" bottom sheet is expanded (showing the chart) vs. collapsed
   * to its header bar.
   */
  val isTimeSeriesExpanded: Boolean = false,
  /**
   * Entity dataset ID of the map layer or data table selected in the left-hand panel, or `null`.
   * Mutually exclusive with the selected map feature and submission (owned by the map and shell).
   */
  val selectedLayerDatasetId: String? = null,
  /** Which pane of the selected entity's details surface is showing: properties or submissions. */
  val entityDetailsPane: EntityDetailsPane = EntityDetailsPane.PROPERTIES,

  /** Entity dataset IDs whose map features are collapsed under their header row in the list. */
  val collapsedListDatasetIds: Set<String> = emptySet(),
)

/** One-off outcomes of dashboard actions that the app shell applies outside this slice. */
sealed interface DashboardEvent {
  /**
   * [surveyId] became the active survey (opened or created on the web); the shell clears every
   * selection scoped to the previous survey.
   */
  data class SurveyActivated(val surveyId: String) : DashboardEvent

  data class Notice(val message: String) : DashboardEvent
}
