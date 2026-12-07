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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.EntityDatasetFeaturesGroup
import org.openforis.collectone.app.domain.model.EntityStatusFilterOption
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_features_lowercase
import org.openforis.collectone.app.resources.app_showing_first_features
import org.openforis.collectone.app.ui.common.CompactFilterChip
import org.openforis.collectone.app.ui.common.horizontalScrollWithMouseDrag
import org.openforis.collectone.app.ui.datacollection.SearchableListActions
import org.openforis.collectone.app.ui.datacollection.SearchableListUiState
import org.openforis.collectone.app.ui.datacollection.entity.EntityListRow
import org.openforis.collectone.app.ui.text.mapLayerDisplayName
import org.openforis.collectone.core.forms.ui.controls.Surface

/**
 * Start indent of map feature rows in the web dashboard's left-hand panel list, lining their
 * geometry icon up under the dataset header's color swatch (right of the collapse chevron).
 */
private val SidePanelEntityRowIndent = 30.dp

/** A dataset section (`MAP LAYERS` or `DATA TABLES`): one [EntityDatasetGroup] per dataset. */
@Composable
internal fun DatasetGroupsSection(
  icon: ImageVector,
  heading: String,
  groups: List<EntityDatasetFeaturesGroup>,
  uiState: SearchableListUiState,
  actions: SearchableListActions,
  isSidePanel: Boolean,
) {
  ListSectionHeading(icon = icon, text = heading, isMajor = !isSidePanel)
  groups.forEach { group ->
    val datasetId = group.datasetId
    key(datasetId) {
      EntityDatasetGroup(
        group = group,
        // Selecting and collapsing a dataset is only offered in the web side panel.
        isLayerSelected = isSidePanel && uiState.selectedLayerDatasetId == datasetId,
        isCollapsed = isSidePanel && datasetId in uiState.collapsedDatasetIds,
        // While a search query or a status filter on this dataset is active, it stays expanded
        // (see SearchableListUiState.collapsedDatasetIds) and its chevron is disabled.
        canCollapse = uiState.query.isBlank() && group.selectedStatusFilter == null,
        selectedEntityId = uiState.selectedEntityId,
        actions = actions,
        isSidePanel = isSidePanel,
      )
    }
  }
}

/**
 * Row of compact status filter chips shown beneath a map layer or data table header when that
 * dataset uses workflow status, allowing the user to filter its entities by status on both mobile
 * and web.
 */
@Composable
private fun EntityStatusFilterRow(
  options: List<EntityStatusFilterOption>,
  selectedStatus: String?,
  onToggleStatus: (String) -> Unit,
  isSidePanel: Boolean,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .padding(
          start = if (isSidePanel) 6.dp else 0.dp,
          top = if (isSidePanel) 2.dp else 0.dp,
          bottom = if (isSidePanel) 4.dp else 0.dp,
        )
        .horizontalScrollWithMouseDrag(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    options.forEach { option ->
      val isSelected =
        selectedStatus != null &&
          (selectedStatus.equals(option.status, ignoreCase = true) ||
            selectedStatus.equals(option.badgeText, ignoreCase = true))
      CompactFilterChip(
        selected = isSelected,
        onClick = { onToggleStatus(option.status) },
        label = option.badgeText,
      )
    }
  }
}

/** Most map features listed per dataset; larger datasets show a notice instead of the rest. */
private const val MAX_LISTED_FEATURES_PER_DATASET = 200

/**
 * One entity dataset of the list: its header row ([EntityDatasetHeaderRow]) and, unless
 * [isCollapsed], one single-line row per map feature (at most [MAX_LISTED_FEATURES_PER_DATASET]).
 */
@Composable
private fun EntityDatasetGroup(
  group: EntityDatasetFeaturesGroup,
  isLayerSelected: Boolean,
  isCollapsed: Boolean,
  canCollapse: Boolean,
  selectedEntityId: String?,
  actions: SearchableListActions,
  isSidePanel: Boolean,
) {
  val layer = group.layer
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(if (isSidePanel) 0.dp else 6.dp),
  ) {
    EntityDatasetHeaderRow(
      group = group,
      isLayerSelected = isLayerSelected,
      isCollapsed = isCollapsed,
      canCollapse = canCollapse,
      actions = actions,
      isSidePanel = isSidePanel,
    )

    if (!isCollapsed) {
      if (group.statusFilterOptions.isNotEmpty()) {
        EntityStatusFilterRow(
          options = group.statusFilterOptions,
          selectedStatus = group.selectedStatusFilter,
          onToggleStatus = { status -> actions.toggleListStatusFilter(group.datasetId, status) },
          isSidePanel = isSidePanel,
        )
      }
      // One single-line row per entity record: layer marker, label, and status chip.
      Column(modifier = Modifier.fillMaxWidth()) {
        group.entities.take(MAX_LISTED_FEATURES_PER_DATASET).forEach { entity ->
          EntityListRow(
            entity = entity,
            isSelected = entity.id == selectedEntityId,
            onClick = { actions.selectEntityFromList(entity.id) },
            compact = isSidePanel,
            compactHeight = SidePanelListRowHeight,
            compactStartIndent = SidePanelEntityRowIndent,
            layer = layer,
          )
        }
      }
      if (group.entities.size > MAX_LISTED_FEATURES_PER_DATASET) {
        Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
          contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text =
              stringResource(
                Res.string.app_showing_first_features,
                MAX_LISTED_FEATURES_PER_DATASET,
                group.entities.size,
                layer?.pluralNoun?.takeIf { it.isNotBlank() }
                  ?: stringResource(Res.string.app_features_lowercase),
                if (group.isMapLayer) mapLayerDisplayName(group.datasetName) else group.datasetName,
              ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
          )
        }
      }
    }
  }
}
