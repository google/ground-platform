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
package org.openforis.collectone.web.ui.datacollection

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.ui.common.GeoIdText
import org.openforis.collectone.app.ui.datacollection.DataCollectionActions
import org.openforis.collectone.app.ui.datacollection.DataCollectionUiState
import org.openforis.collectone.app.ui.datacollection.entity.EntityGeometryIcon
import org.openforis.collectone.app.ui.text.targetTypeText
import org.openforis.collectone.core.forms.ui.BadgeTone
import org.openforis.collectone.core.forms.ui.TonalBadge
import org.openforis.collectone.core.forms.ui.controls.IconButton
import org.openforis.collectone.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.web_clear_search
import org.openforis.collectone.web.resources.web_completed
import org.openforis.collectone.web.resources.web_entity_ref_empty
import org.openforis.collectone.web.resources.web_entity_ref_filter_placeholder
import org.openforis.collectone.web.resources.web_entity_ref_no_matches
import org.openforis.collectone.web.resources.web_entity_ref_picker_instructions
import org.openforis.collectone.web.resources.web_search_map_features

/**
 * Web counterpart of the mobile `entityref` Map or List selector: an instruction to click a
 * matching feature on the map or in the left-hand list, plus a searchable list of candidates.
 */
@Composable
internal fun WebEntityRefPicker(
  uiState: DataCollectionUiState,
  actions: DataCollectionActions,
  form: FormPreviewItem,
) {
  val candidates = uiState.filteredEntityRefCandidates
  val total = uiState.allDatasetEntitiesForForm(form).size
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    EntityRefPickerInstructions(form)
    OutlinedTextField(
      value = uiState.openForm.entityRefSearchQuery,
      onValueChange = { actions.updateEntityRefSearchQuery(it) },
      modifier = Modifier.fillMaxWidth(),
      singleLine = true,
      colors =
        OutlinedTextFieldDefaults.colors(
          focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
      leadingIcon = {
        Icon(
          imageVector = Icons.Outlined.Search,
          contentDescription = stringResource(Res.string.web_search_map_features),
          modifier = Modifier.size(18.dp),
        )
      },
      trailingIcon = {
        if (uiState.openForm.entityRefSearchQuery.isNotEmpty()) {
          IconButton(onClick = { actions.clearEntityRefSearchQuery() }) {
            Icon(
              imageVector = Icons.Outlined.Close,
              contentDescription = stringResource(Res.string.web_clear_search),
              modifier = Modifier.size(16.dp),
            )
          }
        }
      },
      placeholder = {
        Text(
          text =
            stringResource(
              Res.string.web_entity_ref_filter_placeholder,
              form.targetDatasetName.lowercase(),
              total,
            ),
          style = MaterialTheme.typography.bodySmall,
        )
      },
    )
    if (candidates.isEmpty()) {
      Text(
        text =
          stringResource(
            if (uiState.openForm.entityRefSearchQuery.isBlank()) {
              Res.string.web_entity_ref_empty
            } else {
              Res.string.web_entity_ref_no_matches
            },
            form.targetDatasetName.lowercase(),
          ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    candidates.take(40).forEach { candidate ->
      EntityRefCandidateCard(
        candidate = candidate,
        isEligible = uiState.isFormButtonEnabled(candidate, form),
        onSelect = { actions.selectEntityRefForActiveForm(candidate.id) },
      )
    }
  }
}

@Composable
private fun EntityRefPickerInstructions(form: FormPreviewItem) {
  Surface(
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.TouchApp,
        contentDescription = null,
        modifier = Modifier.size(20.dp),
      )
      Text(
        text =
          stringResource(
            Res.string.web_entity_ref_picker_instructions,
            form.targetTypeText.resolve().lowercase(),
          ),
        style = MaterialTheme.typography.bodySmall,
      )
    }
  }
}

@Composable
private fun EntityRefCandidateCard(
  candidate: org.openforis.collectone.app.domain.model.GeospatialEntityItem,
  isEligible: Boolean,
  onSelect: () -> Unit,
) {
  OutlinedCard(
    onClick = onSelect,
    enabled = isEligible,
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.small,
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      EntityGeometryIcon(entity = candidate, size = 18.dp)
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = candidate.label,
          style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        GeoIdText(
          entity = candidate,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (!isEligible || candidate.hasWorkflowStatus) {
        TonalBadge(
          text =
            if (isEligible) candidate.mapStatusSummaryBadge
            else stringResource(Res.string.web_completed),
          tone =
            when {
              !isEligible -> BadgeTone.NEUTRAL
              candidate.markerSymbol == "✓" -> BadgeTone.PRIMARY
              candidate.markerSymbol == "◐" -> BadgeTone.TERTIARY
              else -> BadgeTone.WARNING
            },
        )
      }
    }
  }
}
