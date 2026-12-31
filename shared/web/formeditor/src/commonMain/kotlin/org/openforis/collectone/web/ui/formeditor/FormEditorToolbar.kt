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
package org.openforis.collectone.web.ui.formeditor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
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
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.SaveToMode
import org.openforis.collectone.ui.controls.Button
import org.openforis.collectone.ui.controls.DropdownMenuItem
import org.openforis.collectone.ui.controls.FilledTonalButton
import org.openforis.collectone.ui.controls.IconButton
import org.openforis.collectone.ui.controls.OutlinedButton
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.TextButton
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_cancel
import org.openforis.collectone.web.resources.formeditor_create_map_layer
import org.openforis.collectone.web.resources.formeditor_delete_form
import org.openforis.collectone.web.resources.formeditor_delete_form_message
import org.openforis.collectone.web.resources.formeditor_delete_form_title
import org.openforis.collectone.web.resources.formeditor_form_settings
import org.openforis.collectone.web.resources.formeditor_more_options
import org.openforis.collectone.web.resources.formeditor_preview
import org.openforis.collectone.web.resources.formeditor_redo
import org.openforis.collectone.web.resources.formeditor_undo
import org.openforis.collectone.web.resources.formeditor_untitled_form

/**
 * Returns [onCreateDataset] only when the form in [uiState] is editable, captures geometry, saves
 * by creating new features, and is not already linked to a dataset.
 */
fun formEditorCreateDatasetAction(
  uiState: FormEditorUiState,
  onCreateDataset: (() -> Unit)?,
): (() -> Unit)? {
  val linkedDataset = uiState.datasets.firstOrNull { it.isLinkedToThisForm }
  return onCreateDataset.takeIf {
    !uiState.isReadOnly &&
      uiState.form.hasGeometry &&
      uiState.form.saveTo.mode == SaveToMode.CREATE &&
      linkedDataset == null
  }
}

/**
 * Compact header-height controls for editing a form (Undo/Redo, optional Create map layer button,
 * Preview, and Form settings). Shared by the standalone [FormEditorToolbar] and the consolidated
 * Survey editor top header bar.
 */
@Composable
fun FormEditorHeaderControls(
  uiState: FormEditorUiState,
  selectionActions: FormSelectionActions,
  undoRedoActions: FormUndoRedoActions,
  previewActions: PreviewActions,
  onCreateDataset: (() -> Unit)?,
  showCreateDatasetButton: Boolean = true,
  showPreviewButton: Boolean = true,
  showFormSettingsButton: Boolean = true,
  dense: Boolean = false,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(if (dense) 6.dp else 10.dp),
  ) {
    if (!uiState.isReadOnly) {
      FormEditorUndoRedoButtons(
        uiState = uiState,
        undoRedoActions = undoRedoActions,
        dense = dense,
      )
    }
    FormEditorToolbarActionButtons(
      showCreateDatasetButton = showCreateDatasetButton,
      showPreviewButton = showPreviewButton,
      showFormSettingsButton = showFormSettingsButton,
      dense = dense,
      selectionActions = selectionActions,
      previewActions = previewActions,
      onCreateDataset = onCreateDataset,
    )
  }
}

/**
 * Overflow menu items for a form (compact-collapsed Preview / Form settings / Create map layer
 * actions and Delete form). Shared between the standalone toolbar and the consolidated Survey
 * editor header overflow menu.
 */
@Composable
fun ColumnScope.FormEditorOverflowMenuItems(
  selectionActions: FormSelectionActions,
  onDismiss: () -> Unit,
  onCreateDataset: (() -> Unit)? = null,
  onRequestDelete: (() -> Unit)? = null,
  onStartPreview: (() -> Unit)? = null,
  showPreviewItem: Boolean = false,
  showFormSettingsItem: Boolean = false,
  showCreateDatasetItem: Boolean = false,
) {
  val previewItemAction = onStartPreview.takeIf { showPreviewItem }
  val createDatasetItemAction = onCreateDataset.takeIf { showCreateDatasetItem }
  val hasCompactItems =
    previewItemAction != null || showFormSettingsItem || createDatasetItemAction != null
  if (hasCompactItems) {
    CompactOverflowItems(
      onStartPreview =
        previewItemAction?.let { preview ->
          {
            onDismiss()
            preview()
          }
        },
      showFormSettings = showFormSettingsItem,
      onSelectSettings = {
        onDismiss()
        selectionActions.selectFormSettings()
      },
      onCreateDataset =
        createDatasetItemAction?.let { create ->
          {
            onDismiss()
            create()
          }
        },
    )
    if (onRequestDelete != null) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
  }
  if (onRequestDelete != null) {
    DropdownMenuItem(
      text = {
        Text(
          stringResource(Res.string.formeditor_delete_form),
          color = MaterialTheme.colorScheme.error,
        )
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
}

/** Confirmation dialogs opened from the form overflow menu. */
@Composable
fun FormEditorOverflowDialogs(
  uiState: FormEditorUiState,
  confirmingDeleteForm: Boolean,
  onConfirmDeleteForm: (() -> Unit)?,
  onDismissDeleteForm: () -> Unit,
) {
  if (confirmingDeleteForm && onConfirmDeleteForm != null) {
    DeleteFormConfirmationDialog(
      formTitle =
        uiState.form.title.ifBlank { stringResource(Res.string.formeditor_untitled_form) },
      onConfirm = {
        onDismissDeleteForm()
        onConfirmDeleteForm()
      },
      onDismiss = onDismissDeleteForm,
    )
  }
}

@Composable
internal fun FormEditorToolbar(
  uiState: FormEditorUiState,
  selectionActions: FormSelectionActions,
  undoRedoActions: FormUndoRedoActions,
  previewActions: PreviewActions,
  onCreateDataset: (() -> Unit)?,
  onDelete: (() -> Unit)?,
) {
  var overflowExpanded by remember { mutableStateOf(false) }
  var confirmingDeleteForm by remember { mutableStateOf(false) }
  FormEditorOverflowDialogs(
    uiState = uiState,
    confirmingDeleteForm = confirmingDeleteForm,
    onConfirmDeleteForm = onDelete,
    onDismissDeleteForm = { confirmingDeleteForm = false },
  )
  Surface(
    modifier = Modifier.fillMaxWidth(),
    color = MaterialTheme.colorScheme.surfaceContainer,
    tonalElevation = 1.dp,
  ) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
      val isCompact = maxWidth < 960.dp
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        FormEditorToolbarTitle(uiState = uiState, isCompact = isCompact)
        if (!uiState.isReadOnly) {
          FormEditorUndoRedoButtons(uiState = uiState, undoRedoActions = undoRedoActions)
        }
        Spacer(Modifier.weight(1f))
        // The linked map layer or data table is shown in Form settings, not here.
        FormEditorToolbarActionButtons(
          showCreateDatasetButton = !isCompact,
          showPreviewButton = true,
          showFormSettingsButton = !isCompact,
          dense = false,
          selectionActions = selectionActions,
          previewActions = previewActions,
          onCreateDataset = onCreateDataset,
        )
        if (isCompact || onDelete != null) {
          FormEditorOverflowMenu(
            isCompact = isCompact,
            expanded = overflowExpanded,
            onExpandedChange = { overflowExpanded = it },
            selectionActions = selectionActions,
            onCreateDataset = onCreateDataset,
            onRequestDelete = onDelete?.let { { confirmingDeleteForm = true } },
          )
        }
      }
    }
  }
}

@Composable
private fun FormEditorToolbarActionButtons(
  showCreateDatasetButton: Boolean,
  showPreviewButton: Boolean,
  showFormSettingsButton: Boolean,
  dense: Boolean,
  selectionActions: FormSelectionActions,
  previewActions: PreviewActions,
  onCreateDataset: (() -> Unit)?,
) {
  val buttonModifier = if (dense) Modifier.height(36.dp) else Modifier
  val buttonPadding =
    if (dense) PaddingValues(horizontal = 10.dp, vertical = 0.dp) else ButtonDefaults.ContentPadding
  val iconSize = if (dense) 16.dp else 18.dp
  val iconGap = if (dense) 4.dp else 6.dp
  val textStyle =
    if (dense) MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
    else MaterialTheme.typography.labelLarge
  if (showCreateDatasetButton && onCreateDataset != null) {
    OutlinedButton(
      onClick = onCreateDataset,
      modifier = buttonModifier,
      contentPadding = buttonPadding,
    ) {
      Icon(Icons.Outlined.Layers, contentDescription = null, modifier = Modifier.size(iconSize))
      Spacer(Modifier.width(iconGap))
      Text(
        stringResource(Res.string.formeditor_create_map_layer),
        style = textStyle,
        softWrap = false,
      )
    }
  }
  // Every form action sits in this strip, in one button family: Preview (tonal), then Form
  // settings (filled) as the trailing, primary action.
  if (showPreviewButton) {
    FilledTonalButton(
      onClick = previewActions::startPreview,
      modifier = buttonModifier,
      contentPadding = buttonPadding,
    ) {
      Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(iconSize))
      Spacer(Modifier.width(iconGap))
      Text(stringResource(Res.string.formeditor_preview), style = textStyle, softWrap = false)
    }
  }
  if (showFormSettingsButton) {
    Button(
      onClick = selectionActions::selectFormSettings,
      modifier = buttonModifier,
      contentPadding = buttonPadding,
    ) {
      Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(iconSize))
      Spacer(Modifier.width(iconGap))
      Text(
        stringResource(Res.string.formeditor_form_settings),
        style = textStyle,
        softWrap = false,
      )
    }
  }
}

@Composable
private fun DeleteFormConfirmationDialog(
  formTitle: String,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(Res.string.formeditor_delete_form_title)) },
    text = { Text(stringResource(Res.string.formeditor_delete_form_message, formTitle)) },
    confirmButton = {
      TextButton(onClick = onConfirm) {
        Text(
          stringResource(Res.string.formeditor_delete_form),
          color = MaterialTheme.colorScheme.error,
        )
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(Res.string.formeditor_cancel)) }
    },
  )
}

@Composable
private fun FormEditorToolbarTitle(uiState: FormEditorUiState, isCompact: Boolean) {
  Column(modifier = Modifier.widthIn(max = if (isCompact) 200.dp else 300.dp)) {
    Text(
      text = uiState.form.title.ifBlank { stringResource(Res.string.formeditor_untitled_form) },
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun FormEditorUndoRedoButtons(
  uiState: FormEditorUiState,
  undoRedoActions: FormUndoRedoActions,
  dense: Boolean = false,
) {
  val iconButtonModifier = if (dense) Modifier.size(32.dp) else Modifier
  val iconModifier = if (dense) Modifier.size(18.dp) else Modifier
  Row(verticalAlignment = Alignment.CenterVertically) {
    IconButton(
      onClick = undoRedoActions::undo,
      enabled = uiState.canUndo,
      modifier = iconButtonModifier,
    ) {
      Icon(
        Icons.AutoMirrored.Outlined.Undo,
        contentDescription = stringResource(Res.string.formeditor_undo),
        modifier = iconModifier,
      )
    }
    IconButton(
      onClick = undoRedoActions::redo,
      enabled = uiState.canRedo,
      modifier = iconButtonModifier,
    ) {
      Icon(
        Icons.AutoMirrored.Outlined.Redo,
        contentDescription = stringResource(Res.string.formeditor_redo),
        modifier = iconModifier,
      )
    }
  }
}

@Composable
private fun FormEditorOverflowMenu(
  isCompact: Boolean,
  expanded: Boolean,
  onExpandedChange: (Boolean) -> Unit,
  selectionActions: FormSelectionActions,
  onCreateDataset: (() -> Unit)?,
  onRequestDelete: (() -> Unit)?,
) {
  Box {
    IconButton(onClick = { onExpandedChange(true) }) {
      Icon(
        Icons.Outlined.MoreVert,
        contentDescription = stringResource(Res.string.formeditor_more_options),
      )
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
      FormEditorOverflowMenuItems(
        selectionActions = selectionActions,
        onDismiss = { onExpandedChange(false) },
        onCreateDataset = onCreateDataset,
        onRequestDelete = onRequestDelete,
        showFormSettingsItem = isCompact,
        showCreateDatasetItem = isCompact,
      )
    }
  }
}

@Composable
private fun CompactOverflowItems(
  onStartPreview: (() -> Unit)?,
  showFormSettings: Boolean,
  onSelectSettings: () -> Unit,
  onCreateDataset: (() -> Unit)?,
) {
  if (onStartPreview != null) {
    DropdownMenuItem(
      text = { Text(stringResource(Res.string.formeditor_preview)) },
      leadingIcon = {
        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
      },
      onClick = onStartPreview,
    )
  }
  if (showFormSettings) {
    DropdownMenuItem(
      text = { Text(stringResource(Res.string.formeditor_form_settings)) },
      leadingIcon = {
        Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
      },
      onClick = onSelectSettings,
    )
  }
  if (onCreateDataset != null) {
    DropdownMenuItem(
      text = { Text(stringResource(Res.string.formeditor_create_map_layer)) },
      leadingIcon = {
        Icon(Icons.Outlined.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
      },
      onClick = onCreateDataset,
    )
  }
}
