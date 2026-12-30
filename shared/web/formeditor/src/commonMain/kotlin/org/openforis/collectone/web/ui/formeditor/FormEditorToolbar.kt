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
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Language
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.SaveToMode
import org.openforis.collectone.app.domain.model.editor.slugify
import org.openforis.collectone.app.domain.model.hasGeometry
import org.openforis.collectone.ui.controls.Button
import org.openforis.collectone.ui.controls.DropdownMenuItem
import org.openforis.collectone.ui.controls.FilledTonalButton
import org.openforis.collectone.ui.controls.IconButton
import org.openforis.collectone.ui.controls.OutlinedButton
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.TextButton
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_cancel
import org.openforis.collectone.web.resources.formeditor_create_data_table
import org.openforis.collectone.web.resources.formeditor_create_map_layer
import org.openforis.collectone.web.resources.formeditor_delete_form
import org.openforis.collectone.web.resources.formeditor_delete_form_message
import org.openforis.collectone.web.resources.formeditor_delete_form_title
import org.openforis.collectone.web.resources.formeditor_download_xforms_xml
import org.openforis.collectone.web.resources.formeditor_form_language_description
import org.openforis.collectone.web.resources.formeditor_form_settings
import org.openforis.collectone.web.resources.formeditor_language_default
import org.openforis.collectone.web.resources.formeditor_more_options
import org.openforis.collectone.web.resources.formeditor_preview
import org.openforis.collectone.web.resources.formeditor_redo
import org.openforis.collectone.web.resources.formeditor_save_as_template_menu
import org.openforis.collectone.web.resources.formeditor_template_subtitle
import org.openforis.collectone.web.resources.formeditor_undo
import org.openforis.collectone.web.resources.formeditor_untitled_form
import org.openforis.collectone.web.ui.common.IsoLanguages
import org.openforis.collectone.web.ui.common.downloadTextFile

/**
 * Returns [onCreateDataset] only when the form in [uiState] is editable, saves by creating new
 * features/rows, and is not already linked to a dataset.
 */
fun formEditorCreateDatasetAction(
  uiState: FormEditorUiState,
  onCreateDataset: (() -> Unit)?,
): (() -> Unit)? {
  val linkedDataset = uiState.datasets.firstOrNull { it.isLinkedToThisForm }
  return onCreateDataset.takeIf {
    !uiState.isReadOnly && uiState.form.saveTo.mode == SaveToMode.CREATE && linkedDataset == null
  }
}

/**
 * Compact header-height controls for editing a form (Undo/Redo, optional form language selector,
 * optional Create map layer/data table button, Mobile/Web preview toggle, Preview, and Form
 * settings). Shared by the standalone [FormEditorToolbar] and the consolidated Survey editor top
 * header bar.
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
    if (uiState.supportedLanguages.size > 1) {
      FormLanguageSelector(uiState, selectionActions, dense = dense)
    }
    FormEditorToolbarActionButtons(
      uiState = uiState,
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
 * Overflow menu items for a form (compact-collapsed Preview / Form settings / Create dataset
 * actions, Download XForms XML, Save as template, and Delete form). Shared between the standalone
 * toolbar and the consolidated Survey editor header overflow menu.
 */
@Composable
fun ColumnScope.FormEditorOverflowMenuItems(
  uiState: FormEditorUiState,
  selectionActions: FormSelectionActions,
  onDismiss: () -> Unit,
  onSaveAsTemplate: () -> Unit,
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
      hasGeometry = uiState.form.hasGeometry,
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
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
  }
  DropdownMenuItem(
    text = { Text(stringResource(Res.string.formeditor_download_xforms_xml)) },
    leadingIcon = {
      Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(18.dp))
    },
    onClick = {
      onDismiss()
      val baseName = slugify(uiState.form.title.ifBlank { uiState.form.formId }, fallback = "form")
      downloadTextFile(
        fileName = "$baseName.xml",
        mimeType = "application/xml",
        content = uiState.xformsXml,
      )
    },
  )
  // A template is already in the library.
  if (!uiState.isTemplate) {
    SaveAsTemplateMenuItem(uiState) {
      onDismiss()
      onSaveAsTemplate()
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

/** Confirmation and template dialogs opened from the form overflow menu. */
@Composable
fun FormEditorOverflowDialogs(
  uiState: FormEditorUiState,
  templateActions: TemplateActions,
  savingTemplate: Boolean,
  onDismissSaveAsTemplate: () -> Unit,
  confirmingDeleteForm: Boolean,
  onConfirmDeleteForm: (() -> Unit)?,
  onDismissDeleteForm: () -> Unit,
) {
  if (savingTemplate) {
    SaveAsTemplateDialog(uiState, templateActions, onDismiss = onDismissSaveAsTemplate)
  }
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
  templateActions: TemplateActions,
  onCreateDataset: (() -> Unit)?,
  onDelete: (() -> Unit)?,
) {
  var overflowExpanded by remember { mutableStateOf(false) }
  var savingTemplate by remember { mutableStateOf(false) }
  var confirmingDeleteForm by remember { mutableStateOf(false) }
  FormEditorOverflowDialogs(
    uiState = uiState,
    templateActions = templateActions,
    savingTemplate = savingTemplate,
    onDismissSaveAsTemplate = { savingTemplate = false },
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
        if (uiState.supportedLanguages.size > 1) {
          FormLanguageSelector(uiState, selectionActions)
        }
        // The linked map layer or data table is shown in Form settings, not here.
        FormEditorToolbarActionButtons(
          uiState = uiState,
          showCreateDatasetButton = !isCompact,
          showPreviewButton = true,
          showFormSettingsButton = !isCompact,
          dense = false,
          selectionActions = selectionActions,
          previewActions = previewActions,
          onCreateDataset = onCreateDataset,
        )
        FormEditorOverflowMenu(
          uiState = uiState,
          isCompact = isCompact,
          expanded = overflowExpanded,
          onExpandedChange = { overflowExpanded = it },
          selectionActions = selectionActions,
          onCreateDataset = onCreateDataset,
          onSaveAsTemplate = { savingTemplate = true },
          onRequestDelete = onDelete?.let { { confirmingDeleteForm = true } },
        )
      }
    }
  }
}

@Composable
private fun FormEditorToolbarActionButtons(
  uiState: FormEditorUiState,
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
        stringResource(
          if (uiState.form.hasGeometry) Res.string.formeditor_create_map_layer
          else Res.string.formeditor_create_data_table
        ),
        style = textStyle,
        softWrap = false,
      )
    }
  }
  // Every form action sits in this strip, in one button family: the platform toggle, then
  // Preview (tonal), then Form settings (filled) as the trailing, primary action.
  PreviewTargetToggle(uiState, selectionActions, dense = dense)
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
      Text(stringResource(Res.string.formeditor_form_settings), style = textStyle, softWrap = false)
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
    if (uiState.isTemplate) {
      Text(
        text = stringResource(Res.string.formeditor_template_subtitle),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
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
  uiState: FormEditorUiState,
  isCompact: Boolean,
  expanded: Boolean,
  onExpandedChange: (Boolean) -> Unit,
  selectionActions: FormSelectionActions,
  onCreateDataset: (() -> Unit)?,
  onSaveAsTemplate: () -> Unit,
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
        uiState = uiState,
        selectionActions = selectionActions,
        onDismiss = { onExpandedChange(false) },
        onSaveAsTemplate = onSaveAsTemplate,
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
  hasGeometry: Boolean,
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
      text = {
        Text(
          stringResource(
            if (hasGeometry) Res.string.formeditor_create_map_layer
            else Res.string.formeditor_create_data_table
          )
        )
      },
      leadingIcon = {
        Icon(Icons.Outlined.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
      },
      onClick = onCreateDataset,
    )
  }
}

/** The overflow menu's **Save as template…** item, disabled with the reason when unavailable. */
@Composable
private fun SaveAsTemplateMenuItem(uiState: FormEditorUiState, onClick: () -> Unit) {
  val unavailable = uiState.saveAsTemplateUnavailableReason?.text()
  DropdownMenuItem(
    text = {
      Column {
        Text(stringResource(Res.string.formeditor_save_as_template_menu))
        if (unavailable != null) {
          Text(
            unavailable,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.widthIn(max = 260.dp),
          )
        }
      }
    },
    leadingIcon = {
      Icon(Icons.Outlined.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
    },
    enabled = unavailable == null,
    onClick = onClick,
  )
}

internal fun languageDisplayName(code: String): String = IsoLanguages.findByCode(code)?.name ?: code

/**
 * Dropdown selector in the preview header that lets survey designers switch the active editing and
 * preview language across all languages configured on the survey.
 */
@Composable
internal fun FormLanguageSelector(
  uiState: FormEditorUiState,
  actions: FormSelectionActions,
  modifier: Modifier = Modifier,
  dense: Boolean = false,
) {
  var expanded by remember { mutableStateOf(false) }
  val activeCode = uiState.activeLanguage
  val activeName = languageDisplayName(activeCode)
  val languageDescription =
    stringResource(Res.string.formeditor_form_language_description, activeName)
  Box(modifier = modifier) {
    OutlinedButton(
      onClick = { expanded = true },
      modifier = Modifier.height(36.dp).semantics { contentDescription = languageDescription },
      contentPadding = PaddingValues(horizontal = if (dense) 8.dp else 12.dp, vertical = 0.dp),
    ) {
      Icon(Icons.Outlined.Language, contentDescription = null, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(if (dense) 4.dp else 6.dp))
      Text(activeName, style = MaterialTheme.typography.labelMedium, softWrap = false)
      Spacer(Modifier.width(if (dense) 2.dp else 4.dp))
      Icon(Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp))
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      uiState.supportedLanguages.forEach { code ->
        val name = languageDisplayName(code)
        val isDefault = code == uiState.defaultLanguage
        val isSelected = code == activeCode
        DropdownMenuItem(
          text = {
            Text(
              if (isDefault) stringResource(Res.string.formeditor_language_default, name) else name
            )
          },
          leadingIcon = {
            if (isSelected) {
              Icon(
                Icons.Outlined.Check,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
              )
            } else {
              Spacer(Modifier.size(18.dp))
            }
          },
          onClick = {
            expanded = false
            actions.selectLanguage(code)
          },
        )
      }
    }
  }
}
