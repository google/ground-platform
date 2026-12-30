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
package org.openforis.collectone.web.ui.surveyeditor.dataset

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.ui.text.displayLabel
import org.openforis.collectone.app.ui.text.pluralRes
import org.openforis.collectone.app.ui.text.singularRes
import org.openforis.collectone.ui.controls.DropdownMenuItem
import org.openforis.collectone.ui.controls.IconButton
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_redo
import org.openforis.collectone.web.resources.formeditor_undo
import org.openforis.collectone.web.resources.surveyeditor_dataset_features_count
import org.openforis.collectone.web.resources.surveyeditor_dataset_issues_count
import org.openforis.collectone.web.resources.surveyeditor_dataset_more_options
import org.openforis.collectone.web.resources.surveyeditor_dataset_properties_count
import org.openforis.collectone.web.resources.surveyeditor_dataset_rows_count
import org.openforis.collectone.web.resources.surveyeditor_dataset_untitled
import org.openforis.collectone.web.ui.surveyeditor.DatasetActions
import org.openforis.collectone.web.ui.surveyeditor.SurveyDatasetsUiState

@Composable
internal fun DatasetHeader(
  uiState: SurveyDatasetsUiState,
  actions: DatasetActions,
  dataset: EntityDataset,
  issueCount: Int,
  totalPropertyCount: Int = dataset.properties.size,
  canUndo: Boolean = false,
  canRedo: Boolean = false,
  onUndo: () -> Unit = {},
  onRedo: () -> Unit = {},
) {
  var confirmDelete by remember { mutableStateOf(false) }

  if (confirmDelete) {
    ConfirmDeleteDatasetDialog(
      dataset = dataset,
      onConfirm = {
        confirmDelete = false
        actions.deleteDataset(dataset.key)
      },
      onDismiss = { confirmDelete = false },
    )
  }

  Surface(
    modifier = Modifier.fillMaxWidth(),
    color = MaterialTheme.colorScheme.surfaceContainer,
    tonalElevation = 1.dp,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      DatasetHeaderTitleColumn(
        dataset = dataset,
        totalPropertyCount = totalPropertyCount,
        modifier = Modifier.weight(1f),
      )
      if (!uiState.isReadOnly) {
        DatasetUndoRedoButtons(
          canUndo = canUndo,
          canRedo = canRedo,
          onUndo = onUndo,
          onRedo = onRedo,
        )
      }
      if (issueCount > 0) {
        DatasetHeaderIssuesBadge(issueCount = issueCount)
      }
      if (!uiState.isReadOnly) {
        DatasetHeaderOverflowMenu(dataset = dataset, onRequestDelete = { confirmDelete = true })
      }
    }
  }
}

@Composable
private fun DatasetHeaderTitleColumn(
  dataset: EntityDataset,
  totalPropertyCount: Int,
  modifier: Modifier = Modifier,
) {
  val itemsCount =
    pluralStringResource(
      if (dataset.kind == DatasetKind.MAP_LAYER) Res.plurals.surveyeditor_dataset_features_count
      else Res.plurals.surveyeditor_dataset_rows_count,
      dataset.rows.size,
      dataset.rows.size,
    )
  val propertiesCount =
    pluralStringResource(
      Res.plurals.surveyeditor_dataset_properties_count,
      totalPropertyCount,
      totalPropertyCount,
    )
  Column(modifier = modifier) {
    Text(
      text = stringResource(dataset.kind.singularRes),
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.primary,
      fontWeight = FontWeight.Bold,
    )
    Text(
      text = dataset.displayLabel(Res.string.surveyeditor_dataset_untitled),
      style = MaterialTheme.typography.titleLarge,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text =
        buildString {
          append("$itemsCount • $propertiesCount")
          if (dataset.kind == DatasetKind.MAP_LAYER) {
            append(" • ${stringResource(dataset.geometryType.pluralRes).lowercase()}")
          }
        },
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
internal fun DatasetUndoRedoButtons(
  canUndo: Boolean,
  canRedo: Boolean,
  onUndo: () -> Unit,
  onRedo: () -> Unit,
  dense: Boolean = false,
) {
  val iconButtonModifier = if (dense) Modifier.size(32.dp) else Modifier
  val iconModifier = if (dense) Modifier.size(18.dp) else Modifier
  Row(verticalAlignment = Alignment.CenterVertically) {
    IconButton(onClick = onUndo, enabled = canUndo, modifier = iconButtonModifier) {
      Icon(
        Icons.AutoMirrored.Outlined.Undo,
        contentDescription = stringResource(Res.string.formeditor_undo),
        modifier = iconModifier,
      )
    }
    IconButton(onClick = onRedo, enabled = canRedo, modifier = iconButtonModifier) {
      Icon(
        Icons.AutoMirrored.Outlined.Redo,
        contentDescription = stringResource(Res.string.formeditor_redo),
        modifier = iconModifier,
      )
    }
  }
}

@Composable
internal fun DatasetHeaderIssuesBadge(issueCount: Int) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(
      Icons.Outlined.Warning,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.error,
      modifier = Modifier.size(18.dp),
    )
    Spacer(Modifier.width(4.dp))
    Text(
      pluralStringResource(Res.plurals.surveyeditor_dataset_issues_count, issueCount, issueCount),
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.error,
      maxLines = 1,
      softWrap = false,
    )
  }
}

/**
 * Overflow menu items for a Map layer or Data table, shared with the consolidated Survey header.
 */
@Composable
internal fun ColumnScope.DatasetOverflowMenuItems(
  dataset: EntityDataset,
  onRequestDelete: () -> Unit,
  onDismiss: () -> Unit,
) {
  DropdownMenuItem(
    text = {
      Text(deleteDatasetMenuLabel(dataset.kind), color = MaterialTheme.colorScheme.error)
    },
    leadingIcon = {
      Icon(
        Icons.Outlined.Delete,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.error,
        modifier = Modifier.size(18.dp),
      )
    },
    onClick = {
      onDismiss()
      onRequestDelete()
    },
  )
}

@Composable
private fun DatasetHeaderOverflowMenu(dataset: EntityDataset, onRequestDelete: () -> Unit) {
  var menuOpen by remember { mutableStateOf(false) }
  Box {
    IconButton(onClick = { menuOpen = true }) {
      Icon(
        Icons.Outlined.MoreVert,
        contentDescription =
          stringResource(
            Res.string.surveyeditor_dataset_more_options,
            dataset.displayLabel(dataset.kind.singularRes),
          ),
      )
    }
    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
      DatasetOverflowMenuItems(
        dataset = dataset,
        onRequestDelete = onRequestDelete,
        onDismiss = { menuOpen = false },
      )
    }
  }
}
