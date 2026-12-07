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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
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
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.ui.text.displayLabel
import org.openforis.collectone.app.ui.text.labelRes
import org.openforis.collectone.app.ui.text.untitledMapLayerLabel
import org.openforis.collectone.core.forms.ui.controls.AssistChip
import org.openforis.collectone.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_choices_from_external_list
import org.openforis.collectone.web.resources.formeditor_choose
import org.openforis.collectone.web.resources.formeditor_collectors_choose_from
import org.openforis.collectone.web.resources.formeditor_new_data_table
import org.openforis.collectone.web.resources.formeditor_new_map_layer
import org.openforis.collectone.web.resources.formeditor_no_data_tables_available
import org.openforis.collectone.web.resources.formeditor_no_map_layers_available
import org.openforis.collectone.web.ui.common.DropdownSelector
import org.openforis.collectone.web.ui.formeditor.ChoiceActions
import org.openforis.collectone.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.web.ui.formeditor.featureNounPluralText
import org.openforis.collectone.web.ui.formeditor.featureNounText
import org.openforis.collectone.web.ui.formeditor.form
import org.openforis.collectone.web.ui.formeditor.saveto.datasetIcon
import org.openforis.collectone.web.ui.formeditor.text

/**
 * The choices loaded from a Map layer or Data table: which one, and whether collectors may add to
 * it.
 */
@Composable
internal fun DatasetChoices(
  uiState: FormEditorUiState,
  choiceActions: ChoiceActions,
  question: EditorQuestion,
  effectiveSource: ChoiceSource,
  questionIndex: Int,
  onOpenDataset: ((String) -> Unit)?,
  onCreateFormForDataset: ((String) -> Unit)?,
  onOpenForm: ((String) -> Unit)?,
  onCreateChoiceDataset: ((kind: DatasetKind, questionKey: String) -> Unit)?,
) {
  val key = question.key
  val colors = MaterialTheme.colorScheme
  val availableDatasets = uiState.choiceDatasetsFor(effectiveSource)
  val selectedDataset =
    uiState.choiceDatasetFor(question)?.takeIf {
      it.isMapLayer == (effectiveSource == ChoiceSource.MAP_LAYER)
    }
  val isMapLayerSource = effectiveSource == ChoiceSource.MAP_LAYER
  val noDatasetsText =
    if (isMapLayerSource) stringResource(Res.string.formeditor_no_map_layers_available)
    else stringResource(Res.string.formeditor_no_data_tables_available)
  val newDatasetText =
    if (isMapLayerSource) stringResource(Res.string.formeditor_new_map_layer)
    else stringResource(Res.string.formeditor_new_data_table)
  val targetKind =
    if (effectiveSource == ChoiceSource.MAP_LAYER) DatasetKind.MAP_LAYER else DatasetKind.DATA_TABLE

  if (availableDatasets.isEmpty() && question.choiceDatasetId.isNullOrBlank()) {
    Text(
      text = noDatasetsText,
      style = MaterialTheme.typography.bodySmall,
      color = colors.onSurfaceVariant,
    )
    if (!uiState.isReadOnly) {
      OutlinedButton(
        onClick = {
          if (onCreateChoiceDataset != null) {
            onCreateChoiceDataset(targetKind, key)
          } else if (questionIndex >= 0) {
            choiceActions.createDatasetForChoiceQuestion(questionIndex, targetKind)
          }
        }
      ) {
        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(newDatasetText)
      }
    }
  } else {
    ChoiceDatasetSelectorRow(
      uiState = uiState,
      choiceActions = choiceActions,
      question = question,
      effectiveSource = effectiveSource,
      availableDatasets = availableDatasets,
      selectedDataset = selectedDataset,
      questionIndex = questionIndex,
      newDatasetText = newDatasetText,
      targetKind = targetKind,
      onCreateChoiceDataset = onCreateChoiceDataset,
    )
    SelectedChoiceDataset(
      uiState = uiState,
      choiceActions = choiceActions,
      question = question,
      selectedDataset = selectedDataset,
      onOpenDataset = onOpenDataset,
      onCreateFormForDataset = onCreateFormForDataset,
      onOpenForm = onOpenForm,
    )
  }
  val precedingChoiceQuestions = uiState.form.eligibleCascadeParents(key)
  val selectedParent = precedingChoiceQuestions.firstOrNull {
    it.key == question.parentQuestionKey || it.name == question.parentQuestionKey
  }
  CascadingParentSelector(
    uiState = uiState,
    question = question,
    precedingChoiceQuestions = precedingChoiceQuestions,
    selectedParent = selectedParent,
    onSelect = { selected ->
      choiceActions.updateQuestionParentKey(key, selected?.key ?: "")
    },
  )
}

/** The dropdown to choose the Map layer or Data table, and the button to create a new one. */
@Composable
private fun ChoiceDatasetSelectorRow(
  uiState: FormEditorUiState,
  choiceActions: ChoiceActions,
  question: EditorQuestion,
  effectiveSource: ChoiceSource,
  availableDatasets: List<EditorDataset>,
  selectedDataset: EditorDataset?,
  questionIndex: Int,
  newDatasetText: String,
  targetKind: DatasetKind,
  onCreateChoiceDataset: ((kind: DatasetKind, questionKey: String) -> Unit)?,
) {
  val key = question.key
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (availableDatasets.isNotEmpty()) {
      val untitledMapLayer = untitledMapLayerLabel()
      Box(modifier = Modifier.weight(1f)) {
        DropdownSelector(
          label = stringResource(effectiveSource.labelRes),
          selectedText =
            selectedDataset?.displayLabel()
              ?: question.choiceDatasetId?.takeIf { it.isNotBlank() }
              ?: stringResource(Res.string.formeditor_choose),
          options = availableDatasets,
          optionText = {
            it.displayName.ifBlank { if (it.isMapLayer) untitledMapLayer else it.displayName }
          },
          optionIcon = ::datasetIcon,
          enabled = !uiState.isReadOnly,
          onSelect = { choiceActions.setChoiceDataset(key, it.id) },
        )
      }
    }
    if (!uiState.isReadOnly) {
      OutlinedButton(
        onClick = {
          if (onCreateChoiceDataset != null) {
            onCreateChoiceDataset(targetKind, key)
          } else if (questionIndex >= 0) {
            choiceActions.createDatasetForChoiceQuestion(questionIndex, targetKind)
          }
        }
      ) {
        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(newDatasetText)
      }
    }
  }
}

/** What collectors choose from in [selectedDataset], or a note about a list outside this survey. */
@Composable
private fun SelectedChoiceDataset(
  uiState: FormEditorUiState,
  choiceActions: ChoiceActions,
  question: EditorQuestion,
  selectedDataset: EditorDataset?,
  onOpenDataset: ((String) -> Unit)?,
  onCreateFormForDataset: ((String) -> Unit)?,
  onOpenForm: ((String) -> Unit)?,
) {
  val colors = MaterialTheme.colorScheme
  if (selectedDataset != null) {
    val count = selectedDataset.rows.size
    val noun =
      if (count == 1) selectedDataset.featureNounText() else selectedDataset.featureNounPluralText()
    val selectedLabel = selectedDataset.displayLabel()
    Text(
      text =
        pluralStringResource(
          Res.plurals.formeditor_collectors_choose_from,
          count,
          count,
          noun,
          selectedLabel,
        ),
      style = MaterialTheme.typography.bodySmall,
      color = colors.onSurfaceVariant,
    )
    if (onOpenDataset != null) {
      AssistChip(
        onClick = { onOpenDataset(selectedDataset.id) },
        label = { Text(selectedLabel) },
        leadingIcon = {
          Icon(
            datasetIcon(selectedDataset),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
        },
      )
    }
    AllowAddEntityControl(
      question = question,
      dataset = selectedDataset,
      actions = choiceActions,
      onCreateFormForDataset = onCreateFormForDataset.takeIf { !uiState.isReadOnly },
      onOpenForm = onOpenForm,
      enabled = !uiState.isReadOnly,
    )
  } else if (!question.choiceDatasetId.isNullOrBlank()) {
    Text(
      text =
        stringResource(
          Res.string.formeditor_choices_from_external_list,
          question.choiceDatasetId.orEmpty(),
        ),
      style = MaterialTheme.typography.bodySmall,
      color = colors.onSurfaceVariant,
    )
  }
}
