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
package org.openforis.collectone.web.ui.surveyeditor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.ui.text.displayLabel
import org.openforis.collectone.app.ui.text.labelRes
import org.openforis.collectone.app.ui.text.singularRes
import org.openforis.collectone.ui.controls.Button
import org.openforis.collectone.ui.controls.OutlinedButton
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.TextButton
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_more_options
import org.openforis.collectone.web.resources.formeditor_untitled_form
import org.openforis.collectone.web.resources.surveyeditor_close
import org.openforis.collectone.web.resources.surveyeditor_dataset_more_options
import org.openforis.collectone.web.resources.surveyeditor_dataset_untitled
import org.openforis.collectone.web.resources.surveyeditor_header_all_changes_published
import org.openforis.collectone.web.resources.surveyeditor_header_discard
import org.openforis.collectone.web.resources.surveyeditor_header_discard_unpublished_message
import org.openforis.collectone.web.resources.surveyeditor_header_discard_unpublished_title
import org.openforis.collectone.web.resources.surveyeditor_header_discard_unsaved_message
import org.openforis.collectone.web.resources.surveyeditor_header_discard_unsaved_title
import org.openforis.collectone.web.resources.surveyeditor_header_draft_saved
import org.openforis.collectone.web.resources.surveyeditor_header_fix_issues_to_publish
import org.openforis.collectone.web.resources.surveyeditor_header_fix_issues_to_save
import org.openforis.collectone.web.resources.surveyeditor_header_keep_editing
import org.openforis.collectone.web.resources.surveyeditor_header_survey_editor
import org.openforis.collectone.web.resources.surveyeditor_header_unpublished_changes
import org.openforis.collectone.web.resources.surveyeditor_header_unsaved_changes
import org.openforis.collectone.web.resources.surveyeditor_lifecycle_reopen
import org.openforis.collectone.web.resources.surveyeditor_untitled_survey
import org.openforis.collectone.web.resources.surveyeditor_working_copy_continue
import org.openforis.collectone.web.resources.surveyeditor_working_copy_discard
import org.openforis.collectone.web.resources.surveyeditor_working_copy_prompt_draft_message
import org.openforis.collectone.web.resources.surveyeditor_working_copy_prompt_published_message
import org.openforis.collectone.web.resources.surveyeditor_working_copy_prompt_title
import org.openforis.collectone.web.ui.common.WebHeaderContext
import org.openforis.collectone.web.ui.common.WebHeaderSupportingText
import org.openforis.collectone.web.ui.formeditor.FormEditorHeaderControls
import org.openforis.collectone.web.ui.formeditor.FormEditorOverflowDialogs
import org.openforis.collectone.web.ui.formeditor.FormEditorOverflowMenuItems
import org.openforis.collectone.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.web.ui.formeditor.FormSelectionActions
import org.openforis.collectone.web.ui.formeditor.FormUndoRedoActions
import org.openforis.collectone.web.ui.formeditor.PreviewActions
import org.openforis.collectone.web.ui.formeditor.TemplateActions
import org.openforis.collectone.web.ui.formeditor.formEditorCreateDatasetAction
import org.openforis.collectone.web.ui.surveyeditor.dataset.ConfirmDeleteDatasetDialog
import org.openforis.collectone.web.ui.surveyeditor.dataset.DatasetHeaderIssuesBadge
import org.openforis.collectone.web.ui.surveyeditor.dataset.DatasetOverflowMenuItems
import org.openforis.collectone.web.ui.surveyeditor.dataset.DatasetUndoRedoButtons
import org.openforis.collectone.web.ui.surveyeditor.details.SurveyStatusBadgeMenu

/**
 * Slots [SurveyEditorPage] supplies to its host's top header bar (`WebAppHeader`): [context] on the
 * left, [actions] on the right, and optional section-specific [overflowActions] (shown when a Form,
 * Map layer, or Data table is selected) with [overflowContentDescription].
 */
data class SurveyEditorHeaderSlots(
  val navigationIcon: @Composable () -> Unit = {},
  val context: @Composable () -> Unit,
  val actions: @Composable RowScope.() -> Unit,
  val overflowActions: (@Composable ColumnScope.(dismiss: () -> Unit) -> Unit)? = null,
  val overflowContentDescription: String? = null,
  val compactSpacing: Boolean = false,
)

/** Which active editor section's controls are consolidated into [SurveyEditorTopBar]. */
internal sealed interface SurveyEditorTopBarSection {
  /** Survey-level panes (Details, Purposes, Imagery sources, Sharing): survey header only. */
  data object SurveyLevel : SurveyEditorTopBarSection

  /** Form editor consolidated into the top survey header bar. */
  data class Form(
    val formKey: String,
    val uiState: FormEditorUiState,
    val selectionActions: FormSelectionActions,
    val undoRedoActions: FormUndoRedoActions,
    val previewActions: PreviewActions,
    val templateActions: TemplateActions,
    val onCreateDataset: (() -> Unit)?,
    val onDelete: (() -> Unit)?,
  ) : SurveyEditorTopBarSection

  /** Map layer or Data table editor consolidated into the top survey header bar. */
  data class Dataset(
    val dataset: EntityDataset,
    val issueCount: Int,
    val canUndo: Boolean,
    val canRedo: Boolean,
    val onUndo: () -> Unit,
    val onRedo: () -> Unit,
    val onDelete: () -> Unit,
  ) : SurveyEditorTopBarSection
}

/** Responsive visibility decisions for the consolidated Form editor top header bar. */
internal data class FormHeaderLayout(
  val showFloatingStatus: Boolean,
  val showPreviewButton: Boolean,
  val showFormSettingsButton: Boolean,
  val showCreateDatasetButton: Boolean,
)

private const val HEADER_FIXED_CHROME_DP = 400f
private const val HEADER_MIN_TITLE_DP = 180f
private const val HEADER_UNDO_REDO_DP = 70f
private const val HEADER_FORM_LANGUAGE_DP = 102f
private const val HEADER_PLATFORM_TOGGLE_DP = 156f
private const val HEADER_PREVIEW_BUTTON_DP = 98f
private const val HEADER_CLOSE_BUTTON_DP = 68f
private const val HEADER_DIRTY_ACTIONS_DP = 220f
private const val HEADER_REOPEN_BUTTON_DP = 86f
private const val HEADER_STATUS_TEXT_DP = 128f
private const val HEADER_FORM_SETTINGS_DP = 124f
private const val HEADER_CREATE_DATASET_DP = 148f

/**
 * Computes which secondary controls stay inline versus moving into the form overflow menu so the
 * stacked survey/form titles stay readable across desktop widths. Validation issue counts always
 * stay visible; routine/implied publish text yields before core editing controls on tight widths.
 */
internal fun computeFormHeaderLayout(
  headerWidthDp: Float,
  isReadOnly: Boolean,
  hasMultipleLanguages: Boolean,
  hasCreateDataset: Boolean,
  hasUnpublishedChanges: Boolean,
  canReopen: Boolean,
  hasIssues: Boolean,
): FormHeaderLayout {
  val essentialFormDp =
    (if (!isReadOnly) HEADER_UNDO_REDO_DP else 0f) +
      (if (hasMultipleLanguages) HEADER_FORM_LANGUAGE_DP else 0f) +
      HEADER_PLATFORM_TOGGLE_DP
  val surveyActionsDp =
    (if (canReopen) HEADER_REOPEN_BUTTON_DP else 0f) +
      (if (hasUnpublishedChanges) HEADER_DIRTY_ACTIONS_DP else HEADER_CLOSE_BUTTON_DP)
  var remaining =
    headerWidthDp - HEADER_FIXED_CHROME_DP - HEADER_MIN_TITLE_DP - essentialFormDp - surveyActionsDp
  val showPreviewButton =
    remaining >= HEADER_PREVIEW_BUTTON_DP + if (hasIssues) HEADER_STATUS_TEXT_DP else 0f
  if (showPreviewButton) remaining -= HEADER_PREVIEW_BUTTON_DP
  val showFloatingStatus = hasIssues || remaining >= HEADER_STATUS_TEXT_DP
  if (showFloatingStatus) remaining -= HEADER_STATUS_TEXT_DP
  val showFormSettingsButton = remaining >= HEADER_FORM_SETTINGS_DP
  if (showFormSettingsButton) remaining -= HEADER_FORM_SETTINGS_DP
  val showCreateDatasetButton = hasCreateDataset && remaining >= HEADER_CREATE_DATASET_DP
  return FormHeaderLayout(
    showFloatingStatus = showFloatingStatus,
    showPreviewButton = showPreviewButton,
    showFormSettingsButton = showFormSettingsButton,
    showCreateDatasetButton = showCreateDatasetButton,
  )
}

/**
 * Consolidated top header bar for the Survey editor.
 *
 * On survey-level sections (Survey details, Purposes, Imagery sources, Sharing), shows the survey
 * title, clickable lifecycle status pill, organization, and save/publish state on the left with
 * Close / Discard / Publish actions on the right (no app overflow menu). When a Form, Map layer, or
 * Data table is selected, consolidates that editor's title (stacked beneath the smaller survey
 * title with a section icon), floating publish status, toolbar controls, and section overflow menu
 * into the single top bar.
 */
@Composable
internal fun SurveyEditorTopBar(
  uiState: SurveyEditorUiState,
  actions: SurveyLifecycleActions,
  section: SurveyEditorTopBarSection,
  header: @Composable (SurveyEditorHeaderSlots) -> Unit,
) {
  var isConfirmingDiscard by remember { mutableStateOf(false) }

  when (section) {
    SurveyEditorTopBarSection.SurveyLevel ->
      header(
        SurveyEditorHeaderSlots(
          context = { SurveyEditorHeaderContext(uiState = uiState, actions = actions) },
          actions = {
            SurveyEditorHeaderActions(
              uiState = uiState,
              actions = actions,
              onRequestDiscard = { isConfirmingDiscard = true },
            )
          },
        )
      )
    is SurveyEditorTopBarSection.Form ->
      ConsolidatedFormHeader(
        uiState = uiState,
        actions = actions,
        formSection = section,
        onRequestDiscard = { isConfirmingDiscard = true },
        header = header,
      )
    is SurveyEditorTopBarSection.Dataset ->
      ConsolidatedDatasetHeader(
        uiState = uiState,
        actions = actions,
        datasetSection = section,
        onRequestDiscard = { isConfirmingDiscard = true },
        header = header,
      )
  }

  if (isConfirmingDiscard) {
    ConfirmDiscardDialog(
      isDraft = uiState.isDraft,
      onDiscard = {
        isConfirmingDiscard = false
        actions.close()
      },
      onDismiss = { isConfirmingDiscard = false },
    )
  }

  if (uiState.session.isPromptingWorkingCopy) {
    WorkingCopyPromptDialog(
      isDraft = uiState.isDraft,
      onContinue = actions::continueWorkingCopy,
      onDiscard = actions::discardChanges,
    )
  }
}

@Composable
private fun ConsolidatedFormHeader(
  uiState: SurveyEditorUiState,
  actions: SurveyLifecycleActions,
  formSection: SurveyEditorTopBarSection.Form,
  onRequestDiscard: () -> Unit,
  header: @Composable (SurveyEditorHeaderSlots) -> Unit,
) {
  var savingTemplate by remember(formSection.formKey) { mutableStateOf(false) }
  var confirmingDeleteForm by remember(formSection.formKey) { mutableStateOf(false) }
  val formState = formSection.uiState
  val createDatasetAction = formEditorCreateDatasetAction(formState, formSection.onCreateDataset)
  val deleteAction = formSection.onDelete.takeIf { !formState.isReadOnly }

  FormEditorOverflowDialogs(
    uiState = formState,
    templateActions = formSection.templateActions,
    savingTemplate = savingTemplate,
    onDismissSaveAsTemplate = { savingTemplate = false },
    confirmingDeleteForm = confirmingDeleteForm,
    onConfirmDeleteForm = deleteAction,
    onDismissDeleteForm = { confirmingDeleteForm = false },
  )

  val formTitle =
    formState.form.title.ifBlank { stringResource(Res.string.formeditor_untitled_form) }
  val overflowDescription = stringResource(Res.string.formeditor_more_options)

  BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
    val layout =
      computeFormHeaderLayout(
        headerWidthDp = maxWidth.value,
        isReadOnly = formState.isReadOnly,
        hasMultipleLanguages = formState.supportedLanguages.size > 1,
        hasCreateDataset = createDatasetAction != null,
        hasUnpublishedChanges = uiState.hasUnpublishedChanges,
        canReopen = uiState.isReadOnly && uiState.survey.canManageSurvey,
        hasIssues = uiState.issueCount > 0,
      )
    header(
      SurveyEditorHeaderSlots(
        context = {
          SurveyItemHeaderContext(
            uiState = uiState,
            actions = actions,
            itemIcon = Icons.Outlined.Description,
            itemTitle = formTitle,
          )
        },
        actions = {
          ConsolidatedFormHeaderActions(
            uiState = uiState,
            actions = actions,
            formSection = formSection,
            createDatasetAction = createDatasetAction,
            layout = layout,
            onRequestDiscard = onRequestDiscard,
          )
        },
        overflowActions = { dismiss ->
          FormEditorOverflowMenuItems(
            uiState = formState,
            selectionActions = formSection.selectionActions,
            onDismiss = dismiss,
            onSaveAsTemplate = { savingTemplate = true },
            onCreateDataset = createDatasetAction,
            onRequestDelete = deleteAction?.let { { confirmingDeleteForm = true } },
            onStartPreview = formSection.previewActions::startPreview,
            showPreviewItem = !layout.showPreviewButton,
            showFormSettingsItem = !layout.showFormSettingsButton,
            showCreateDatasetItem = !layout.showCreateDatasetButton && createDatasetAction != null,
          )
        },
        overflowContentDescription = overflowDescription,
        compactSpacing = true,
      )
    )
  }
}

@Composable
private fun ConsolidatedDatasetHeader(
  uiState: SurveyEditorUiState,
  actions: SurveyLifecycleActions,
  datasetSection: SurveyEditorTopBarSection.Dataset,
  onRequestDiscard: () -> Unit,
  header: @Composable (SurveyEditorHeaderSlots) -> Unit,
) {
  val dataset = datasetSection.dataset
  var confirmDeleteDataset by remember(dataset.key) { mutableStateOf(false) }

  if (confirmDeleteDataset) {
    ConfirmDeleteDatasetDialog(
      dataset = dataset,
      onConfirm = {
        confirmDeleteDataset = false
        datasetSection.onDelete()
      },
      onDismiss = { confirmDeleteDataset = false },
    )
  }

  val itemIcon =
    if (dataset.kind == DatasetKind.MAP_LAYER) Icons.Outlined.Layers
    else Icons.AutoMirrored.Outlined.List
  val itemTitle = dataset.displayLabel(Res.string.surveyeditor_dataset_untitled)
  val overflowDescription =
    stringResource(
      Res.string.surveyeditor_dataset_more_options,
      dataset.displayLabel(dataset.kind.singularRes),
    )

  BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
    val showStatus = uiState.issueCount > 0 || uiState.hasUnpublishedChanges || maxWidth >= 900.dp
    header(
      SurveyEditorHeaderSlots(
        context = {
          SurveyItemHeaderContext(
            uiState = uiState,
            actions = actions,
            itemIcon = itemIcon,
            itemTitle = itemTitle,
          )
        },
        actions = {
          ConsolidatedDatasetHeaderActions(
            uiState = uiState,
            actions = actions,
            datasetSection = datasetSection,
            showStatus = showStatus,
            onRequestDiscard = onRequestDiscard,
          )
        },
        overflowActions =
          if (!uiState.isReadOnly) {
            { dismiss ->
              DatasetOverflowMenuItems(
                dataset = dataset,
                onRequestDelete = { confirmDeleteDataset = true },
                onDismiss = dismiss,
              )
            }
          } else {
            null
          },
        overflowContentDescription = overflowDescription,
        compactSpacing = true,
      )
    )
  }
}

/**
 * Stacked two-line context for a Form, Map layer, or Data table inside the Survey editor: smaller
 * survey title + compact lifecycle status pill on top, and the section icon + primary item title
 * below, hiding the redundant "Survey editor" label and organization name.
 */
@Composable
private fun SurveyItemHeaderContext(
  uiState: SurveyEditorUiState,
  actions: SurveyLifecycleActions,
  itemIcon: ImageVector,
  itemTitle: String,
) {
  val surveyTitle =
    uiState.details.title.ifBlank { stringResource(Res.string.surveyeditor_untitled_survey) }
  Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = surveyTitle,
        style = MaterialTheme.typography.labelSmall.copy(lineHeight = 14.sp),
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f, fill = false),
      )
      SurveyStatusBadgeMenu(
        lifecycleState = uiState.survey.lifecycleState,
        canManageSurvey = uiState.survey.canManageSurvey,
        hasUnpublishedChanges = uiState.hasUnpublishedChanges,
        onSelectState = actions::setLifecycleState,
        compact = true,
      )
    }
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = itemIcon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = itemTitle,
        style = MaterialTheme.typography.titleMedium.copy(lineHeight = 20.sp),
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f, fill = false),
      )
    }
  }
}

@Composable
private fun ConsolidatedFormHeaderActions(
  uiState: SurveyEditorUiState,
  actions: SurveyLifecycleActions,
  formSection: SurveyEditorTopBarSection.Form,
  createDatasetAction: (() -> Unit)?,
  layout: FormHeaderLayout,
  onRequestDiscard: () -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    FormEditorHeaderControls(
      uiState = formSection.uiState,
      selectionActions = formSection.selectionActions,
      undoRedoActions = formSection.undoRedoActions,
      previewActions = formSection.previewActions,
      onCreateDataset = createDatasetAction,
      showCreateDatasetButton = layout.showCreateDatasetButton,
      showPreviewButton = layout.showPreviewButton,
      showFormSettingsButton = layout.showFormSettingsButton,
      dense = true,
    )
    VerticalDivider(
      modifier = Modifier.height(24.dp),
      color = MaterialTheme.colorScheme.outlineVariant,
    )
    SurveyFloatingStatusAndActions(
      uiState = uiState,
      actions = actions,
      showStatus = layout.showFloatingStatus,
      onRequestDiscard = onRequestDiscard,
    )
  }
}

@Composable
private fun ConsolidatedDatasetHeaderActions(
  uiState: SurveyEditorUiState,
  actions: SurveyLifecycleActions,
  datasetSection: SurveyEditorTopBarSection.Dataset,
  showStatus: Boolean,
  onRequestDiscard: () -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (datasetSection.issueCount > 0 || !uiState.isReadOnly) {
      if (datasetSection.issueCount > 0) {
        DatasetHeaderIssuesBadge(issueCount = datasetSection.issueCount)
      }
      if (!uiState.isReadOnly) {
        DatasetUndoRedoButtons(
          canUndo = datasetSection.canUndo,
          canRedo = datasetSection.canRedo,
          onUndo = datasetSection.onUndo,
          onRedo = datasetSection.onRedo,
          dense = true,
        )
      }
      VerticalDivider(
        modifier = Modifier.height(24.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
      )
    }
    SurveyFloatingStatusAndActions(
      uiState = uiState,
      actions = actions,
      showStatus = showStatus,
      onRequestDiscard = onRequestDiscard,
    )
  }
}

@Composable
private fun SurveyFloatingStatusAndActions(
  uiState: SurveyEditorUiState,
  actions: SurveyLifecycleActions,
  showStatus: Boolean,
  onRequestDiscard: () -> Unit,
) {
  if (showStatus) {
    SurveyEditorStatusText(
      uiState = uiState,
      issueCount = uiState.issueCount,
      hasChanges = uiState.hasUnpublishedChanges,
    )
  }
  SurveyEditorHeaderActions(
    uiState = uiState,
    actions = actions,
    onRequestDiscard = onRequestDiscard,
  )
}

@Composable
private fun SurveyEditorHeaderContext(
  uiState: SurveyEditorUiState,
  actions: SurveyLifecycleActions,
) {
  val hasChanges = uiState.hasUnpublishedChanges
  val issueCount = uiState.issueCount
  WebHeaderContext(
    title =
      uiState.details.title.ifBlank { stringResource(Res.string.surveyeditor_untitled_survey) },
    titleTrailing = {
      SurveyStatusBadgeMenu(
        lifecycleState = uiState.survey.lifecycleState,
        canManageSurvey = uiState.survey.canManageSurvey,
        hasUnpublishedChanges = hasChanges,
        onSelectState = actions::setLifecycleState,
      )
    },
  ) {
    WebHeaderSupportingText(
      stringResource(Res.string.surveyeditor_header_survey_editor),
      color = MaterialTheme.colorScheme.primary,
    )
    WebHeaderSupportingText("·")
    uiState.organization(uiState.details.organizationId)?.let { organization ->
      WebHeaderSupportingText(organization.name)
      WebHeaderSupportingText("·")
    }
    SurveyEditorStatusText(uiState = uiState, issueCount = issueCount, hasChanges = hasChanges)
  }
}

@Composable
private fun SurveyEditorStatusText(
  uiState: SurveyEditorUiState,
  issueCount: Int,
  hasChanges: Boolean,
) {
  when {
    uiState.isReadOnly ->
      WebHeaderSupportingText(stringResource(uiState.survey.lifecycleState.labelRes))
    issueCount > 0 ->
      WebHeaderSupportingText(
        pluralStringResource(
          if (uiState.isDraft) Res.plurals.surveyeditor_header_fix_issues_to_save
          else Res.plurals.surveyeditor_header_fix_issues_to_publish,
          issueCount,
          issueCount,
        ),
        color = MaterialTheme.colorScheme.error,
      )
    hasChanges ->
      WebHeaderSupportingText(
        if (uiState.isDraft) stringResource(Res.string.surveyeditor_header_unsaved_changes)
        else stringResource(Res.string.surveyeditor_header_unpublished_changes)
      )
    else ->
      WebHeaderSupportingText(
        if (uiState.isDraft) stringResource(Res.string.surveyeditor_header_draft_saved)
        else stringResource(Res.string.surveyeditor_header_all_changes_published)
      )
  }
}

@Composable
private fun SurveyEditorHeaderActions(
  uiState: SurveyEditorUiState,
  actions: SurveyLifecycleActions,
  onRequestDiscard: () -> Unit,
) {
  val buttonModifier = Modifier.height(36.dp)
  val labelStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
  val buttonPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
  if (uiState.isReadOnly && uiState.survey.canManageSurvey) {
    OutlinedButton(
      onClick = { actions.setLifecycleState(SurveyLifecycleState.PUBLISHED) },
      modifier = buttonModifier,
      contentPadding = buttonPadding,
    ) {
      Text(
        stringResource(Res.string.surveyeditor_lifecycle_reopen),
        style = labelStyle,
        softWrap = false,
      )
    }
  }
  if (!uiState.hasUnpublishedChanges) {
    OutlinedButton(
      onClick = actions::close,
      modifier = buttonModifier,
      contentPadding = buttonPadding,
    ) {
      Text(stringResource(Res.string.surveyeditor_close), style = labelStyle, softWrap = false)
    }
    return
  }
  TextButton(
    onClick = onRequestDiscard,
    enabled = !uiState.session.isSaving,
    modifier = buttonModifier,
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
  ) {
    Text(
      stringResource(Res.string.surveyeditor_header_discard),
      style = labelStyle,
      softWrap = false,
    )
  }
  val canSaveOrPublish =
    if (uiState.isDraft) !uiState.isReadOnly && uiState.issueCount == 0 && !uiState.session.isSaving
    else uiState.canPublish && !uiState.session.isSaving
  Button(
    onClick = actions::publish,
    enabled = canSaveOrPublish,
    modifier = buttonModifier,
    contentPadding = buttonPadding,
  ) {
    if (uiState.session.isSaving) {
      CircularProgressIndicator(
        modifier = Modifier.size(16.dp),
        strokeWidth = 2.dp,
        color = MaterialTheme.colorScheme.onPrimary,
      )
      Spacer(Modifier.width(8.dp))
    }
    Text(stringResource(uiState.saveActionLabel), style = labelStyle, softWrap = false)
  }
}

@Composable
private fun ConfirmDiscardDialog(
  isDraft: Boolean,
  onDiscard: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        if (isDraft) stringResource(Res.string.surveyeditor_header_discard_unsaved_title)
        else stringResource(Res.string.surveyeditor_header_discard_unpublished_title)
      )
    },
    text = {
      Text(
        if (isDraft) stringResource(Res.string.surveyeditor_header_discard_unsaved_message)
        else stringResource(Res.string.surveyeditor_header_discard_unpublished_message)
      )
    },
    confirmButton = {
      TextButton(onClick = onDiscard) {
        Text(stringResource(Res.string.surveyeditor_header_discard))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(Res.string.surveyeditor_header_keep_editing))
      }
    },
  )
}

@Composable
private fun WorkingCopyPromptDialog(
  isDraft: Boolean,
  onContinue: () -> Unit,
  onDiscard: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onContinue,
    title = { Text(stringResource(Res.string.surveyeditor_working_copy_prompt_title)) },
    text = {
      Text(
        if (isDraft) stringResource(Res.string.surveyeditor_working_copy_prompt_draft_message)
        else stringResource(Res.string.surveyeditor_working_copy_prompt_published_message)
      )
    },
    confirmButton = {
      TextButton(onClick = onContinue) {
        Text(stringResource(Res.string.surveyeditor_working_copy_continue))
      }
    },
    dismissButton = {
      TextButton(onClick = onDiscard) {
        Text(stringResource(Res.string.surveyeditor_working_copy_discard))
      }
    },
  )
}

/** Banner shown while the survey is closed or archived, with Reopen for people who manage it. */
@Composable
internal fun ReadOnlyBanner(
  message: String,
  uiState: SurveyEditorSurveyState,
  actions: SurveyLifecycleActions,
) {
  Surface(
    color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(20.dp))
      Text(message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
      if (uiState.canManageSurvey) {
        TextButton(onClick = { actions.setLifecycleState(SurveyLifecycleState.PUBLISHED) }) {
          Text(stringResource(Res.string.surveyeditor_lifecycle_reopen))
        }
      }
    }
  }
}
