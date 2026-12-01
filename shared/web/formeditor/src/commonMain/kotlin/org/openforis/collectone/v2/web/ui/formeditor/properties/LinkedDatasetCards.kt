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
package org.openforis.collectone.v2.web.ui.formeditor.properties

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.EditorDataset
import org.openforis.collectone.v2.app.domain.model.editor.SaveToMode
import org.openforis.collectone.v2.app.domain.model.hasGeometry
import org.openforis.collectone.v2.core.forms.ui.controls.AssistChip
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_create_data_table_for_form
import org.openforis.collectone.v2.web.resources.formeditor_create_map_layer_for_form
import org.openforis.collectone.v2.web.resources.formeditor_edit_data_table
import org.openforis.collectone.v2.web.resources.formeditor_edit_map_layer
import org.openforis.collectone.v2.web.resources.formeditor_linked_data_table_description
import org.openforis.collectone.v2.web.resources.formeditor_linked_map_layer_description
import org.openforis.collectone.v2.web.resources.formeditor_linked_to_dataset
import org.openforis.collectone.v2.web.resources.formeditor_open_dataset
import org.openforis.collectone.v2.web.resources.formeditor_submissions
import org.openforis.collectone.v2.web.resources.formeditor_unlink_data_table
import org.openforis.collectone.v2.web.resources.formeditor_unlink_map_layer
import org.openforis.collectone.v2.web.ui.common.SectionLabel
import org.openforis.collectone.v2.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.v2.web.ui.formeditor.SaveToActions
import org.openforis.collectone.v2.web.ui.formeditor.StatusRuleActions
import org.openforis.collectone.v2.web.ui.formeditor.form
import org.openforis.collectone.v2.web.ui.formeditor.saveto.SaveToEditor
import org.openforis.collectone.v2.web.ui.formeditor.saveto.datasetIcon
import org.openforis.collectone.v2.web.ui.formeditor.saveto.saveToSummary
import org.openforis.collectone.v2.web.ui.formeditor.saveto.submissionDescription
import org.openforis.collectone.v2.web.ui.formeditor.text

@Composable
internal fun SurveySubmissionsSection(
  uiState: FormEditorUiState,
  saveToActions: SaveToActions,
  statusRuleActions: StatusRuleActions,
  onSaveToModeChange: (SaveToMode) -> Unit,
  onOpenDataset: ((String) -> Unit)?,
  onCreateDataset: (() -> Unit)?,
  onUnlinkDataset: ((String) -> Unit)?,
) {
  val form = uiState.form
  val target = uiState.saveTarget
  val linkedDataset = uiState.datasets.firstOrNull { it.isLinkedToThisForm }
  SectionLabel(stringResource(Res.string.formeditor_submissions))
  when {
    form.saveTo.mode == SaveToMode.CREATE && linkedDataset != null ->
      LinkedDatasetCard(uiState.isReadOnly, linkedDataset, onOpenDataset, onUnlinkDataset)
    !uiState.isReadOnly && form.saveTo.mode == SaveToMode.CREATE && onCreateDataset != null ->
      CreateLinkedDatasetCard(
        form.hasGeometry,
        submissionDescription(form, target),
        onCreateDataset,
      )
    else -> TargetDatasetSummary(submissionDescription(form, target), target, onOpenDataset)
  }
  AdvancedSection(
    summary = saveToSummary(form, target),
    autoExpand = form.saveTo.isCustomized || uiState.formIssues.isNotEmpty(),
  ) {
    SaveToEditor(uiState, saveToActions, statusRuleActions, onSaveToModeChange)
  }
}

@Composable
private fun LinkedDatasetCard(
  isReadOnly: Boolean,
  linkedDataset: EditorDataset,
  onOpenDataset: ((String) -> Unit)?,
  onUnlinkDataset: ((String) -> Unit)?,
) {
  val isMapLayer = linkedDataset.isMapLayer
  val canUnlink = !isReadOnly && onUnlinkDataset != null && linkedDataset.key.isNotBlank()
  // The same neutral surface as the card shown before a map layer or data table is linked: the
  // link is ordinary form configuration, not a status to call out.
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor = MaterialTheme.colorScheme.onSurface,
    shape = MaterialTheme.shapes.small,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          Icons.Outlined.Link,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
          stringResource(Res.string.formeditor_linked_to_dataset, linkedDataset.displayName),
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      Text(
        stringResource(
          if (isMapLayer) Res.string.formeditor_linked_map_layer_description
          else Res.string.formeditor_linked_data_table_description
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (onOpenDataset != null || canUnlink) {
        LinkedDatasetActionsRow(
          linkedDataset = linkedDataset,
          onOpenDataset = onOpenDataset,
          onUnlinkDataset = onUnlinkDataset.takeIf { canUnlink },
        )
      }
    }
  }
}

@Composable
private fun LinkedDatasetActionsRow(
  linkedDataset: EditorDataset,
  onOpenDataset: ((String) -> Unit)?,
  onUnlinkDataset: ((String) -> Unit)?,
) {
  val isMapLayer = linkedDataset.isMapLayer
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    if (onOpenDataset != null) {
      Button(onClick = { onOpenDataset(linkedDataset.id) }) {
        Icon(datasetIcon(linkedDataset), contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(
          stringResource(
            if (isMapLayer) Res.string.formeditor_edit_map_layer
            else Res.string.formeditor_edit_data_table
          )
        )
      }
    }
    if (onUnlinkDataset != null) {
      OutlinedButton(onClick = { onUnlinkDataset(linkedDataset.key) }) {
        Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(
          stringResource(
            if (isMapLayer) Res.string.formeditor_unlink_map_layer
            else Res.string.formeditor_unlink_data_table
          )
        )
      }
    }
  }
}

@Composable
private fun CreateLinkedDatasetCard(
  hasGeometry: Boolean,
  description: String,
  onCreateDataset: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor = MaterialTheme.colorScheme.onSurface,
    shape = MaterialTheme.shapes.small,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Button(onClick = onCreateDataset) {
        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(
          stringResource(
            if (hasGeometry) Res.string.formeditor_create_map_layer_for_form
            else Res.string.formeditor_create_data_table_for_form
          )
        )
      }
    }
  }
}

@Composable
private fun TargetDatasetSummary(
  description: String,
  target: EditorDataset?,
  onOpenDataset: ((String) -> Unit)?,
) {
  Text(text = description, style = MaterialTheme.typography.bodyMedium)
  if (target != null) {
    AssistChip(
      onClick = { onOpenDataset?.invoke(target.id) },
      enabled = onOpenDataset != null,
      label = { Text(target.displayName) },
      leadingIcon = {
        Icon(datasetIcon(target), contentDescription = null, modifier = Modifier.size(16.dp))
      },
      trailingIcon =
        if (onOpenDataset != null) {
          {
            Icon(
              Icons.AutoMirrored.Outlined.OpenInNew,
              contentDescription =
                stringResource(Res.string.formeditor_open_dataset, target.displayName),
              modifier = Modifier.size(16.dp),
            )
          }
        } else {
          null
        },
    )
  }
}
