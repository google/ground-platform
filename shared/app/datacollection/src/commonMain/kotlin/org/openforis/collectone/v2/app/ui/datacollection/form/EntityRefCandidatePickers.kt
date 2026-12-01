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
package org.openforis.collectone.v2.app.ui.datacollection.form

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.FormPreviewItem
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.StraightLineVector
import org.openforis.collectone.v2.app.resources.Res
import org.openforis.collectone.v2.app.resources.app_clear_search
import org.openforis.collectone.v2.app.resources.app_dataset_on_map
import org.openforis.collectone.v2.app.resources.app_entity_ref_map_hint
import org.openforis.collectone.v2.app.resources.app_filter_dataset_placeholder
import org.openforis.collectone.v2.app.resources.app_no_dataset_items_yet
import org.openforis.collectone.v2.app.resources.app_no_matching_dataset
import org.openforis.collectone.v2.app.resources.app_search_map_features
import org.openforis.collectone.v2.app.ui.datacollection.DataCollectionActions
import org.openforis.collectone.v2.app.ui.datacollection.DataCollectionUiState
import org.openforis.collectone.v2.app.ui.text.targetTypeText
import org.openforis.collectone.v2.app.ui.text.wayfindingBadge
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.v2.core.forms.ui.controls.Surface

/**
 * Map mode of the `entityref` step: the map picker over one-tap cards of the target dataset's
 * features.
 */
@Composable
internal fun EntityRefMapPicker(
  uiState: DataCollectionUiState,
  actions: DataCollectionActions,
  form: FormPreviewItem,
  selectedEntity: GeospatialEntityItem?,
  allDatasetCandidates: List<GeospatialEntityItem>,
  distanceAndBearingToEntity: (entityId: String) -> StraightLineVector?,
  entityRefMap: @Composable (form: FormPreviewItem, modifier: Modifier) -> Unit,
) {
  OutlinedCard(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(240.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(Color.Transparent)
      ) {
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

      // Interactive map feature chips for quick one-tap selection on map
      Column(
        modifier = Modifier.fillMaxWidth().padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = stringResource(Res.string.app_dataset_on_map, form.targetDatasetName),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary,
        )
        allDatasetCandidates.take(40).forEach { candidate ->
          EntityRefCandidateOptionCard(
            isEligible = uiState.isFormButtonEnabled(candidate, form),
            wayfindingBadge = wayfindingBadge(distanceAndBearingToEntity(candidate.id)),
            candidate = candidate,
            isSelected = selectedEntity?.id == candidate.id,
            onSelect = { actions.selectEntityRefForActiveForm(candidate.id) },
          )
        }
      }
    }
  }
}

/**
 * List mode of the `entityref` step: a search field over the matching features of the target
 * dataset.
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
  OutlinedTextField(
    value = uiState.openForm.entityRefSearchQuery,
    onValueChange = { actions.updateEntityRefSearchQuery(it) },
    modifier = Modifier.fillMaxWidth(),
    singleLine = true,
    leadingIcon = {
      Icon(
        imageVector = Icons.Outlined.Search,
        contentDescription = stringResource(Res.string.app_search_map_features),
        modifier = Modifier.size(18.dp),
      )
    },
    trailingIcon = {
      if (uiState.openForm.entityRefSearchQuery.isNotEmpty()) {
        IconButton(onClick = { actions.clearEntityRefSearchQuery() }) {
          Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = stringResource(Res.string.app_clear_search),
            modifier = Modifier.size(16.dp),
          )
        }
      }
    },
    placeholder = {
      Text(
        text =
          stringResource(
            Res.string.app_filter_dataset_placeholder,
            form.targetDatasetName.lowercase(),
          ),
        style = MaterialTheme.typography.bodySmall,
      )
    },
  )

  if (filteredCandidates.isEmpty()) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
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
        modifier = Modifier.padding(16.dp),
      )
    }
  } else {
    filteredCandidates.take(40).forEach { candidate ->
      EntityRefCandidateOptionCard(
        isEligible = uiState.isFormButtonEnabled(candidate, form),
        wayfindingBadge = wayfindingBadge(distanceAndBearingToEntity(candidate.id)),
        candidate = candidate,
        isSelected = selectedEntity?.id == candidate.id,
        onSelect = { actions.selectEntityRefForActiveForm(candidate.id) },
      )
    }
  }
}
