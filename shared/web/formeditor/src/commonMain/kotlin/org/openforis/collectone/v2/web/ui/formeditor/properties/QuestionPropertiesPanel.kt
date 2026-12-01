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
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.editor.SaveToMode
import org.openforis.collectone.v2.app.domain.validation.FormEditorValidator
import org.openforis.collectone.v2.app.domain.validation.ValidationRules
import org.openforis.collectone.v2.app.ui.common.displayMessage
import org.openforis.collectone.v2.app.ui.text.labelRes
import org.openforis.collectone.v2.core.forms.ui.appMonospaceFontFamily
import org.openforis.collectone.v2.core.forms.ui.controls.DropdownMenuItem
import org.openforis.collectone.v2.core.forms.ui.controls.ElevatedCard
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.core.forms.ui.controls.clickable
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_advanced
import org.openforis.collectone.v2.web.resources.formeditor_advanced_has_errors
import org.openforis.collectone.v2.web.resources.formeditor_collapse_advanced
import org.openforis.collectone.v2.web.resources.formeditor_delete
import org.openforis.collectone.v2.web.resources.formeditor_delete_question
import org.openforis.collectone.v2.web.resources.formeditor_duplicate
import org.openforis.collectone.v2.web.resources.formeditor_duplicate_branch
import org.openforis.collectone.v2.web.resources.formeditor_expand_advanced
import org.openforis.collectone.v2.web.resources.formeditor_hint_in_language_optional
import org.openforis.collectone.v2.web.resources.formeditor_hint_optional
import org.openforis.collectone.v2.web.resources.formeditor_name
import org.openforis.collectone.v2.web.resources.formeditor_name_supporting_text
import org.openforis.collectone.v2.web.resources.formeditor_next
import org.openforis.collectone.v2.web.resources.formeditor_previous
import org.openforis.collectone.v2.web.resources.formeditor_question_options
import org.openforis.collectone.v2.web.resources.formeditor_question_position
import org.openforis.collectone.v2.web.resources.formeditor_question_type
import org.openforis.collectone.v2.web.ui.common.DropdownSelector
import org.openforis.collectone.v2.web.ui.common.SectionLabel
import org.openforis.collectone.v2.web.ui.formeditor.ChoiceActions
import org.openforis.collectone.v2.web.ui.formeditor.ConceptLinkActions
import org.openforis.collectone.v2.web.ui.formeditor.FormConceptLinkUiState
import org.openforis.collectone.v2.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.v2.web.ui.formeditor.FormSelectionActions
import org.openforis.collectone.v2.web.ui.formeditor.FormSettingsActions
import org.openforis.collectone.v2.web.ui.formeditor.QuestionActions
import org.openforis.collectone.v2.web.ui.formeditor.SaveToActions
import org.openforis.collectone.v2.web.ui.formeditor.SectionActions
import org.openforis.collectone.v2.web.ui.formeditor.StatusRuleActions
import org.openforis.collectone.v2.web.ui.formeditor.activeLanguage
import org.openforis.collectone.v2.web.ui.formeditor.choices.ChoicesEditor
import org.openforis.collectone.v2.web.ui.formeditor.concepts.ConceptLabelField
import org.openforis.collectone.v2.web.ui.formeditor.concepts.ConceptLinkChip
import org.openforis.collectone.v2.web.ui.formeditor.concepts.ConceptWarnings
import org.openforis.collectone.v2.web.ui.formeditor.concepts.DeleteQuestionDialog
import org.openforis.collectone.v2.web.ui.formeditor.concepts.LinkToStandardFieldButton
import org.openforis.collectone.v2.web.ui.formeditor.defaultLanguage
import org.openforis.collectone.v2.web.ui.formeditor.form
import org.openforis.collectone.v2.web.ui.formeditor.languageDisplayName
import org.openforis.collectone.v2.web.ui.formeditor.questionTypeIcon
import org.openforis.collectone.v2.web.ui.formeditor.text

// ---------------------------------------------------------------------------------------------
// Properties panel
// ---------------------------------------------------------------------------------------------

/** Properties of the selected question, or of the Form itself when no question is selected. */
@Composable
internal fun QuestionPropertiesPanel(
  uiState: FormEditorUiState,
  conceptLinkUiState: FormConceptLinkUiState,
  selectionActions: FormSelectionActions,
  settingsActions: FormSettingsActions,
  questionActions: QuestionActions,
  sectionActions: SectionActions,
  choiceActions: ChoiceActions,
  saveToActions: SaveToActions,
  statusRuleActions: StatusRuleActions,
  conceptLinkActions: ConceptLinkActions,
  onSaveToModeChange: (SaveToMode) -> Unit,
  onOpenDataset: ((String) -> Unit)?,
  onCreateDataset: (() -> Unit)? = null,
  onUnlinkDataset: ((String) -> Unit)? = null,
  onCreateFormForDataset: ((String) -> Unit)? = null,
  onOpenForm: ((String) -> Unit)? = null,
  onCreateChoiceDataset: ((kind: DatasetKind, questionKey: String) -> Unit)? = null,
  templateDetails: (@Composable () -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  ElevatedCard(
    modifier = modifier,
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    val question = uiState.selectedQuestion
    val selectedSection = uiState.selectedSection
    if (question == null) {
      if (selectedSection != null) {
        SectionProperties(
          uiState = uiState,
          actions = sectionActions,
          section = selectedSection,
        )
        return@ElevatedCard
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
        templateDetails = templateDetails,
      )
      return@ElevatedCard
    }
    key(question.key) {
      QuestionProperties(
        uiState = uiState,
        conceptLinkUiState = conceptLinkUiState,
        selectionActions = selectionActions,
        questionActions = questionActions,
        sectionActions = sectionActions,
        choiceActions = choiceActions,
        conceptLinkActions = conceptLinkActions,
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
  conceptLinkUiState: FormConceptLinkUiState,
  selectionActions: FormSelectionActions,
  questionActions: QuestionActions,
  sectionActions: SectionActions,
  choiceActions: ChoiceActions,
  conceptLinkActions: ConceptLinkActions,
  question: EditorQuestion,
  onOpenDataset: ((String) -> Unit)? = null,
  onCreateFormForDataset: ((String) -> Unit)? = null,
  onOpenForm: ((String) -> Unit)? = null,
  onCreateChoiceDataset: ((kind: DatasetKind, questionKey: String) -> Unit)? = null,
) {
  val form = uiState.form
  val index = uiState.selectedIndex
  val key = question.key
  val issues = uiState.issuesFor(key)
  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    var menuExpanded by remember { mutableStateOf(false) }
    var confirmingDelete by remember { mutableStateOf(false) }
    if (confirmingDelete) {
      DeleteQuestionDialog(
        warning = uiState.deleteWarningFor(question),
        onConfirm = {
          confirmingDelete = false
          questionActions.deleteQuestion(key)
        },
        onDismiss = { confirmingDelete = false },
      )
    }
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
        Box {
          IconButton(onClick = { menuExpanded = true }) {
            Icon(
              Icons.Outlined.MoreVert,
              contentDescription = stringResource(Res.string.formeditor_question_options),
            )
          }
          val hasDependents =
            form.questions.any {
              it.relevance?.sourceQuestionKey == key || it.parentQuestionKey == key
            }
          DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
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
                menuExpanded = false
                questionActions.duplicateQuestion(key)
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
                  menuExpanded = false
                  questionActions.duplicateQuestionBranch(key)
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
                menuExpanded = false
                confirmingDelete = true
              },
            )
          }
        }
      }
    }

    if (issues.isNotEmpty()) {
      Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(10.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          issues.forEach {
            Text("• ${it.displayMessage()}", style = MaterialTheme.typography.bodySmall)
          }
        }
      }
    }
    ConceptWarnings(uiState.warningsFor(key))

    DropdownSelector(
      label = stringResource(Res.string.formeditor_question_type),
      selectedText = stringResource(question.type.labelRes),
      options = EditorQuestionType.entries,
      optionText = { stringResource(it.labelRes) },
      optionIcon = { questionTypeIcon(it) },
      optionEnabled = uiState::isQuestionTypeAvailable,
      selectedIcon = questionTypeIcon(question.type),
      enabled = !uiState.isReadOnly,
      onSelect = { questionActions.changeType(key, it) },
    )

    if (form.sections.isNotEmpty()) {
      QuestionSectionSelector(uiState, sectionActions, question)
    }

    if (question.type.isGeometry) {
      GeometryCaptureSelector(uiState, questionActions, question)
    }
    if (question.type.isMedia) {
      MediaSourceSelector(uiState, questionActions, question)
    }

    ConceptLabelField(uiState, conceptLinkUiState, questionActions, conceptLinkActions, question)
    ConceptLinkChip(uiState, conceptLinkActions, question)
    val activeLang = uiState.activeLanguage
    val defaultLang = uiState.defaultLanguage
    val isDefaultLang = uiState.isDefaultLanguageSelected
    val activeLangName = languageDisplayName(activeLang)
    OutlinedTextField(
      value = question.hintIn(activeLang, defaultLang),
      onValueChange = { v -> questionActions.updateQuestionHint(key, v) },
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

    RequiredEditor(uiState, questionActions, question)

    if (question.type.hasChoices) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      ChoicesEditor(
        uiState = uiState,
        choiceActions = choiceActions,
        questionActions = questionActions,
        conceptLinkActions = conceptLinkActions,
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
    AdvancedSection(uiState, selectionActions, questionActions, conceptLinkActions, question)

    if (!uiState.isReadOnly) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      OutlinedButton(
        onClick = { confirmingDelete = true },
        colors =
          ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(
          Icons.Outlined.Delete,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(stringResource(Res.string.formeditor_delete_question))
      }
    }
  }
}

/**
 * Collapsible section for settings most form authors don't need: the data column name and
 * validation rules. Collapsed by default; expands automatically when it contains an error.
 */
@Composable
private fun AdvancedSection(
  uiState: FormEditorUiState,
  selectionActions: FormSelectionActions,
  questionActions: QuestionActions,
  conceptLinkActions: ConceptLinkActions,
  question: EditorQuestion,
) {
  val key = question.key
  val nameInvalid = !FormEditorValidator.isValidName(question.name)
  val hasError = nameInvalid || ValidationRules.issues(question, uiState.form).isNotEmpty()
  // Open/closed lives in the editor state so it persists across question selection.
  val expanded = uiState.isAdvancedExpanded
  LaunchedEffect(key, hasError) { if (hasError) selectionActions.setAdvancedExpanded(true) }
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .clip(MaterialTheme.shapes.small)
          .clickable { selectionActions.setAdvancedExpanded(!expanded) }
          .padding(vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      SectionLabel(stringResource(Res.string.formeditor_advanced))
      if (hasError) {
        Icon(
          Icons.Outlined.Warning,
          contentDescription = stringResource(Res.string.formeditor_advanced_has_errors),
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(16.dp),
        )
      }
      Spacer(Modifier.weight(1f))
      Icon(
        if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
        contentDescription =
          if (expanded) stringResource(Res.string.formeditor_collapse_advanced)
          else stringResource(Res.string.formeditor_expand_advanced),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    if (expanded) {
      LinkToStandardFieldButton(conceptLinkActions, question, enabled = !uiState.isReadOnly)
      OutlinedTextField(
        value = question.name,
        onValueChange = { v -> questionActions.updateQuestion(key) { it.copy(name = v.trim()) } },
        enabled = !uiState.isReadOnly,
        label = { Text(stringResource(Res.string.formeditor_name)) },
        singleLine = true,
        isError = !uiState.isReadOnly && nameInvalid,
        supportingText = { Text(stringResource(Res.string.formeditor_name_supporting_text)) },
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = appMonospaceFontFamily()),
        modifier = Modifier.fillMaxWidth(),
      )
      if (question.type.isNumeric) {
        DecimalPlacesSelector(questionActions, question, enabled = !uiState.isReadOnly)
      }
      ValidationEditor(uiState, questionActions, question)
    }
  }
}
