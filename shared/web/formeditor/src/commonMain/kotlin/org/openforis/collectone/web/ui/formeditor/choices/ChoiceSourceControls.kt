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
package org.openforis.collectone.web.ui.formeditor.choices

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.ui.text.displayLabel
import org.openforis.collectone.core.forms.ui.controls.AssistChip
import org.openforis.collectone.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.controls.Switch
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_allow_add_new
import org.openforis.collectone.web.resources.formeditor_cascading_filter
import org.openforis.collectone.web.resources.formeditor_collectors_can_add_new
import org.openforis.collectone.web.resources.formeditor_create_form_for
import org.openforis.collectone.web.resources.formeditor_dataset_has_no_form
import org.openforis.collectone.web.resources.formeditor_missing_question
import org.openforis.collectone.web.resources.formeditor_none
import org.openforis.collectone.web.resources.formeditor_open_form
import org.openforis.collectone.web.resources.formeditor_sample_plots_cant_be_added
import org.openforis.collectone.web.resources.formeditor_uses_form_to_add_new
import org.openforis.collectone.web.ui.common.DropdownSelector
import org.openforis.collectone.web.ui.formeditor.ChoiceActions
import org.openforis.collectone.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.web.ui.formeditor.featureNounPluralText
import org.openforis.collectone.web.ui.formeditor.featureNounText
import org.openforis.collectone.web.ui.formeditor.form
import org.openforis.collectone.web.ui.formeditor.text

/**
 * Dropdown linking [question]'s choice list to an earlier choice question's answer (cascading
 * select). Shown whenever earlier choice questions exist, or when [question] still carries a
 * `parentQuestionKey` whose target was deleted, moved later, or changed away from a choice type so
 * the designer can clear or re-point it.
 */
@Composable
internal fun CascadingParentSelector(
  uiState: FormEditorUiState,
  question: EditorQuestion,
  precedingChoiceQuestions: List<EditorQuestion>,
  selectedParent: EditorQuestion?,
  onSelect: (EditorQuestion?) -> Unit,
) {
  if (precedingChoiceQuestions.isEmpty() && question.parentQuestionKey.isBlank()) return
  val noneText = stringResource(Res.string.formeditor_none)
  val referencedParent = uiState.form.cascadeParentRefOf(question)
  val selectedText =
    when {
      selectedParent != null -> selectedParent.label.ifBlank { selectedParent.name }
      referencedParent != null -> referencedParent.label.ifBlank { referencedParent.name }
      question.parentQuestionKey.isNotBlank() ->
        stringResource(Res.string.formeditor_missing_question)
      else -> noneText
    }
  DropdownSelector(
    label = stringResource(Res.string.formeditor_cascading_filter),
    selectedText = selectedText,
    options = listOf(null) + precedingChoiceQuestions,
    optionText = { it?.label?.ifBlank { it.name } ?: noneText },
    enabled = !uiState.isReadOnly,
    onSelect = onSelect,
  )
}

/**
 * Lets the form designer allow collectors to add a new map feature or table row inline while
 * selecting from [dataset]. Only datasets with a creation Form (or for which one can be generated)
 * support adding items during collection; generated sample plots cannot be added by collectors.
 */
@Composable
internal fun AllowAddEntityControl(
  question: EditorQuestion,
  dataset: EditorDataset,
  actions: ChoiceActions,
  onCreateFormForDataset: ((String) -> Unit)?,
  onOpenForm: ((String) -> Unit)?,
  enabled: Boolean = true,
) {
  val colors = MaterialTheme.colorScheme
  val key = question.key
  when {
    dataset.isGenerated -> {
      Text(
        text = stringResource(Res.string.formeditor_sample_plots_cant_be_added),
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
      )
    }
    dataset.hasCreationForm || (dataset.key.isEmpty() && dataset.linkedFormKey == null) -> {
      AllowAddEntityToggle(
        question = question,
        dataset = dataset,
        actions = actions,
        onOpenForm = onOpenForm,
        enabled = enabled,
      )
    }
    dataset.canCreateForm -> {
      CreateFormForDatasetCard(
        questionKey = key,
        dataset = dataset,
        actions = actions,
        onCreateFormForDataset = onCreateFormForDataset,
      )
    }
  }
}

@Composable
private fun AllowAddEntityToggle(
  question: EditorQuestion,
  dataset: EditorDataset,
  actions: ChoiceActions,
  onOpenForm: ((String) -> Unit)?,
  enabled: Boolean,
) {
  val colors = MaterialTheme.colorScheme
  val formLabel = dataset.linkedFormTitle?.takeIf { it.isNotBlank() }
  Row(verticalAlignment = Alignment.CenterVertically) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = stringResource(Res.string.formeditor_allow_add_new, dataset.featureNounPluralText()),
        style = MaterialTheme.typography.bodyMedium,
      )
      Text(
        text =
          if (formLabel != null) {
            stringResource(
              Res.string.formeditor_uses_form_to_add_new,
              formLabel,
              dataset.featureNounPluralText(),
            )
          } else {
            stringResource(Res.string.formeditor_collectors_can_add_new, dataset.featureNounText())
          },
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
      )
    }
    Switch(
      checked = question.allowAddEntity,
      enabled = enabled,
      onCheckedChange = { actions.setAllowAddEntity(question.key, it) },
    )
  }
  val linkedFormKey = dataset.linkedFormKey
  if (onOpenForm != null && linkedFormKey != null) {
    AssistChip(
      onClick = { onOpenForm(linkedFormKey) },
      label = { Text(formLabel ?: stringResource(Res.string.formeditor_open_form)) },
      leadingIcon = {
        Icon(
          Icons.Outlined.Description,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
      },
    )
  }
}

@Composable
private fun CreateFormForDatasetCard(
  questionKey: String,
  dataset: EditorDataset,
  actions: ChoiceActions,
  onCreateFormForDataset: ((String) -> Unit)?,
) {
  val colors = MaterialTheme.colorScheme
  Surface(
    color = colors.surfaceContainerLow,
    shape = MaterialTheme.shapes.small,
    border = BorderStroke(1.dp, colors.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = stringResource(Res.string.formeditor_allow_add_new, dataset.featureNounPluralText()),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
      )
      val datasetLabel = dataset.displayLabel()
      Text(
        text =
          stringResource(
            Res.string.formeditor_dataset_has_no_form,
            datasetLabel,
            dataset.featureNounPluralText(),
          ),
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
      )
      if (onCreateFormForDataset != null && dataset.key.isNotEmpty()) {
        OutlinedButton(
          onClick = {
            onCreateFormForDataset(dataset.key)
            actions.setAllowAddEntity(questionKey, true)
          }
        ) {
          Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(stringResource(Res.string.formeditor_create_form_for, datasetLabel))
        }
      }
    }
  }
}
