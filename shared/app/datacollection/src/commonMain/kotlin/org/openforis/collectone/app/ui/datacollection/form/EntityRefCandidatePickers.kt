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
package org.openforis.collectone.app.ui.datacollection.form

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.StraightLineVector
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_clear_search
import org.openforis.collectone.app.resources.app_entity_ref_map_hint
import org.openforis.collectone.app.resources.app_filter_dataset_placeholder
import org.openforis.collectone.app.resources.app_no_dataset_items_yet
import org.openforis.collectone.app.resources.app_no_matching_dataset
import org.openforis.collectone.app.resources.app_search_map_features
import org.openforis.collectone.app.ui.common.CompactSearchField
import org.openforis.collectone.app.ui.datacollection.DataCollectionActions
import org.openforis.collectone.app.ui.datacollection.DataCollectionUiState
import org.openforis.collectone.app.ui.datacollection.entity.EntityListRow
import org.openforis.collectone.app.ui.datacollection.entity.EntityListRowStyle
import org.openforis.collectone.app.ui.text.targetTypeText
import org.openforis.collectone.ui.controls.Surface

/** Test tag of the `entityref` step's map ([EntityRefMapPicker]). */
const val ENTITY_REF_MAP_PICKER_TAG = "entity-ref-map-picker"

/**
 * Map mode of the `entityref` step: the map picker, on which tapping a feature of the target
 * dataset selects it. The map fills [modifier]'s size edge to edge, without a frame.
 */
@Composable
internal fun EntityRefMapPicker(
  form: FormPreviewItem,
  entityRefMap: @Composable (form: FormPreviewItem, modifier: Modifier) -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.clipToBounds().testTag(ENTITY_REF_MAP_PICKER_TAG)) {
    entityRefMap(form, Modifier.fillMaxSize())

    // Top-left map instructions badge
    Surface(
      modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
      shape = MaterialTheme.shapes.small,
      color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.90f),
      contentColor = MaterialTheme.colorScheme.inverseOnSurface,
    ) {
      Text(
        text =
          stringResource(
            Res.string.app_entity_ref_map_hint,
            form.targetTypeText.resolve().lowercase(),
          ),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.inverseOnSurface,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      )
    }
  }
}

/**
 * List mode of the `entityref` step: a search field over the matching features of the target
 * dataset, laid out in the caller's scrolling column.
 */
@Composable
internal fun EntityRefListPicker(
  uiState: DataCollectionUiState,
  actions: DataCollectionActions,
  form: FormPreviewItem,
  selectedEntity: GeospatialEntityItem?,
  filteredCandidates: List<GeospatialEntityItem>,
  distanceAndBearingToEntity: (entityId: String) -> StraightLineVector?,
) {
  CompactSearchField(
    query = uiState.openForm.entityRefSearchQuery,
    onQueryChange = { actions.updateEntityRefSearchQuery(it) },
    onClear = { actions.clearEntityRefSearchQuery() },
    placeholder =
      stringResource(
        Res.string.app_filter_dataset_placeholder,
        form.targetDatasetName.lowercase(),
      ),
    searchContentDescription = stringResource(Res.string.app_search_map_features),
    clearContentDescription = stringResource(Res.string.app_clear_search),
    modifier = Modifier.fillMaxWidth(),
  )

  if (filteredCandidates.isEmpty()) {
    // Plain text on the screen: an empty result needs no container.
    Text(
      text =
        stringResource(
          if (uiState.openForm.entityRefSearchQuery.isBlank()) {
            Res.string.app_no_dataset_items_yet
          } else {
            Res.string.app_no_matching_dataset
          },
          form.targetDatasetName.lowercase(),
        ),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
    )
  } else {
    val layersById =
      remember(uiState.survey.mapLayers) { uiState.survey.mapLayers.associateBy { it.id } }
    Column(modifier = Modifier.fillMaxWidth()) {
      filteredCandidates.take(40).forEach { candidate ->
        EntityListRow(
          entity = candidate,
          isSelected = selectedEntity?.id == candidate.id,
          enabled = uiState.isFormButtonEnabled(candidate, form),
          onClick = { actions.selectEntityRefForActiveForm(candidate.id) },
          style = EntityListRowStyle.STANDARD,
          layer = layersById[candidate.layerId],
          wayfinding = distanceAndBearingToEntity(candidate.id),
        )
      }
    }
  }
}
