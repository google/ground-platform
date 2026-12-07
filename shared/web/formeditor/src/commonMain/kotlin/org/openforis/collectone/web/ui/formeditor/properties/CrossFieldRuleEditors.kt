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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.ComparisonOperator
import org.openforis.collectone.app.domain.model.editor.EditorFieldComparison
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorValidation
import org.openforis.collectone.app.domain.validation.rules.ValidationField
import org.openforis.collectone.app.ui.text.labelRes
import org.openforis.collectone.core.forms.ui.controls.Switch
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_compare_to_question
import org.openforis.collectone.web.resources.formeditor_comparison_operator
import org.openforis.collectone.web.resources.formeditor_comparison_target
import org.openforis.collectone.web.resources.formeditor_distance_from_location
import org.openforis.collectone.web.resources.formeditor_max_distance_meters
import org.openforis.collectone.web.resources.formeditor_min_distance_meters
import org.openforis.collectone.web.resources.formeditor_missing_question
import org.openforis.collectone.web.resources.formeditor_no_other_locations
import org.openforis.collectone.web.resources.formeditor_none
import org.openforis.collectone.web.resources.formeditor_reference_location
import org.openforis.collectone.web.ui.common.DropdownSelector
import org.openforis.collectone.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.web.ui.formeditor.form
import org.openforis.collectone.web.ui.formeditor.text

// ---------------------------------------------------------------------------------------------
// Properties panel
// ---------------------------------------------------------------------------------------------

@Composable
internal fun CrossFieldComparisonEditor(
  uiState: FormEditorUiState,
  question: EditorQuestion,
  validation: EditorValidation,
  update: ((EditorValidation) -> EditorValidation) -> Unit,
  enabled: Boolean,
  errors: ValidationFieldErrors = ValidationFieldErrors.None,
) {
  val form = uiState.form
  val targets = form.eligibleComparisonTargets(question.key)
  val cmp = validation.comparison
  if (targets.isEmpty() && cmp == null) return
  val operators = ComparisonOperator.availableFor(question.type)
  val noneText = stringResource(Res.string.formeditor_none)
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(
        text = stringResource(Res.string.formeditor_compare_to_question),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.weight(1f),
      )
      Switch(
        checked = cmp != null,
        enabled = enabled,
        onCheckedChange = { checked ->
          if (checked && targets.isNotEmpty()) {
            update {
              it.copy(
                comparison =
                  EditorFieldComparison(
                    operator = operators.first(),
                    targetQuestionKey = targets.first().key,
                  )
              )
            }
          } else if (!checked) {
            update { it.copy(comparison = null) }
          }
        },
      )
    }
    if (cmp != null) {
      DropdownSelector(
        label = stringResource(Res.string.formeditor_comparison_operator),
        selectedText = stringResource(cmp.operator.labelRes),
        options = operators,
        optionText = { stringResource(it.labelRes) },
        onSelect = { op -> update { it.copy(comparison = cmp.copy(operator = op)) } },
        enabled = enabled,
        isError = errors[ValidationField.COMPARISON_OPERATOR] != null,
        supportingText = errors[ValidationField.COMPARISON_OPERATOR],
        modifier = Modifier.fillMaxWidth(),
      )
      val selectedTarget = form.find(cmp.targetQuestionKey)
      DropdownSelector(
        label = stringResource(Res.string.formeditor_comparison_target),
        selectedText =
          selectedTarget?.let { it.label.ifBlank { it.name } }
            ?: if (cmp.targetQuestionKey.isBlank()) noneText
            else stringResource(Res.string.formeditor_missing_question),
        options = targets,
        optionText = { it.label.ifBlank { it.name } },
        onSelect = { target ->
          update { it.copy(comparison = cmp.copy(targetQuestionKey = target.key)) }
        },
        enabled = enabled,
        isError = errors[ValidationField.COMPARISON_TARGET] != null,
        supportingText = errors[ValidationField.COMPARISON_TARGET],
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Composable
internal fun DistanceRuleEditor(
  uiState: FormEditorUiState,
  question: EditorQuestion,
  validation: EditorValidation,
  update: ((EditorValidation) -> EditorValidation) -> Unit,
  enabled: Boolean,
  errors: ValidationFieldErrors = ValidationFieldErrors.None,
) {
  val form = uiState.form
  val refs = form.eligibleDistanceReferences(question.key)
  val refKey = validation.distanceReferenceQuestionKey
  if (refs.isEmpty() && refKey.isBlank()) {
    Text(
      text = stringResource(Res.string.formeditor_no_other_locations),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    return
  }
  val noneText = stringResource(Res.string.formeditor_none)
  val selectedRef = form.find(refKey)
  Text(
    text = stringResource(Res.string.formeditor_distance_from_location),
    style = MaterialTheme.typography.bodyMedium,
  )
  DropdownSelector(
    label = stringResource(Res.string.formeditor_reference_location),
    selectedText =
      selectedRef?.let { it.label.ifBlank { it.name } }
        ?: if (refKey.isBlank()) noneText
        else stringResource(Res.string.formeditor_missing_question),
    options = listOf<EditorQuestion?>(null) + refs,
    optionText = { q -> q?.let { it.label.ifBlank { it.name } } ?: noneText },
    onSelect = { picked ->
      update {
        if (picked == null) {
          it.copy(distanceReferenceQuestionKey = "", min = "", max = "")
        } else {
          it.copy(distanceReferenceQuestionKey = picked.key)
        }
      }
    },
    enabled = enabled,
    isError = errors[ValidationField.DISTANCE_REFERENCE] != null,
    supportingText = errors[ValidationField.DISTANCE_REFERENCE],
    modifier = Modifier.fillMaxWidth(),
  )
  if (refKey.isNotBlank()) {
    MinMaxFields(
      stringResource(Res.string.formeditor_min_distance_meters),
      stringResource(Res.string.formeditor_max_distance_meters),
      validation,
      update,
      enabled = enabled,
      errors = errors,
    )
  }
}
