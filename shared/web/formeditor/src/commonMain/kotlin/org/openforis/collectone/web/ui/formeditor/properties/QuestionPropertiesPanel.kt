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
package org.openforis.collectone.web.ui.formeditor.properties

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.SaveToMode
import org.openforis.collectone.app.domain.model.hasGeometry
import org.openforis.collectone.app.ui.common.displayMessage
import org.openforis.collectone.app.ui.text.labelRes
import org.openforis.collectone.ui.controls.DropdownMenuItem
import org.openforis.collectone.ui.controls.IconButton
import org.openforis.collectone.ui.controls.OutlinedButton
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.Switch
import org.openforis.collectone.ui.controls.TextButton
import org.openforis.collectone.ui.controls.toggleable
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_cancel
import org.openforis.collectone.web.resources.formeditor_delete
import org.openforis.collectone.web.resources.formeditor_delete_question
import org.openforis.collectone.web.resources.formeditor_delete_question_message
import org.openforis.collectone.web.resources.formeditor_delete_question_title
import org.openforis.collectone.web.resources.formeditor_duplicate
import org.openforis.collectone.web.resources.formeditor_duplicate_branch
import org.openforis.collectone.web.resources.formeditor_hint_in_language_optional
import org.openforis.collectone.web.resources.formeditor_hint_optional
import org.openforis.collectone.web.resources.formeditor_label
import org.openforis.collectone.web.resources.formeditor_label_in_language
import org.openforis.collectone.web.resources.formeditor_next
import org.openforis.collectone.web.resources.formeditor_note_text
import org.openforis.collectone.web.resources.formeditor_note_text_in_language
import org.openforis.collectone.web.resources.formeditor_previous
import org.openforis.collectone.web.resources.formeditor_question_options
import org.openforis.collectone.web.resources.formeditor_question_position
import org.openforis.collectone.web.resources.formeditor_question_type
import org.openforis.collectone.web.resources.formeditor_use_as_map_feature_label
import org.openforis.collectone.web.resources.formeditor_use_as_map_feature_label_description
import org.openforis.collectone.web.ui.common.DropdownSelector
import org.openforis.collectone.web.ui.formeditor.ChoiceActions
import org.openforis.collectone.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.web.ui.formeditor.FormSelectionActions
import org.openforis.collectone.web.ui.formeditor.FormSettingsActions
import org.openforis.collectone.web.ui.formeditor.QuestionActions
import org.openforis.collectone.web.ui.formeditor.SaveToActions
import org.openforis.collectone.web.ui.formeditor.SectionActions
import org.openforis.collectone.web.ui.formeditor.StatusRuleActions
import org.openforis.collectone.web.ui.formeditor.activeLanguage
import org.openforis.collectone.web.ui.formeditor.choices.ChoicesEditor
import org.openforis.collectone.web.ui.formeditor.defaultLanguage
import org.openforis.collectone.web.ui.formeditor.form
import org.openforis.collectone.web.ui.formeditor.languageDisplayName
import org.openforis.collectone.web.ui.formeditor.questionTypeIcon
import org.openforis.collectone.web.ui.formeditor.text

// ---------------------------------------------------------------------------------------------
// Properties panel
// ---------------------------------------------------------------------------------------------

/** Properties of the selected question, or of the Form itself when no question is selected. */
@Composable
internal fun QuestionPropertiesPanel(
  uiState: FormEditorUiState,
  selectionActions: FormSelectionActions,
  settingsActions: FormSettingsActions,
  questionActions: QuestionActions,
  sectionActions: SectionActions,
  choiceActions: ChoiceActions,
  saveToActions: SaveToActions,
  statusRuleActions: StatusRuleActions,
  onSaveToModeChange: (SaveToMode) -> Unit,
  onOpenDataset: ((String) -> Unit)?,
  onCreateDataset: (() -> Unit)? = null,
  onUnlinkDataset: ((String) -> Unit)? = null,
  onCreateFormForDataset: ((String) -> Unit)? = null,
  onOpenForm: ((String) -> Unit)? = null,
  onCreateChoiceDataset: ((kind: DatasetKind, questionKey: String) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  // The content sits directly in the side panel, on the panel's own surface: no card around it.
  Column(modifier = modifier.background(MaterialTheme.colorScheme.surface)) {
    val question = uiState.selectedQuestion
    val selectedSection = uiState.selectedSection
    if (question == null) {
      if (selectedSection != null) {
        SectionProperties(
          uiState = uiState,
          actions = sectionActions,
          section = selectedSection,
        )
        return@Column
      }
      FormProperties(
        uiState = uiState,
        settingsActions = settingsActions,
        saveToActions = saveToActions,
        statusRuleActions = statusRuleActions,
        onSaveToModeChange = onSaveToModeChange,
        onOpenDataset = onOpenDataset,
        onCreateDataset = onCreateDataset,
        onUnlinkDataset = onUnlinkDataset,
      )
      return@Column
    }
    key(question.key) {
      QuestionProperties(
        uiState = uiState,
        selectionActions = selectionActions,
        questionActions = questionActions,
        sectionActions = sectionActions,
        choiceActions = choiceActions,
        question = question,
        onOpenDataset = onOpenDataset,
        onCreateFormForDataset = onCreateFormForDataset,
        onOpenForm = onOpenForm,
        onCreateChoiceDataset = onCreateChoiceDataset,
      )
    }
  }
}

@Composable
private fun QuestionProperties(
  uiState: FormEditorUiState,
  selectionActions: FormSelectionActions,
  questionActions: QuestionActions,
  sectionActions: SectionActions,
  choiceActions: ChoiceActions,
  question: EditorQuestion,
  onOpenDataset: ((String) -> Unit)? = null,
  onCreateFormForDataset: ((String) -> Unit)? = null,
  onOpenForm: ((String) -> Unit)? = null,
  onCreateChoiceDataset: ((kind: DatasetKind, questionKey: String) -> Unit)? = null,
) {
  val index = uiState.selectedIndex
  val key = question.key
  val issues = uiState.issuesFor(key)
  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    var confirmingDelete by remember { mutableStateOf(false) }
    if (confirmingDelete) {
      DeleteQuestionDialog(
        onConfirm = {
          confirmingDelete = false
          questionActions.deleteQuestion(key)
        },
        onDismiss = { confirmingDelete = false },
      )
    }
    QuestionPropertiesHeader(
      uiState = uiState,
      index = index,
      questionKey = key,
      selectionActions = selectionActions,
      questionActions = questionActions,
      onRequestDelete = { confirmingDelete = true },
    )

    if (issues.isNotEmpty()) {
      QuestionIssuesCard(issues)
    }

    QuestionTypeAndContextSelectors(
      uiState = uiState,
      questionActions = questionActions,
      sectionActions = sectionActions,
      question = question,
    )

    QuestionLabelField(uiState = uiState, question = question, questionActions = questionActions)
    QuestionHintField(uiState = uiState, question = question, questionActions = questionActions)

    RequiredEditor(uiState, questionActions, question)

    val isLinkedToMapLayer =
      uiState.saveTarget?.isMapLayer == true ||
        uiState.datasets.any { it.isLinkedToThisForm && it.isMapLayer } ||
        (uiState.datasets.isEmpty() && uiState.form.hasGeometry)
    if (question.type.canLabelMapFeature && isLinkedToMapLayer) {
      MapFeatureLabelToggle(uiState, questionActions, question)
    }

    if (question.type.hasChoices) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      ChoicesEditor(
        uiState = uiState,
        choiceActions = choiceActions,
        questionActions = questionActions,
        question = question,
        onOpenDataset = onOpenDataset,
        onCreateFormForDataset = onCreateFormForDataset,
        onOpenForm = onOpenForm,
        onCreateChoiceDataset = onCreateChoiceDataset,
      )
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    DisplayLogicEditor(uiState, questionActions, selectionActions, question)

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    AdvancedSection(uiState, selectionActions, questionActions, question)

    if (!uiState.isReadOnly) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      DeleteQuestionButton(onClick = { confirmingDelete = true })
    }
  }
}

@Composable
private fun DeleteQuestionButton(onClick: () -> Unit) {
  OutlinedButton(
    onClick = onClick,
    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Text(stringResource(Res.string.formeditor_delete_question))
  }
}

@Composable
private fun MapFeatureLabelToggle(
  uiState: FormEditorUiState,
  actions: QuestionActions,
  question: EditorQuestion,
) {
  val enabled = !uiState.isReadOnly
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .toggleable(
          value = question.useAsLabel,
          enabled = enabled,
          role = Role.Switch,
          onValueChange = { actions.setUseAsLabel(question.key, it) },
        )
        .padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = stringResource(Res.string.formeditor_use_as_map_feature_label),
        style = MaterialTheme.typography.bodyLarge,
      )
      Text(
        text = stringResource(Res.string.formeditor_use_as_map_feature_label_description),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(checked = question.useAsLabel, onCheckedChange = null, enabled = enabled)
  }
}

@Composable
private fun QuestionTypeAndContextSelectors(
  uiState: FormEditorUiState,
  questionActions: QuestionActions,
  sectionActions: SectionActions,
  question: EditorQuestion,
) {
  DropdownSelector(
    label = stringResource(Res.string.formeditor_question_type),
    selectedText = stringResource(question.type.labelRes),
    options = EditorQuestionType.entries,
    optionText = { stringResource(it.labelRes) },
    optionIcon = { questionTypeIcon(it) },
    selectedIcon = questionTypeIcon(question.type),
    enabled = !uiState.isReadOnly,
    onSelect = { questionActions.changeType(question.key, it) },
  )

  if (uiState.form.sections.isNotEmpty()) {
    QuestionSectionSelector(uiState, sectionActions, question)
  }
  if (question.type.isGeometry) {
    GeometryCaptureSelector(uiState, questionActions, question)
  }
  if (question.type.isMedia) {
    MediaSourceSelector(uiState, questionActions, question)
  }
}

@Composable
private fun QuestionPropertiesHeader(
  uiState: FormEditorUiState,
  index: Int,
  questionKey: String,
  selectionActions: FormSelectionActions,
  questionActions: QuestionActions,
  onRequestDelete: () -> Unit,
) {
  val form = uiState.form
  var menuExpanded by remember { mutableStateOf(false) }
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text =
        stringResource(Res.string.formeditor_question_position, index + 1, form.questions.size),
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
    )
    Spacer(Modifier.weight(1f))
    TextButton(
      onClick = { selectionActions.select(form.questions.getOrNull(index - 1)?.key) },
      enabled = index > 0,
    ) {
      Icon(
        Icons.AutoMirrored.Outlined.ArrowBack,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(4.dp))
      Text(stringResource(Res.string.formeditor_previous))
    }
    TextButton(
      onClick = { selectionActions.select(form.questions.getOrNull(index + 1)?.key) },
      enabled = index < form.questions.lastIndex,
    ) {
      Text(stringResource(Res.string.formeditor_next))
      Spacer(Modifier.width(4.dp))
      Icon(
        Icons.AutoMirrored.Outlined.ArrowForward,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
    }
    if (!uiState.isReadOnly) {
      QuestionOptionsMenu(
        expanded = menuExpanded,
        onExpandedChange = { menuExpanded = it },
        hasDependents =
          form.questions.any {
            it.relevance?.sourceQuestionKey == questionKey || it.parentQuestionKey == questionKey
          },
        onDuplicate = { questionActions.duplicateQuestion(questionKey) },
        onDuplicateBranch = { questionActions.duplicateQuestionBranch(questionKey) },
        onRequestDelete = onRequestDelete,
      )
    }
  }
}

@Composable
private fun QuestionOptionsMenu(
  expanded: Boolean,
  onExpandedChange: (Boolean) -> Unit,
  hasDependents: Boolean,
  onDuplicate: () -> Unit,
  onDuplicateBranch: () -> Unit,
  onRequestDelete: () -> Unit,
) {
  Box {
    IconButton(onClick = { onExpandedChange(true) }) {
      Icon(
        Icons.Outlined.MoreVert,
        contentDescription = stringResource(Res.string.formeditor_question_options),
      )
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
      DropdownMenuItem(
        text = { Text(stringResource(Res.string.formeditor_duplicate)) },
        leadingIcon = {
          Icon(
            Icons.Outlined.ContentCopy,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
        },
        onClick = {
          onExpandedChange(false)
          onDuplicate()
        },
      )
      if (hasDependents) {
        DropdownMenuItem(
          text = { Text(stringResource(Res.string.formeditor_duplicate_branch)) },
          leadingIcon = {
            Icon(
              Icons.Outlined.ContentCopy,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          },
          onClick = {
            onExpandedChange(false)
            onDuplicateBranch()
          },
        )
      }
      DropdownMenuItem(
        text = {
          Text(
            stringResource(Res.string.formeditor_delete),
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
          onExpandedChange(false)
          onRequestDelete()
        },
      )
    }
  }
}

@Composable
private fun QuestionIssuesCard(
  issues: List<org.openforis.collectone.app.domain.validation.EditorIssue>
) {
  Surface(
    color = MaterialTheme.colorScheme.errorContainer,
    contentColor = MaterialTheme.colorScheme.onErrorContainer,
    shape = MaterialTheme.shapes.small,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      issues.forEach {
        Text("• ${it.displayMessage()}", style = MaterialTheme.typography.bodySmall)
      }
    }
  }
}

@Composable
private fun QuestionHintField(
  uiState: FormEditorUiState,
  question: EditorQuestion,
  questionActions: QuestionActions,
) {
  val activeLang = uiState.activeLanguage
  val defaultLang = uiState.defaultLanguage
  val isDefaultLang = uiState.isDefaultLanguageSelected
  val activeLangName = languageDisplayName(activeLang)
  OutlinedTextField(
    value = question.hintIn(activeLang, defaultLang),
    onValueChange = { v -> questionActions.updateQuestionHint(question.key, v) },
    enabled = !uiState.isReadOnly,
    label = {
      Text(
        if (isDefaultLang) stringResource(Res.string.formeditor_hint_optional)
        else stringResource(Res.string.formeditor_hint_in_language_optional, activeLangName)
      )
    },
    placeholder =
      if (!isDefaultLang && question.hint.isNotBlank()) ({ Text(question.hint) }) else null,
    modifier = Modifier.fillMaxWidth(),
  )
}

@Composable
private fun QuestionLabelField(
  uiState: FormEditorUiState,
  question: EditorQuestion,
  questionActions: QuestionActions,
) {
  val isNote = question.type == EditorQuestionType.NOTE
  val activeLang = uiState.activeLanguage
  val defaultLang = uiState.defaultLanguage
  val isDefaultLang = uiState.isDefaultLanguageSelected
  val activeLangName = languageDisplayName(activeLang)
  val fieldLabel =
    when {
      isDefaultLang && isNote -> stringResource(Res.string.formeditor_note_text)
      isDefaultLang -> stringResource(Res.string.formeditor_label)
      isNote -> stringResource(Res.string.formeditor_note_text_in_language, activeLangName)
      else -> stringResource(Res.string.formeditor_label_in_language, activeLangName)
    }
  OutlinedTextField(
    value = question.labelIn(activeLang, defaultLang),
    onValueChange = { v -> questionActions.updateQuestionLabel(question.key, v) },
    enabled = !uiState.isReadOnly,
    label = { Text(fieldLabel) },
    placeholder = question.label.takeIf { !isDefaultLang && it.isNotBlank() }?.let { { Text(it) } },
    minLines = 2,
    modifier = Modifier.fillMaxWidth(),
  )
}

@Composable
private fun DeleteQuestionDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(Res.string.formeditor_delete_question_title)) },
    text = { Text(stringResource(Res.string.formeditor_delete_question_message)) },
    confirmButton = {
      TextButton(onClick = onConfirm) {
        Text(stringResource(Res.string.formeditor_delete), color = MaterialTheme.colorScheme.error)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(Res.string.formeditor_cancel)) }
    },
  )
}
