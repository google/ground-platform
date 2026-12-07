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
import org.openforis.collectone.app.domain.model.editor.DateRule
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorValidation
import org.openforis.collectone.app.domain.model.editor.TextPattern
import org.openforis.collectone.app.domain.model.editor.ValidationKind
import org.openforis.collectone.app.domain.validation.rules.ValidationField
import org.openforis.collectone.app.domain.validation.rules.ValidationRules
import org.openforis.collectone.app.ui.text.labelRes
import org.openforis.collectone.core.forms.ui.appMonospaceFontFamily
import org.openforis.collectone.core.forms.ui.controls.Switch
import org.openforis.collectone.core.forms.ui.controls.TextButton
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_allowed_dates
import org.openforis.collectone.web.resources.formeditor_any_date
import org.openforis.collectone.web.resources.formeditor_custom_error_message_help
import org.openforis.collectone.web.resources.formeditor_custom_pattern_error_message
import org.openforis.collectone.web.resources.formeditor_custom_rule_error_message
import org.openforis.collectone.web.resources.formeditor_custom_rules_error_message
import org.openforis.collectone.web.resources.formeditor_custom_xpath_placeholder
import org.openforis.collectone.web.resources.formeditor_custom_xpath_rule
import org.openforis.collectone.web.resources.formeditor_max_length
import org.openforis.collectone.web.resources.formeditor_maximum
import org.openforis.collectone.web.resources.formeditor_maximum_selections
import org.openforis.collectone.web.resources.formeditor_min_length
import org.openforis.collectone.web.resources.formeditor_minimum
import org.openforis.collectone.web.resources.formeditor_minimum_selections
import org.openforis.collectone.web.resources.formeditor_no_validation_rules
import org.openforis.collectone.web.resources.formeditor_none
import org.openforis.collectone.web.resources.formeditor_only_validate_when
import org.openforis.collectone.web.resources.formeditor_pattern
import org.openforis.collectone.web.resources.formeditor_regular_expression
import org.openforis.collectone.web.resources.formeditor_saved_error_message_help
import org.openforis.collectone.web.resources.formeditor_standard_error_message
import org.openforis.collectone.web.resources.formeditor_standard_error_message_help
import org.openforis.collectone.web.resources.formeditor_standard_message_hint
import org.openforis.collectone.web.resources.formeditor_use_standard_message
import org.openforis.collectone.web.resources.formeditor_validation
import org.openforis.collectone.web.ui.common.DropdownSelector
import org.openforis.collectone.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.web.ui.formeditor.QuestionActions
import org.openforis.collectone.web.ui.formeditor.form
import org.openforis.collectone.web.ui.formeditor.text
import org.openforis.collectone.web.ui.formeditor.validationSummaryText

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
  val errors = if (enabled) validationFieldErrors(question, form) else ValidationFieldErrors.None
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
        NumberRangeValidationFields(uiState, question, validation, ::update, enabled, errors)
      ValidationKind.TEXT ->
        TextValidationFields(uiState, question, validation, ::update, enabled, errors)
      ValidationKind.DATE ->
        DateValidationFields(uiState, question, validation, ::update, enabled, errors)
      ValidationKind.SELECTION_COUNT ->
        MinMaxFields(
          stringResource(Res.string.formeditor_minimum_selections),
          stringResource(Res.string.formeditor_maximum_selections),
          validation,
          ::update,
          enabled = enabled,
          errors = errors,
        )
      ValidationKind.LOCATION ->
        DistanceRuleEditor(uiState, question, validation, ::update, enabled, errors)
    }

    CustomExpressionFields(question, form, validation, ::update, enabled, errors)

    val isActive = ValidationRules.isActive(type, question.validation, form, key)
    val conditionSources = form.eligibleRelevanceSources(key)
    if (isActive && (conditionSources.isNotEmpty() || validation.condition != null)) {
      ValidationConditionSection(
        uiState = uiState,
        conditionSources = conditionSources,
        validation = validation,
        update = ::update,
        enabled = enabled,
      )
    }

    if (isActive) {
      val summary = validationSummaryText(type, question.validation, form, key)?.resolve().orEmpty()
      Text(
        text = summary,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      ShownErrorMessage(question, form, validation, ::update, enabled)
    }
  }
}

@Composable
private fun ValidationConditionSection(
  uiState: FormEditorUiState,
  conditionSources: List<EditorQuestion>,
  validation: EditorValidation,
  update: ((EditorValidation) -> EditorValidation) -> Unit,
  enabled: Boolean,
) {
  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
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

/**
 * The custom XPath rule and, once one is entered, the error message it shows. `jr:constraintMsg` is
 * one message per question (ODK XForms spec, "Bindings"), so a question with a custom pattern too
 * has one message field for both, here with the last of them.
 */
@Composable
private fun CustomExpressionFields(
  question: EditorQuestion,
  form: EditorForm,
  validation: EditorValidation,
  update: ((EditorValidation) -> EditorValidation) -> Unit,
  enabled: Boolean,
  errors: ValidationFieldErrors,
) {
  val hasCustomPattern = validation.pattern == TextPattern.CUSTOM
  val expressionError = errors[ValidationField.CUSTOM_EXPRESSION]
  OutlinedTextField(
    value = validation.customExpression,
    onValueChange = { v -> update { it.copy(customExpression = v) } },
    enabled = enabled,
    label = { Text(stringResource(Res.string.formeditor_custom_xpath_rule)) },
    placeholder = { Text(stringResource(Res.string.formeditor_custom_xpath_placeholder)) },
    isError = expressionError != null,
    supportingText = errorSupportingText(expressionError),
    singleLine = true,
    textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
    modifier = Modifier.fillMaxWidth(),
  )
  if (validation.customExpression.isNotBlank()) {
    CustomRuleMessageField(
      label =
        stringResource(
          if (hasCustomPattern) Res.string.formeditor_custom_rules_error_message
          else Res.string.formeditor_custom_rule_error_message
        ),
      standardMessage =
        ValidationRules.standardMessage(question.type, validation, form, question.key),
      validation = validation,
      update = update,
      enabled = enabled,
    )
  }
}

/**
 * The error message a custom rule shows, right under the pattern or XPath rule it belongs to
 * ([label] names which). Predefined rules have no such field: they show a standard message
 * ([ShownErrorMessage]). [standardMessage], shown when the field is left blank, is its placeholder
 * and is named under it, so the organizer knows what their message replaces.
 */
@Composable
private fun CustomRuleMessageField(
  label: String,
  standardMessage: String?,
  validation: EditorValidation,
  update: ((EditorValidation) -> EditorValidation) -> Unit,
  enabled: Boolean,
) {
  OutlinedTextField(
    value = validation.message,
    onValueChange = { v -> update { it.copy(message = v) } },
    enabled = enabled,
    label = { Text(label) },
    placeholder = standardMessage?.let { message -> { Text(message) } },
    supportingText = {
      MessageSupportingText(
        help = stringResource(Res.string.formeditor_custom_error_message_help),
        standardMessage = standardMessage,
      )
    },
    singleLine = true,
    modifier = Modifier.fillMaxWidth(),
  )
}

/**
 * Supporting text of an error message field: its [help], then the [standardMessage] collectors see
 * without the organizer's message, when there is one.
 */
@Composable
private fun MessageSupportingText(help: String?, standardMessage: String?) {
  Column {
    help?.let { Text(it) }
    standardMessage?.let {
      Text(stringResource(Res.string.formeditor_standard_message_hint, it))
    }
  }
}

/**
 * Read-only: the error message collectors see when an answer breaks the question's rules
 * ([ValidationRules.message], the exported `jr:constraintMsg`). For predefined rules it is the
 * standard message generated from them. A form saved earlier or imported may carry its own message
 * for predefined rules; it stays in use and is shown here until the organizer removes it, with the
 * standard message it replaces named under it.
 */
@Composable
private fun ShownErrorMessage(
  question: EditorQuestion,
  form: EditorForm,
  validation: EditorValidation,
  update: ((EditorValidation) -> EditorValidation) -> Unit,
  enabled: Boolean,
) {
  val shown = ValidationRules.message(question.type, validation, form, question.key).orEmpty()
  val predefined = ValidationRules.predefinedMessage(question.type, validation, form, question.key)
  val isLegacy = ValidationRules.hasLegacyMessage(validation)
  // A custom rule alone with its own message: the field above already shows all of it.
  val isShownAbove = predefined == null && !isLegacy && validation.message.isNotBlank()
  // A custom rule without a message: its message field already names this standard message.
  val isNamedAbove = validation.usesCustomRule && validation.message.isBlank()
  if (shown.isEmpty() || isShownAbove || isNamedAbove) return
  val help =
    when {
      isLegacy -> stringResource(Res.string.formeditor_saved_error_message_help)
      !validation.usesCustomRule ->
        stringResource(Res.string.formeditor_standard_error_message_help)
      else -> null
    }
  OutlinedTextField(
    value = shown,
    onValueChange = {},
    readOnly = true,
    label = { Text(stringResource(Res.string.formeditor_standard_error_message)) },
    supportingText =
      if (isLegacy) {
        { MessageSupportingText(help = help, standardMessage = predefined) }
      } else {
        errorSupportingText(help)
      },
    modifier = Modifier.fillMaxWidth(),
  )
  if (isLegacy && enabled) {
    TextButton(onClick = { update { it.copy(message = "") } }) {
      Text(stringResource(Res.string.formeditor_use_standard_message))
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
  errors: ValidationFieldErrors,
) {
  MinMaxFields(
    stringResource(Res.string.formeditor_minimum),
    stringResource(Res.string.formeditor_maximum),
    validation,
    update,
    enabled = enabled,
    errors = errors,
  )
  StrictBoundsForValidation(validation, update, enabled)
  CrossFieldComparisonEditor(uiState, question, validation, update, enabled, errors)
}

@Composable
private fun TextValidationFields(
  uiState: FormEditorUiState,
  question: EditorQuestion,
  validation: EditorValidation,
  update: ((EditorValidation) -> EditorValidation) -> Unit,
  enabled: Boolean,
  errors: ValidationFieldErrors,
) {
  // With a custom XPath rule too, the one message field for both is under that rule.
  val showsCustomMessage = validation.customExpression.isBlank()
  MinMaxFields(
    stringResource(Res.string.formeditor_min_length),
    stringResource(Res.string.formeditor_max_length),
    validation,
    update,
    enabled = enabled,
    errors = errors,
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
    val patternError = errors[ValidationField.CUSTOM_PATTERN]
    OutlinedTextField(
      value = validation.customPattern,
      onValueChange = { v -> update { it.copy(customPattern = v) } },
      enabled = enabled,
      label = { Text(stringResource(Res.string.formeditor_regular_expression)) },
      isError = patternError != null,
      supportingText = errorSupportingText(patternError),
      singleLine = true,
      textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = appMonospaceFontFamily()),
      modifier = Modifier.fillMaxWidth(),
    )
    if (showsCustomMessage) {
      CustomRuleMessageField(
        label = stringResource(Res.string.formeditor_custom_pattern_error_message),
        standardMessage =
          ValidationRules.standardMessage(question.type, validation, uiState.form, question.key),
        validation = validation,
        update = update,
        enabled = enabled,
      )
    }
  }
  CrossFieldComparisonEditor(uiState, question, validation, update, enabled, errors)
}

@Composable
private fun DateValidationFields(
  uiState: FormEditorUiState,
  question: EditorQuestion,
  validation: EditorValidation,
  update: ((EditorValidation) -> EditorValidation) -> Unit,
  enabled: Boolean,
  errors: ValidationFieldErrors,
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
    DateRangeFields(validation, update, enabled = enabled, errors = errors)
    StrictBoundsForValidation(validation, update, enabled)
  }
  CrossFieldComparisonEditor(uiState, question, validation, update, enabled, errors)
}
