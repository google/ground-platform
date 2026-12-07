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

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.DomainMessage
import org.openforis.collectone.app.domain.model.editor.EditorIssueMessage
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.validation.FormEditorValidator
import org.openforis.collectone.app.domain.validation.rules.ValidationRules
import org.openforis.collectone.app.ui.common.displayMessage
import org.openforis.collectone.core.forms.ui.appMonospaceFontFamily
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_name
import org.openforis.collectone.web.resources.formeditor_name_supporting_text
import org.openforis.collectone.web.ui.formeditor.ConceptLinkActions
import org.openforis.collectone.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.web.ui.formeditor.FormSelectionActions
import org.openforis.collectone.web.ui.formeditor.QuestionActions
import org.openforis.collectone.web.ui.formeditor.concepts.LinkToStandardFieldButton
import org.openforis.collectone.web.ui.formeditor.form

// ---------------------------------------------------------------------------------------------
// Properties panel
// ---------------------------------------------------------------------------------------------

/**
 * Collapsible section for settings most form authors don't need: the data column name and
 * validation rules. Collapsed by default; expands automatically when it contains an error.
 */
@Composable
internal fun AdvancedSection(
  uiState: FormEditorUiState,
  selectionActions: FormSelectionActions,
  questionActions: QuestionActions,
  conceptLinkActions: ConceptLinkActions,
  question: EditorQuestion,
) {
  val key = question.key
  // The name's design errors (missing, invalid, or used twice), shown on the field itself.
  val nameIssue = uiState.issuesFor(key).firstOrNull { it.message.isNameIssue }
  val nameInvalid = !FormEditorValidator.isValidName(question.name) || nameIssue != null
  val hasError = nameInvalid || ValidationRules.issues(question, uiState.form).isNotEmpty()
  // Open/closed lives in the editor state so it persists across question selection.
  val expanded = uiState.isAdvancedExpanded
  LaunchedEffect(key, hasError) { if (hasError) selectionActions.setAdvancedExpanded(true) }
  AdvancedExpando(
    expanded = expanded,
    onToggle = { selectionActions.setAdvancedExpanded(!expanded) },
    hasError = hasError,
  ) {
    LinkToStandardFieldButton(conceptLinkActions, question, enabled = !uiState.isReadOnly)
    OutlinedTextField(
      value = question.name,
      onValueChange = { v -> questionActions.updateQuestion(key) { it.copy(name = v.trim()) } },
      enabled = !uiState.isReadOnly,
      label = { Text(stringResource(Res.string.formeditor_name)) },
      singleLine = true,
      isError = !uiState.isReadOnly && nameInvalid,
      supportingText = {
        Text(
          nameIssue?.takeIf { !uiState.isReadOnly }?.displayMessage()
            ?: stringResource(Res.string.formeditor_name_supporting_text)
        )
      },
      textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = appMonospaceFontFamily()),
      modifier = Modifier.fillMaxWidth(),
    )
    if (question.type.isNumeric) {
      DecimalPlacesSelector(questionActions, question, enabled = !uiState.isReadOnly)
    }
    ValidationEditor(uiState, questionActions, question)
  }
}

private val NAME_ISSUES =
  setOf(
    EditorIssueMessage.NAME_REQUIRED,
    EditorIssueMessage.NAME_INVALID,
    EditorIssueMessage.NAME_DUPLICATE,
  )

private val DomainMessage.isNameIssue: Boolean
  get() = (this as? DomainMessage.Text)?.key in NAME_ISSUES
