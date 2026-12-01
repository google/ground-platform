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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.core.forms.ui.controls.SegmentedButton
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_notes_cant_be_required
import org.openforis.collectone.v2.web.resources.formeditor_optional
import org.openforis.collectone.v2.web.resources.formeditor_required
import org.openforis.collectone.v2.web.resources.formeditor_required_condition_first_screen
import org.openforis.collectone.v2.web.resources.formeditor_required_description
import org.openforis.collectone.v2.web.resources.formeditor_required_if
import org.openforis.collectone.v2.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.v2.web.ui.formeditor.QuestionActions
import org.openforis.collectone.v2.web.ui.formeditor.form
import org.openforis.collectone.v2.web.ui.formeditor.text

// ---------------------------------------------------------------------------------------------
// Properties panel
// ---------------------------------------------------------------------------------------------

/**
 * Required setting of [question]: Optional, always Required, or conditionally required when an
 * earlier question satisfies a predicate (`required` XPath expression).
 */
@Composable
internal fun RequiredEditor(
  uiState: FormEditorUiState,
  actions: QuestionActions,
  question: EditorQuestion,
) {
  val key = question.key
  val form = uiState.form
  val sources = form.eligibleRelevanceSources(key)
  val enabled = !uiState.isReadOnly && !question.type.isReadOnly
  val isConditional = question.requiredCondition != null
  val isAlwaysRequired = !isConditional && question.required
  var showNoSourcesHint by remember(key, sources.size, isConditional) { mutableStateOf(false) }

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
        selected = !isAlwaysRequired && !isConditional && !showNoSourcesHint,
        onClick = {
          showNoSourcesHint = false
          actions.updateQuestion(key) { it.copy(required = false, requiredCondition = null) }
        },
        enabled = enabled,
        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
        label = { Text(stringResource(Res.string.formeditor_optional)) },
      )
      SegmentedButton(
        selected = isAlwaysRequired && !showNoSourcesHint,
        onClick = {
          showNoSourcesHint = false
          actions.updateQuestion(key) { it.copy(required = true, requiredCondition = null) }
        },
        enabled = enabled,
        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
        label = { Text(stringResource(Res.string.formeditor_required)) },
      )
      SegmentedButton(
        selected = isConditional || showNoSourcesHint,
        onClick = {
          if (sources.isNotEmpty()) {
            showNoSourcesHint = false
            if (question.requiredCondition == null) {
              val cond = defaultConditionFor(sources.first(), uiState.datasets)
              actions.updateQuestion(key) { it.copy(required = false, requiredCondition = cond) }
            }
          } else if (!isConditional) {
            showNoSourcesHint = true
          }
        },
        enabled = enabled,
        shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
        label = { Text(stringResource(Res.string.formeditor_required_if)) },
      )
    }
    if (showNoSourcesHint && sources.isEmpty()) {
      Text(
        text = stringResource(Res.string.formeditor_required_condition_first_screen),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    question.requiredCondition?.let { cond ->
      ConditionRulePickers(
        uiState = uiState,
        sources = sources,
        condition = cond,
        enabled = enabled,
        onChange = { updated ->
          actions.updateQuestion(key) { it.copy(required = false, requiredCondition = updated) }
        },
      )
    }
  }
}
