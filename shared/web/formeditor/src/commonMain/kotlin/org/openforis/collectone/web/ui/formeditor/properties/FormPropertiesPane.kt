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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.SaveToMode
import org.openforis.collectone.app.domain.validation.EditorIssue
import org.openforis.collectone.app.ui.common.displayMessage
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_button_label
import org.openforis.collectone.web.resources.formeditor_button_label_help
import org.openforis.collectone.web.resources.formeditor_form_no_questions_yet
import org.openforis.collectone.web.resources.formeditor_form_properties
import org.openforis.collectone.web.resources.formeditor_form_properties_counts
import org.openforis.collectone.web.resources.formeditor_form_properties_path_count
import org.openforis.collectone.web.resources.formeditor_form_properties_question_count
import org.openforis.collectone.web.resources.formeditor_form_title
import org.openforis.collectone.web.resources.formeditor_untitled_form
import org.openforis.collectone.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.web.ui.formeditor.FormSettingsActions
import org.openforis.collectone.web.ui.formeditor.SaveToActions
import org.openforis.collectone.web.ui.formeditor.StatusRuleActions
import org.openforis.collectone.web.ui.formeditor.form
import org.openforis.collectone.web.ui.formeditor.text

/** Form-level properties, shown when the Form itself (or no question) is selected. */
@Composable
internal fun FormProperties(
  uiState: FormEditorUiState,
  settingsActions: FormSettingsActions,
  saveToActions: SaveToActions,
  statusRuleActions: StatusRuleActions,
  onSaveToModeChange: (SaveToMode) -> Unit,
  onOpenDataset: ((String) -> Unit)?,
  onCreateDataset: (() -> Unit)? = null,
  onUnlinkDataset: ((String) -> Unit)? = null,
) {
  val form = uiState.form
  val formIssues = uiState.formIssues
  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    FormPropertiesHeader(form.questions.size, uiState.pathCount)
    FormTitleFields(uiState, settingsActions)
    if (form.questions.isEmpty()) {
      Text(
        text = stringResource(Res.string.formeditor_form_no_questions_yet),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    if (formIssues.isNotEmpty()) IssueList(formIssues)

    SurveySubmissionsSection(
      uiState = uiState,
      saveToActions = saveToActions,
      statusRuleActions = statusRuleActions,
      onSaveToModeChange = onSaveToModeChange,
      onOpenDataset = onOpenDataset,
      onCreateDataset = onCreateDataset,
      onUnlinkDataset = onUnlinkDataset,
    )
  }
}

private const val BUTTON_LABEL_HINT_ALPHA = 0.8f

/** The Form's title and button label. */
@Composable
private fun FormTitleFields(uiState: FormEditorUiState, settingsActions: FormSettingsActions) {
  val form = uiState.form
  val untitled = stringResource(Res.string.formeditor_untitled_form)
  OutlinedTextField(
    value = form.title,
    onValueChange = settingsActions::updateTitle,
    enabled = !uiState.isReadOnly,
    label = { Text(stringResource(Res.string.formeditor_form_title)) },
    singleLine = true,
    modifier = Modifier.fillMaxWidth(),
  )
  OutlinedTextField(
    value = form.collectDataButtonLabel,
    onValueChange = settingsActions::updateCollectDataButtonLabel,
    enabled = !uiState.isReadOnly,
    label = { Text(stringResource(Res.string.formeditor_button_label)) },
    // What the button shows while this field is empty: the title.
    placeholder = {
      Text(
        text = form.title.ifBlank { untitled },
        modifier = Modifier.alpha(if (uiState.isReadOnly) 1f else BUTTON_LABEL_HINT_ALPHA),
        fontStyle = FontStyle.Italic,
      )
    },
    supportingText = { Text(stringResource(Res.string.formeditor_button_label_help)) },
    singleLine = true,
    modifier = Modifier.fillMaxWidth(),
  )
}

@Composable
private fun FormPropertiesHeader(questionCount: Int, pathCount: Long) {
  Column {
    Text(
      text = stringResource(Res.string.formeditor_form_properties),
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
    )
    Text(
      text =
        stringResource(
          Res.string.formeditor_form_properties_counts,
          pluralStringResource(
            Res.plurals.formeditor_form_properties_question_count,
            questionCount,
            questionCount,
          ),
          pluralStringResource(
            Res.plurals.formeditor_form_properties_path_count,
            pathCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            pathCount,
          ),
        ),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/**
 * The "Advanced" section of Form settings ([AdvancedExpando]), whose expanded state is shared via
 * [AdvancedDisclosure].
 */
@Composable
internal fun AdvancedSection(
  summary: String,
  autoExpand: Boolean,
  content: @Composable () -> Unit,
) {
  AdvancedExpando(
    expanded = AdvancedDisclosure.isExpanded(autoExpand),
    onToggle = { AdvancedDisclosure.toggle(autoExpand) },
    summary = summary,
  ) {
    content()
  }
}

@Composable
private fun IssueList(issues: List<EditorIssue>) {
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
