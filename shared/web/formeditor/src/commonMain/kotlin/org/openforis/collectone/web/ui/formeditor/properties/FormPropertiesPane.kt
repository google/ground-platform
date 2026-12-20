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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.SaveToMode
import org.openforis.collectone.app.domain.model.editor.collectDataButtonLabelIn
import org.openforis.collectone.app.domain.model.editor.titleIn
import org.openforis.collectone.app.domain.validation.EditorIssue
import org.openforis.collectone.app.ui.common.displayMessage
import org.openforis.collectone.app.ui.text.pluralRes
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_availability
import org.openforis.collectone.web.resources.formeditor_button_label
import org.openforis.collectone.web.resources.formeditor_button_label_help
import org.openforis.collectone.web.resources.formeditor_button_label_in_language
import org.openforis.collectone.web.resources.formeditor_form_no_questions_yet
import org.openforis.collectone.web.resources.formeditor_form_properties
import org.openforis.collectone.web.resources.formeditor_form_properties_counts
import org.openforis.collectone.web.resources.formeditor_form_properties_path_count
import org.openforis.collectone.web.resources.formeditor_form_properties_question_count
import org.openforis.collectone.web.resources.formeditor_form_title
import org.openforis.collectone.web.resources.formeditor_form_title_in_language
import org.openforis.collectone.web.resources.formeditor_template_adds_data_table
import org.openforis.collectone.web.resources.formeditor_template_adds_map_layer
import org.openforis.collectone.web.resources.formeditor_template_section
import org.openforis.collectone.web.resources.formeditor_template_title
import org.openforis.collectone.web.resources.formeditor_template_title_in_language
import org.openforis.collectone.web.resources.formeditor_untitled_form
import org.openforis.collectone.web.ui.common.SectionLabel
import org.openforis.collectone.web.ui.formeditor.AvailabilityToggles
import org.openforis.collectone.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.web.ui.formeditor.FormSettingsActions
import org.openforis.collectone.web.ui.formeditor.SaveToActions
import org.openforis.collectone.web.ui.formeditor.StatusRuleActions
import org.openforis.collectone.web.ui.formeditor.form
import org.openforis.collectone.web.ui.formeditor.languageDisplayName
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
  templateDetails: (@Composable () -> Unit)? = null,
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

    SectionLabel(stringResource(Res.string.formeditor_availability))
    AvailabilityToggles(uiState, settingsActions)

    if (uiState.isTemplate) {
      TemplateProperties(uiState, templateDetails)
    } else {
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
}

/**
 * The Form's title and button label, in the language picked in the toolbar
 * ([FormEditorUiState.activeLanguage]) like a question's label and hint: for another language than
 * the survey's default one, the fields edit the translation, with the default-language text as hint
 * text.
 */
@Composable
private fun FormTitleFields(uiState: FormEditorUiState, settingsActions: FormSettingsActions) {
  val form = uiState.form
  val activeLang = uiState.activeLanguage
  val defaultLang = uiState.defaultLanguage
  val isDefaultLang = uiState.isDefaultLanguageSelected
  val activeLangName = languageDisplayName(activeLang)
  val untitled = stringResource(Res.string.formeditor_untitled_form)
  OutlinedTextField(
    value = form.titleIn(activeLang, defaultLang),
    onValueChange = settingsActions::updateTitle,
    enabled = !uiState.isReadOnly,
    label = {
      Text(
        when {
          uiState.isTemplate && isDefaultLang ->
            stringResource(Res.string.formeditor_template_title)
          uiState.isTemplate ->
            stringResource(Res.string.formeditor_template_title_in_language, activeLangName)
          isDefaultLang -> stringResource(Res.string.formeditor_form_title)
          else -> stringResource(Res.string.formeditor_form_title_in_language, activeLangName)
        }
      )
    },
    placeholder = if (!isDefaultLang && form.title.isNotBlank()) ({ Text(form.title) }) else null,
    singleLine = true,
    modifier = Modifier.fillMaxWidth(),
  )
  OutlinedTextField(
    value = form.collectDataButtonLabelIn(activeLang, defaultLang),
    onValueChange = settingsActions::updateCollectDataButtonLabel,
    enabled = !uiState.isReadOnly,
    label = {
      Text(
        if (isDefaultLang) stringResource(Res.string.formeditor_button_label)
        else stringResource(Res.string.formeditor_button_label_in_language, activeLangName)
      )
    },
    placeholder = {
      // What the button shows while this field is empty: the default-language label, or the title.
      Text(
        if (isDefaultLang) form.title.ifBlank { untitled }
        else form.effectiveCollectDataButtonLabel.ifBlank { untitled }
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
 * Form properties of a library template ([FormEditorUiState.isTemplate]): the host's
 * [templateDetails] (description, purposes), then what a survey adding the template gets for its
 * submissions, which follows the Form's questions (a Map layer of the primary geometry question's
 * kind, else a Data table).
 */
@Composable
private fun TemplateProperties(
  uiState: FormEditorUiState,
  templateDetails: (@Composable () -> Unit)?,
) {
  SectionLabel(stringResource(Res.string.formeditor_template_section))
  templateDetails?.invoke()
  val (kind, geometryType) = uiState.templateDataset
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor = MaterialTheme.colorScheme.onSurface,
    shape = MaterialTheme.shapes.small,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Icon(
        if (kind == DatasetKind.MAP_LAYER) Icons.Outlined.Layers else Icons.Outlined.TableChart,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(18.dp),
      )
      Text(
        if (kind == DatasetKind.MAP_LAYER) {
          stringResource(
            Res.string.formeditor_template_adds_map_layer,
            stringResource(geometryType.pluralRes).lowercase(),
          )
        } else {
          stringResource(Res.string.formeditor_template_adds_data_table)
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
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
