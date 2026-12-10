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
package org.openforis.collectone.app.ui.datacollection.searchablelist

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.TableRows
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_collapse_list_sheet
import org.openforis.collectone.app.resources.app_current_survey
import org.openforis.collectone.app.resources.app_device_offline
import org.openforis.collectone.app.resources.app_no_layers_or_places_match
import org.openforis.collectone.app.resources.app_no_local_layers_match
import org.openforis.collectone.app.resources.app_no_map_features_yet
import org.openforis.collectone.app.resources.app_no_map_layers_yet
import org.openforis.collectone.app.resources.app_offline_search_local_only
import org.openforis.collectone.app.resources.app_offline_searching_local
import org.openforis.collectone.app.resources.domain_dataset_kind_data_table_plural
import org.openforis.collectone.app.ui.datacollection.SearchableListActions
import org.openforis.collectone.app.ui.datacollection.SearchableListUiState
import org.openforis.collectone.app.ui.map.MapFeatureNoun
import org.openforis.collectone.app.ui.map.pluralText
import org.openforis.collectone.ui.SheetCircleIconButton
import org.openforis.collectone.ui.SurfaceAlphas
import org.openforis.collectone.ui.controls.Surface

/**
 * Searchable List content embedded inside the unified persistent bottom sheet (
 * [SurveyPersistentBottomSheetContent]) when no specific entity or submission is selected:
 * - On mobile, peeks at the bottom of the map with the active survey title and area name in the
 *   bottom card heading; whenever the sheet is raised above collapsed, the host sets [onCollapse]
 *   and a circular Close button shows to the right of the title. Places results are shown in the
 *   full-screen search overlay rather than in the normal mobile bottom sheet.
 * - Expands to display the status filter chips ([StatusFilterChipRow]) when the survey uses
 *   workflow status, the map layers (grouped by spatial layer with un-nested entity records,
 *   reusing [EntitySummaryHeader] and [EntityMetadataAndActionsRow]) without a heading, **Data
 *   tables** (tabular datasets), and (when [showPlaces] is `true`, e.g. in the web side panel)
 *   **Places**.
 *
 * When [isSidePanel] is `true` (the web dashboard's left-hand panel), the header displays the
 * compact search field ([ListSearchField]), the Expand/Collapse sheet button is hidden, and the
 * list uses a denser, mouse-oriented layout: dataset header rows and map feature rows share one
 * compact [SidePanelListRowHeight], each dataset header has a chevron left of its name that
 * collapses or expands its map features ([SearchableListActions.toggleListDatasetCollapsed]; all
 * datasets show expanded while searching), and the layer visibility toggle appears only while the
 * header row is hovered or focused, or while the layer is hidden.
 */
@Composable
fun BottomSheetSearchableListContent(
  uiState: SearchableListUiState,
  actions: SearchableListActions,
  modifier: Modifier = Modifier,
  isSidePanel: Boolean = false,
  showPlaces: Boolean = isSidePanel,
  onCollapse: (() -> Unit)? = null,
) {
  Column(modifier = modifier) {
    SearchableListHeader(
      uiState = uiState,
      actions = actions,
      isSidePanel = isSidePanel,
      onCollapse = onCollapse,
    )

    if (isSidePanel) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }

    SearchableListResultsBody(
      uiState = uiState,
      actions = actions,
      isSidePanel = isSidePanel,
      showPlaces = showPlaces,
      modifier = Modifier.weight(1f).fillMaxWidth(),
    )
  }
}

/**
 * Scrollable list of the status filter chips, the map layers, **Data tables**, and (when
 * [showPlaces] is `true` and the device is online) **Places**, shared by
 * [BottomSheetSearchableListContent] and the mobile full-screen search overlay.
 */
@Composable
fun SearchableListResultsBody(
  uiState: SearchableListUiState,
  actions: SearchableListActions,
  modifier: Modifier = Modifier,
  isSidePanel: Boolean = false,
  showPlaces: Boolean = true,
) {
  val matchedPlaces = uiState.places
  val groupedEntities = uiState.entityGroups
  val mapLayerGroups = groupedEntities.filter { it.isMapLayer }
  val dataTableGroups = groupedEntities.filterNot { it.isMapLayer }

  // The web side panel uses a denser layout (mouse pointer) than the touch-first mobile sheet.
  Column(
    modifier =
      modifier
        .verticalScroll(rememberScrollState())
        .padding(
          horizontal = if (isSidePanel) 8.dp else 14.dp,
          vertical = if (isSidePanel) 8.dp else 10.dp,
        ),
    verticalArrangement = Arrangement.spacedBy(if (isSidePanel) 8.dp else 12.dp),
  ) {
    if (uiState.statusFilterChips.isNotEmpty()) {
      StatusFilterChipRow(
        chips = uiState.statusFilterChips,
        onToggleStatus = actions::toggleListStatusFilter,
        onClearStatusFilter = actions::clearListStatusFilter,
        isSidePanel = isSidePanel,
      )
    }

    if (mapLayerGroups.isNotEmpty()) {
      DatasetGroupsSection(
        groups = mapLayerGroups,
        uiState = uiState,
        actions = actions,
        isSidePanel = isSidePanel,
      )
    }

    if (dataTableGroups.isNotEmpty()) {
      if (mapLayerGroups.isNotEmpty()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      }
      ListSectionHeading(
        text = stringResource(Res.string.domain_dataset_kind_data_table_plural).uppercase(),
        icon = Icons.Outlined.TableRows,
        isMajor = true,
      )
      DatasetGroupsSection(
        groups = dataTableGroups,
        uiState = uiState,
        actions = actions,
        isSidePanel = isSidePanel,
      )
    }

    // Places are only available online, and only shown where requested (web side panel and mobile
    // full-screen search, never the normal mobile bottom sheet).
    val visiblePlaces = if (showPlaces && uiState.isOnline) matchedPlaces else emptyList()
    if (visiblePlaces.isNotEmpty()) {
      if (groupedEntities.isNotEmpty()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      }
      PlacesSection(places = visiblePlaces, actions = actions, isSidePanel = isSidePanel)
    }

    if (visiblePlaces.isEmpty() && groupedEntities.all { it.entities.isEmpty() }) {
      EmptySearchableListMessage(
        query = uiState.query.ifBlank { uiState.selectedStatusFilter.orEmpty() },
        isOnline = uiState.isOnline,
        hasMapLayers = uiState.hasMapLayers,
      )
    }
  }
}

/**
 * Sticky top of the searchable list: the compact search field in the web side panel, or the
 * survey's title and area on mobile (with a circular Close button to their right when [onCollapse]
 * is set).
 */
@Composable
private fun SearchableListHeader(
  uiState: SearchableListUiState,
  actions: SearchableListActions,
  isSidePanel: Boolean,
  onCollapse: (() -> Unit)?,
) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    if (isSidePanel) {
      ListSearchField(
        query = uiState.query,
        onQueryChange = {
          actions.updateListSearchQuery(it)
          if (it.isNotEmpty() && !uiState.isSheetExpanded) {
            actions.updateEntityBottomSheetExpanded(true)
          }
        },
        onClear = { actions.clearListSearchQuery() },
        compact = true,
        modifier = Modifier.fillMaxWidth(),
      )
    } else {
      SurveyPeekHeading(
        title = uiState.surveyTitle,
        location = uiState.surveyLocation,
        onCollapse = onCollapse,
      )
    }
  }
}

/**
 * The mobile sheet's heading: a `CURRENT SURVEY` line in the list's section heading style, the
 * survey [title] under it, on two lines at most, and, when known, its area [location]. Whenever the
 * sheet is raised above collapsed ([onCollapse] is set), a circular Close button to the right of
 * the title collapses it back to the map.
 */
@Composable
private fun SurveyPeekHeading(title: String, location: String, onCollapse: (() -> Unit)?) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.Top,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      ListSectionHeading(text = stringResource(Res.string.app_current_survey).uppercase())
      val titleStyle = MaterialTheme.typography.titleLarge
      Text(
        text = title,
        style =
          titleStyle.copy(
            fontSize = (titleStyle.fontSize.value - 2f).sp,
            fontWeight = FontWeight.Bold,
          ),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      if (location.isNotBlank()) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.LocationOn,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(13.dp),
          )
          Text(
            text = location,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
    if (onCollapse != null) {
      SheetCircleIconButton(onClick = onCollapse) {
        Icon(
          imageVector = Icons.Outlined.Close,
          contentDescription = stringResource(Res.string.app_collapse_list_sheet),
          tint = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

/**
 * Mobile offline banner explaining that search only covers local map features (named by
 * [entitiesCountNoun]) and that Places search is not available offline.
 */
@Composable
fun OfflineSearchBanner(entitiesCountNoun: MapFeatureNoun, modifier: Modifier = Modifier) {
  Surface(
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = SurfaceAlphas.STRONG),
    contentColor = MaterialTheme.colorScheme.onErrorContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.CloudOff,
        contentDescription = stringResource(Res.string.app_device_offline),
        tint = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.size(16.dp),
      )
      val countNoun = entitiesCountNoun.pluralText.resolve()
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(Res.string.app_offline_searching_local, countNoun),
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onErrorContainer,
        )
        Text(
          text = stringResource(Res.string.app_offline_search_local_only, countNoun),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f),
        )
      }
    }
  }
}

/**
 * Heading of a section of the searchable list (`CURRENT SURVEY`, `PLACES`): an all-caps [text] in
 * the primary color, after its [icon] when it has one. A [isMajor] heading (`DATA TABLES`) is
 * larger and in the text color, so it reads as the heading of a whole part of the list rather than
 * as a label.
 */
@Composable
internal fun ListSectionHeading(text: String, icon: ImageVector? = null, isMajor: Boolean = false) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(top = if (isMajor) 4.dp else 0.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(if (isMajor) 8.dp else 6.dp),
  ) {
    if (icon != null) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(if (isMajor) 20.dp else 15.dp),
      )
    }
    Text(
      text = text,
      style =
        if (isMajor) {
          MaterialTheme.typography.titleMedium.copy(
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            letterSpacing = 0.8.sp,
          )
        } else {
          MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            letterSpacing = 0.6.sp,
          )
        },
    )
  }
}

/**
 * Shown when the searchable list has no visible items:
 * - When [query] is blank (no active filter), shows that the survey has no map features yet (when
 *   [hasMapLayers] is `true`) or no map layers yet.
 * - When a non-blank [query] filters out all items, shows the filtered empty state (online: map
 *   layers and places; offline: local map layers only).
 */
@Composable
private fun EmptySearchableListMessage(query: String, isOnline: Boolean, hasMapLayers: Boolean) {
  val trimmedQuery = query.trim()
  Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
    Text(
      text =
        when {
          trimmedQuery.isEmpty() && hasMapLayers ->
            stringResource(Res.string.app_no_map_features_yet)
          trimmedQuery.isEmpty() -> stringResource(Res.string.app_no_map_layers_yet)
          isOnline -> stringResource(Res.string.app_no_layers_or_places_match, trimmedQuery)
          else -> stringResource(Res.string.app_no_local_layers_match, trimmedQuery)
        },
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
