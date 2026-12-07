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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.DateRule
import org.openforis.collectone.app.domain.model.editor.EditorValidation
import org.openforis.collectone.app.domain.model.editor.isoDateToUtcMillis
import org.openforis.collectone.app.domain.model.editor.utcMillisToIsoDate
import org.openforis.collectone.app.domain.validation.rules.ValidationField
import org.openforis.collectone.app.ui.text.isoDateText
import org.openforis.collectone.core.forms.ui.controls.Checkbox
import org.openforis.collectone.core.forms.ui.controls.IconButton
import org.openforis.collectone.core.forms.ui.controls.TextButton
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_cancel
import org.openforis.collectone.web.resources.formeditor_clear_field
import org.openforis.collectone.web.resources.formeditor_earliest_date
import org.openforis.collectone.web.resources.formeditor_latest_date
import org.openforis.collectone.web.resources.formeditor_not_set
import org.openforis.collectone.web.resources.formeditor_ok
import org.openforis.collectone.web.resources.formeditor_pick_field
import org.openforis.collectone.web.resources.formeditor_strict_max
import org.openforis.collectone.web.resources.formeditor_strict_min
import org.openforis.collectone.web.ui.formeditor.text

// ---------------------------------------------------------------------------------------------
// Properties panel
// ---------------------------------------------------------------------------------------------

@Composable
internal fun StrictBoundsForValidation(
  validation: EditorValidation,
  update: ((EditorValidation) -> EditorValidation) -> Unit,
  enabled: Boolean,
) {
  if (validation.min.isNotBlank() || validation.max.isNotBlank()) {
    StrictBoundsRow(
      hasMin = validation.min.isNotBlank(),
      hasMax = validation.max.isNotBlank(),
      minExclusive = validation.minExclusive,
      maxExclusive = validation.maxExclusive,
      onMinExclusiveChange = { v -> update { it.copy(minExclusive = v) } },
      onMaxExclusiveChange = { v -> update { it.copy(maxExclusive = v) } },
      enabled = enabled,
    )
  }
}

@Composable
private fun StrictBoundsRow(
  hasMin: Boolean,
  hasMax: Boolean,
  minExclusive: Boolean,
  maxExclusive: Boolean,
  onMinExclusiveChange: (Boolean) -> Unit,
  onMaxExclusiveChange: (Boolean) -> Unit,
  enabled: Boolean,
) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    if (hasMin) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
          checked = minExclusive,
          onCheckedChange = onMinExclusiveChange,
          enabled = enabled,
        )
        Text(
          text = stringResource(Res.string.formeditor_strict_min),
          style = MaterialTheme.typography.bodySmall,
        )
      }
    }
    if (hasMax) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
          checked = maxExclusive,
          onCheckedChange = onMaxExclusiveChange,
          enabled = enabled,
        )
        Text(
          text = stringResource(Res.string.formeditor_strict_max),
          style = MaterialTheme.typography.bodySmall,
        )
      }
    }
  }
}

/**
 * Earliest / latest date for [DateRule.BETWEEN], chosen with M3 date pickers. Values are stored as
 * ISO `YYYY-MM-DD` (what XForms `date()` expects) and shown in a friendly format.
 */
@Composable
internal fun DateRangeFields(
  validation: EditorValidation,
  update: ((EditorValidation) -> EditorValidation) -> Unit,
  enabled: Boolean = true,
  errors: ValidationFieldErrors = ValidationFieldErrors.None,
) {
  val minMillis = isoDateToUtcMillis(validation.min)
  val maxMillis = isoDateToUtcMillis(validation.max)
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    DatePickerField(
      label = stringResource(Res.string.formeditor_earliest_date),
      iso = validation.min,
      // Keep earliest ≤ latest.
      isSelectable = { maxMillis == null || it <= maxMillis },
      onPick = { v -> update { it.copy(min = v) } },
      enabled = enabled,
      error = errors[ValidationField.MIN],
    )
    DatePickerField(
      label = stringResource(Res.string.formeditor_latest_date),
      iso = validation.max,
      isSelectable = { minMillis == null || it >= minMillis },
      onPick = { v -> update { it.copy(max = v) } },
      enabled = enabled,
      error = errors[ValidationField.MAX],
    )
  }
}

/**
 * Read-only field showing [iso] in the user's language, e.g. "Mar 5, 2026"; the calendar icon opens
 * a [DatePickerDialog] and the clear icon unsets the date. [onPick] receives ISO `YYYY-MM-DD`, or
 * "" when cleared.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickerField(
  label: String,
  iso: String,
  isSelectable: (utcMillis: Long) -> Boolean,
  onPick: (String) -> Unit,
  enabled: Boolean = true,
  error: String? = null,
) {
  var open by remember { mutableStateOf(false) }
  OutlinedTextField(
    value = if (iso.isEmpty()) "" else isoDateText(iso).resolve(),
    onValueChange = {},
    readOnly = true,
    enabled = enabled,
    isError = error != null,
    supportingText = errorSupportingText(error),
    singleLine = true,
    label = { Text(label) },
    placeholder = { Text(stringResource(Res.string.formeditor_not_set)) },
    trailingIcon =
      if (enabled) {
        {
          Row {
            if (iso.isNotEmpty()) {
              IconButton(onClick = { onPick("") }) {
                Icon(
                  Icons.Outlined.Close,
                  contentDescription = stringResource(Res.string.formeditor_clear_field, label),
                )
              }
            }
            IconButton(onClick = { open = true }) {
              Icon(
                Icons.Outlined.DateRange,
                contentDescription = stringResource(Res.string.formeditor_pick_field, label),
              )
            }
          }
        }
      } else {
        null
      },
    modifier = Modifier.fillMaxWidth(),
  )
  if (open && enabled) {
    val pickerState =
      rememberDatePickerState(
        initialSelectedDateMillis = isoDateToUtcMillis(iso),
        selectableDates =
          object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = isSelectable(utcTimeMillis)
          },
      )
    DatePickerDialog(
      onDismissRequest = { open = false },
      confirmButton = {
        TextButton(
          onClick = {
            // DatePicker reports the selection as UTC midnight of the chosen day.
            pickerState.selectedDateMillis?.let { onPick(utcMillisToIsoDate(it)) }
            open = false
          },
          enabled = pickerState.selectedDateMillis != null,
        ) {
          Text(stringResource(Res.string.formeditor_ok))
        }
      },
      dismissButton = {
        TextButton(onClick = { open = false }) {
          Text(stringResource(Res.string.formeditor_cancel))
        }
      },
    ) {
      DatePicker(state = pickerState)
    }
  }
}

/**
 * A pair of side-by-side fields editing [EditorValidation.min] and [EditorValidation.max], each in
 * its error state with the text under it when [errors] has an issue for it.
 */
@Composable
internal fun MinMaxFields(
  minLabel: String,
  maxLabel: String,
  validation: EditorValidation,
  update: ((EditorValidation) -> EditorValidation) -> Unit,
  enabled: Boolean = true,
  errors: ValidationFieldErrors = ValidationFieldErrors.None,
) {
  val minError = errors[ValidationField.MIN]
  val maxError = errors[ValidationField.MAX]
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    OutlinedTextField(
      value = validation.min,
      onValueChange = { v -> update { it.copy(min = v.trim()) } },
      enabled = enabled,
      label = { Text(minLabel) },
      isError = minError != null,
      supportingText = errorSupportingText(minError),
      singleLine = true,
      modifier = Modifier.weight(1f),
    )
    OutlinedTextField(
      value = validation.max,
      onValueChange = { v -> update { it.copy(max = v.trim()) } },
      enabled = enabled,
      label = { Text(maxLabel) },
      isError = maxError != null,
      supportingText = errorSupportingText(maxError),
      singleLine = true,
      modifier = Modifier.weight(1f),
    )
  }
}
