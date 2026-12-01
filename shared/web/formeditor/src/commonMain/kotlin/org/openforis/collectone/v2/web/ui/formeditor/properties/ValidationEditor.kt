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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.DateRule
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorValidation
import org.openforis.collectone.v2.app.domain.model.editor.TextPattern
import org.openforis.collectone.v2.app.domain.model.editor.ValidationKind
import org.openforis.collectone.v2.app.domain.validation.rules.ValidationRules
import org.openforis.collectone.v2.app.ui.text.labelRes
import org.openforis.collectone.v2.core.forms.ui.appMonospaceFontFamily
import org.openforis.collectone.v2.core.forms.ui.controls.Switch
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_allowed_dates
import org.openforis.collectone.v2.web.resources.formeditor_any_date
import org.openforis.collectone.v2.web.resources.formeditor_custom_xpath_placeholder
import org.openforis.collectone.v2.web.resources.formeditor_custom_xpath_rule
import org.openforis.collectone.v2.web.resources.formeditor_error_message_optional
import org.openforis.collectone.v2.web.resources.formeditor_max_length
import org.openforis.collectone.v2.web.resources.formeditor_maximum
import org.openforis.collectone.v2.web.resources.formeditor_maximum_selections
import org.openforis.collectone.v2.web.resources.formeditor_min_length
import org.openforis.collectone.v2.web.resources.formeditor_minimum
import org.openforis.collectone.v2.web.resources.formeditor_minimum_selections
import org.openforis.collectone.v2.web.resources.formeditor_no_validation_rules
import org.openforis.collectone.v2.web.resources.formeditor_none
import org.openforis.collectone.v2.web.resources.formeditor_only_validate_when
import org.openforis.collectone.v2.web.resources.formeditor_pattern
import org.openforis.collectone.v2.web.resources.formeditor_regular_expression
import org.openforis.collectone.v2.web.resources.formeditor_validation
import org.openforis.collectone.v2.web.ui.common.DropdownSelector
import org.openforis.collectone.v2.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.v2.web.ui.formeditor.QuestionActions
import org.openforis.collectone.v2.web.ui.formeditor.form
import org.openforis.collectone.v2.web.ui.formeditor.text
import org.openforis.collectone.v2.web.ui.formeditor.validationSummaryText

// ---------------------------------------------------------------------------------------------
// Properties panel
// ---------------------------------------------------------------------------------------------

/** The localized [label], or [none] when the setting has no value. */
@Composable
private fun labelOrNone(label: StringResource?, none: String): String =
  label?.let { stringResource(it) } ?: none

/**
 * Structured and custom validation rules, compiled to the XForms bind `constraint` and
 * `jr:constraintMsg` (ODK XForms spec, "Bindings").
 */
@Composable
internal fun ValidationEditor(
  uiState: FormEditorUiState,
  actions: QuestionActions,
  question: EditorQuestion,
) {
  val key = question.key
  val type = question.type
  val form = uiState.form
  val validation = question.validation ?: EditorValidation()
  val enabled = !uiState.isReadOnly
  fun update(transform: (EditorValidation) -> EditorValidation) =
    actions.updateValidation(key, transform)
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
      stringResource(Res.string.formeditor_validation),
      style = MaterialTheme.typography.titleSmall,
    )
    if (type.isReadOnly) {
      Text(
        text = stringResource(Res.string.formeditor_no_validation_rules),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      return@Column
    }
    when (ValidationKind.of(type)) {
      null -> Unit
      ValidationKind.NUMBER_RANGE ->
        NumberRangeValidationFields(uiState, question, validation, ::update, enabled = enabled)
      ValidationKind.TEXT ->
        TextValidationFields(uiState, question, validation, ::update, enabled = enabled)
      ValidationKind.DATE ->
        DateValidationFields(uiState, question, validation, ::update, enabled = enabled)
      ValidationKind.SELECTION_COUNT ->
        MinMaxFields(
          stringResource(Res.string.formeditor_minimum_selections),
          stringResource(Res.string.formeditor_maximum_selections),
          validation,
          ::update,
          enabled = enabled,
        )
      ValidationKind.LOCATION ->
        DistanceRuleEditor(uiState, question, validation, ::update, enabled = enabled)
    }

    OutlinedTextField(
      value = validation.customExpression,
      onValueChange = { v -> update { it.copy(customExpression = v) } },
      enabled = enabled,
      label = { Text(stringResource(Res.string.formeditor_custom_xpath_rule)) },
      placeholder = { Text(stringResource(Res.string.formeditor_custom_xpath_placeholder)) },
      singleLine = true,
      textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
      modifier = Modifier.fillMaxWidth(),
    )

    val isActive = ValidationRules.isActive(type, question.validation, form, key)
    val conditionSources = form.eligibleRelevanceSources(key)
    if (isActive && (conditionSources.isNotEmpty() || validation.condition != null)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = stringResource(Res.string.formeditor_only_validate_when),
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier.weight(1f),
        )
        Switch(
          checked = validation.condition != null,
          enabled = enabled,
          onCheckedChange = { checked ->
            if (checked && conditionSources.isNotEmpty()) {
              val cond = defaultConditionFor(conditionSources.first(), uiState.datasets)
              update { it.copy(condition = cond) }
            } else if (!checked) {
              update { it.copy(condition = null) }
            }
          },
        )
      }
      validation.condition?.let { cond ->
        ConditionRulePickers(
          uiState = uiState,
          sources = conditionSources,
          condition = cond,
          enabled = enabled,
          onChange = { updated -> update { it.copy(condition = updated) } },
        )
      }
    }

    if (isActive) {
      val summary = validationSummaryText(type, question.validation, form, key)?.resolve().orEmpty()
      Text(
        text = summary,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      OutlinedTextField(
        value = validation.message,
        onValueChange = { v -> update { it.copy(message = v) } },
        enabled = enabled,
        label = { Text(stringResource(Res.string.formeditor_error_message_optional)) },
        placeholder = { Text(summary) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Composable
private fun NumberRangeValidationFields(
  uiState: FormEditorUiState,
  question: EditorQuestion,
  validation: EditorValidation,
  update: ((EditorValidation) -> EditorValidation) -> Unit,
  enabled: Boolean,
) {
  MinMaxFields(
    stringResource(Res.string.formeditor_minimum),
    stringResource(Res.string.formeditor_maximum),
    validation,
    update,
    enabled = enabled,
  )
  StrictBoundsForValidation(validation, update, enabled)
  CrossFieldComparisonEditor(uiState, question, validation, update, enabled = enabled)
}

@Composable
private fun TextValidationFields(
  uiState: FormEditorUiState,
  question: EditorQuestion,
  validation: EditorValidation,
  update: ((EditorValidation) -> EditorValidation) -> Unit,
  enabled: Boolean,
) {
  MinMaxFields(
    stringResource(Res.string.formeditor_min_length),
    stringResource(Res.string.formeditor_max_length),
    validation,
    update,
    enabled = enabled,
  )
  val noneText = stringResource(Res.string.formeditor_none)
  DropdownSelector(
    label = stringResource(Res.string.formeditor_pattern),
    selectedText = labelOrNone(validation.pattern?.labelRes, noneText),
    options = listOf<TextPattern?>(null) + TextPattern.entries,
    optionText = { labelOrNone(it?.labelRes, noneText) },
    onSelect = { p -> update { it.copy(pattern = p) } },
    enabled = enabled,
    modifier = Modifier.fillMaxWidth(),
  )
  if (validation.pattern == TextPattern.CUSTOM) {
    OutlinedTextField(
      value = validation.customPattern,
      onValueChange = { v -> update { it.copy(customPattern = v) } },
      enabled = enabled,
      label = { Text(stringResource(Res.string.formeditor_regular_expression)) },
      singleLine = true,
      textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = appMonospaceFontFamily()),
      modifier = Modifier.fillMaxWidth(),
    )
  }
  CrossFieldComparisonEditor(uiState, question, validation, update, enabled = enabled)
}

@Composable
private fun DateValidationFields(
  uiState: FormEditorUiState,
  question: EditorQuestion,
  validation: EditorValidation,
  update: ((EditorValidation) -> EditorValidation) -> Unit,
  enabled: Boolean,
) {
  val anyDateText = stringResource(Res.string.formeditor_any_date)
  DropdownSelector(
    label = stringResource(Res.string.formeditor_allowed_dates),
    selectedText = labelOrNone(validation.dateRule?.labelRes, anyDateText),
    options = listOf<DateRule?>(null) + DateRule.entries,
    optionText = { labelOrNone(it?.labelRes, anyDateText) },
    onSelect = { r ->
      update {
        if (r == DateRule.BETWEEN) it.copy(dateRule = r)
        else it.copy(dateRule = r, min = "", max = "", minExclusive = false, maxExclusive = false)
      }
    },
    enabled = enabled,
    modifier = Modifier.fillMaxWidth(),
  )
  if (validation.dateRule == DateRule.BETWEEN) {
    DateRangeFields(validation, update, enabled = enabled)
    StrictBoundsForValidation(validation, update, enabled)
  }
  CrossFieldComparisonEditor(uiState, question, validation, update, enabled = enabled)
}
