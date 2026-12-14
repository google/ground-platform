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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.ui.controls.SegmentedButton
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_notes_cant_be_required
import org.openforis.collectone.web.resources.formeditor_optional
import org.openforis.collectone.web.resources.formeditor_required
import org.openforis.collectone.web.resources.formeditor_required_description
import org.openforis.collectone.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.web.ui.formeditor.QuestionActions
import org.openforis.collectone.web.ui.formeditor.text

// ---------------------------------------------------------------------------------------------
// Properties panel
// ---------------------------------------------------------------------------------------------

/** Required setting of [question]: Optional or Required. */
@Composable
internal fun RequiredEditor(
  uiState: FormEditorUiState,
  actions: QuestionActions,
  question: EditorQuestion,
) {
  val key = question.key
  val enabled = !uiState.isReadOnly && !question.type.isReadOnly

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(stringResource(Res.string.formeditor_required), style = MaterialTheme.typography.bodyLarge)
    Text(
      text =
        if (question.type.isReadOnly) stringResource(Res.string.formeditor_notes_cant_be_required)
        else stringResource(Res.string.formeditor_required_description),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
      SegmentedButton(
        selected = !question.required,
        onClick = { actions.updateQuestion(key) { it.copy(required = false) } },
        enabled = enabled,
        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
        label = { Text(stringResource(Res.string.formeditor_optional)) },
      )
      SegmentedButton(
        selected = question.required,
        onClick = { actions.updateQuestion(key) { it.copy(required = true) } },
        enabled = enabled,
        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
        label = { Text(stringResource(Res.string.formeditor_required)) },
      )
    }
  }
}
