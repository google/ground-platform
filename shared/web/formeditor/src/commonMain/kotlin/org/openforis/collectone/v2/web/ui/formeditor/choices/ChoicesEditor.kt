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
package org.openforis.collectone.v2.web.ui.formeditor.choices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EditorChoice
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.ui.text.labelRes
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_choices
import org.openforis.collectone.v2.web.resources.formeditor_import_choices_file
import org.openforis.collectone.v2.web.ui.common.DropdownSelector
import org.openforis.collectone.v2.web.ui.common.SectionLabel
import org.openforis.collectone.v2.web.ui.common.TextFilePickResult
import org.openforis.collectone.v2.web.ui.common.openPlatformTextFilePicker
import org.openforis.collectone.v2.web.ui.formeditor.ChoiceActions
import org.openforis.collectone.v2.web.ui.formeditor.ChoiceFileImport
import org.openforis.collectone.v2.web.ui.formeditor.ConceptLinkActions
import org.openforis.collectone.v2.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.v2.web.ui.formeditor.QuestionActions
import org.openforis.collectone.v2.web.ui.formeditor.form
import org.openforis.collectone.v2.web.ui.formeditor.text

private fun choiceSourceIcon(source: ChoiceSource): ImageVector =
  when (source) {
    ChoiceSource.MANUAL -> Icons.AutoMirrored.Outlined.List
    ChoiceSource.MAP_LAYER -> Icons.Outlined.Layers
    ChoiceSource.DATA_TABLE -> Icons.Outlined.TableChart
  }

@Composable
internal fun ChoicesEditor(
  uiState: FormEditorUiState,
  choiceActions: ChoiceActions,
  questionActions: QuestionActions,
  conceptLinkActions: ConceptLinkActions,
  question: EditorQuestion,
  onOpenDataset: ((String) -> Unit)? = null,
  onCreateFormForDataset: ((String) -> Unit)? = null,
  onOpenForm: ((String) -> Unit)? = null,
  onCreateChoiceDataset: ((kind: DatasetKind, questionKey: String) -> Unit)? = null,
) {
  val key = question.key
  val effectiveSource = uiState.choiceSourceFor(question)
  val questionIndex = uiState.form.questions.indexOfFirst { it.key == question.key }
  var imageError by remember { mutableStateOf<String?>(null) }
  var importDialogChoices by remember(key) { mutableStateOf<List<EditorChoice>?>(null) }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    ChoicesHeader(
      uiState = uiState,
      choiceActions = choiceActions,
      question = question,
      effectiveSource = effectiveSource,
      onImportNeedsConfirmation = { importDialogChoices = it },
    )

    importDialogChoices?.let { imported ->
      ImportChoicesDialog(
        imported = imported,
        question = question,
        choiceActions = choiceActions,
        onDismiss = { importDialogChoices = null },
      )
    }

    // A template's choices are always listed: it has no Map layers or Data tables to load from.
    if (!uiState.isTemplate) {
      DropdownSelector(
        label = stringResource(Res.string.formeditor_choices),
        selectedText = stringResource(effectiveSource.labelRes),
        options = ChoiceSource.entries,
        optionText = { stringResource(it.labelRes) },
        optionIcon = ::choiceSourceIcon,
        selectedIcon = choiceSourceIcon(effectiveSource),
        enabled = !uiState.isReadOnly,
        onSelect = { source ->
          choiceActions.setChoiceSource(key, source)
          // With no map layers or data tables of that kind yet, go straight to creating one (the
          // same "start empty or import" dialog as the survey editor).
          if (source.isDataset && uiState.choiceDatasetsFor(source).isEmpty()) {
            val kind =
              if (source == ChoiceSource.MAP_LAYER) DatasetKind.MAP_LAYER
              else DatasetKind.DATA_TABLE
            if (onCreateChoiceDataset != null) {
              onCreateChoiceDataset(kind, key)
            } else if (questionIndex >= 0) {
              choiceActions.createDatasetForChoiceQuestion(questionIndex, kind)
            }
          }
        },
      )
    }
    when (effectiveSource) {
      ChoiceSource.MANUAL ->
        ManualChoices(
          uiState = uiState,
          choiceActions = choiceActions,
          questionActions = questionActions,
          conceptLinkActions = conceptLinkActions,
          question = question,
          imageError = imageError,
          onImageErrorChange = { imageError = it },
        )
      ChoiceSource.MAP_LAYER,
      ChoiceSource.DATA_TABLE ->
        DatasetChoices(
          uiState = uiState,
          choiceActions = choiceActions,
          question = question,
          effectiveSource = effectiveSource,
          questionIndex = questionIndex,
          onOpenDataset = onOpenDataset,
          onCreateFormForDataset = onCreateFormForDataset,
          onOpenForm = onOpenForm,
          onCreateChoiceDataset = onCreateChoiceDataset,
        )
    }
  }
}

/**
 * The section's label and, for choices listed in the Form, the button to import them from a file.
 */
@Composable
private fun ChoicesHeader(
  uiState: FormEditorUiState,
  choiceActions: ChoiceActions,
  question: EditorQuestion,
  effectiveSource: ChoiceSource,
  onImportNeedsConfirmation: (List<EditorChoice>) -> Unit,
) {
  val key = question.key
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    SectionLabel(stringResource(Res.string.formeditor_choices))
    if (!uiState.isReadOnly && effectiveSource == ChoiceSource.MANUAL) {
      TextButton(
        onClick = {
          openPlatformTextFilePicker(".csv,.tsv,.txt,text/csv,text/plain") { result ->
            if (result is TextFilePickResult.Picked) {
              val outcome = choiceActions.importChoicesFromFile(key, result.text, result.fileName)
              if (outcome is ChoiceFileImport.NeedsConfirmation) {
                onImportNeedsConfirmation(outcome.choices)
              }
            }
          }
        }
      ) {
        Icon(
          Icons.Outlined.Description,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(stringResource(Res.string.formeditor_import_choices_file))
      }
    }
  }
}
