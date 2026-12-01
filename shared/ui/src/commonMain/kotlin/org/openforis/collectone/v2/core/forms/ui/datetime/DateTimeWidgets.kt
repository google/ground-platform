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
package org.openforis.collectone.v2.core.forms.ui.datetime

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.forms.model.FieldState
import org.openforis.collectone.v2.core.forms.temporal.formatIsoInstant
import org.openforis.collectone.v2.core.forms.ui.DateInput
import org.openforis.collectone.v2.core.forms.ui.FormOutlinedTextField
import org.openforis.collectone.v2.core.forms.ui.FormRunnerViewModel
import org.openforis.collectone.v2.core.forms.ui.FormUiText
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.core.forms.ui.controls.FilledTonalButton
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.daysInMonth
import org.openforis.collectone.v2.core.forms.ui.formatIsoDate
import org.openforis.collectone.v2.core.forms.ui.parseDateInput
import org.openforis.collectone.v2.core.forms.ui.resolve
import org.openforis.collectone.v2.core.forms.ui.resources.Res
import org.openforis.collectone.v2.core.forms.ui.resources.forms_capture_timestamp
import org.openforis.collectone.v2.core.forms.ui.resources.forms_clear_date
import org.openforis.collectone.v2.core.forms.ui.resources.forms_date_placeholder
import org.openforis.collectone.v2.core.forms.ui.resources.forms_no_timestamp
import org.openforis.collectone.v2.core.forms.ui.resources.forms_now
import org.openforis.collectone.v2.core.forms.ui.resources.forms_select_date
import org.openforis.collectone.v2.core.forms.ui.resources.forms_time_placeholder
import org.openforis.collectone.v2.core.forms.ui.utcMillisToCivilDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateInputWidget(
  path: String,
  fieldState: FieldState,
  controller: FormRunnerViewModel,
) {
  val colors = MaterialTheme.colorScheme
  val focusManager = LocalFocusManager.current
  val dateProto = fieldState.value?.scalar_value?.date_value
  val formatted =
    if (dateProto != null && dateProto.year > 0) {
      formatIsoDate(dateProto.year, dateProto.month, dateProto.day)
    } else {
      ""
    }
  var text by remember(path) { mutableStateOf(formatted) }
  var parseError by remember(path) { mutableStateOf<FormUiText?>(null) }
  var showDatePicker by remember(path) { mutableStateOf(false) }

  LaunchedEffect(path, formatted) {
    val currentParsed = parseDateInput(text)
    if (formatted.isEmpty() && text.isNotEmpty() && parseError == null) {
      text = ""
    } else if (
      formatted.isNotEmpty() &&
        (currentParsed as? DateInput.Valid)?.let { formatIsoDate(it.year, it.month, it.day) } !=
          formatted
    ) {
      text = formatted
      parseError = null
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    FormOutlinedTextField(
      value = text,
      onValueChange = { raw ->
        text = raw
        when (val parsed = parseDateInput(raw)) {
          is DateInput.Empty -> {
            parseError = null
            controller.clearField(path)
          }
          is DateInput.Invalid -> {
            parseError = parsed.message
          }
          is DateInput.Valid -> {
            parseError = null
            controller.updateDate(path, parsed.year, parsed.month, parsed.day)
          }
        }
      },
      modifier = Modifier.fillMaxWidth(),
      singleLine = true,
      isError = parseError != null,
      placeholder = { Text(stringResource(Res.string.forms_date_placeholder)) },
      trailingIcon = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (text.isNotEmpty()) {
            IconButton(
              onClick = {
                text = ""
                parseError = null
                controller.clearField(path)
              }
            ) {
              Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(Res.string.forms_clear_date),
              )
            }
          }
          IconButton(onClick = { showDatePicker = true }) {
            Icon(
              imageVector = Icons.Default.DateRange,
              contentDescription = stringResource(Res.string.forms_select_date),
            )
          }
        }
      },
    )
    if (parseError != null) {
      Text(
        text = parseError?.resolve() ?: "",
        style = MaterialTheme.typography.labelSmall.copy(color = colors.error),
      )
    }
  }

  if (showDatePicker) {
    val initialSelectedDate =
      if (
        dateProto != null &&
          dateProto.year > 0 &&
          dateProto.month in 1..12 &&
          dateProto.day in 1..daysInMonth(dateProto.year, dateProto.month)
      ) {
        DateInput.Valid(dateProto.year, dateProto.month, dateProto.day)
      } else {
        null
      }
    val today = utcMillisToCivilDate(controller.session.environment.localClockEpochMillis())
    FormDatePickerDialog(
      initialSelectedDate = initialSelectedDate,
      today = today,
      onDismissRequest = { showDatePicker = false },
      onDateSelected = { picked ->
        text = formatIsoDate(picked.year, picked.month, picked.day)
        parseError = null
        focusManager.clearFocus()
        controller.updateDate(path, picked.year, picked.month, picked.day)
        showDatePicker = false
      },
    )
  }
}

@Composable
internal fun TimeInputWidget(
  path: String,
  fieldState: FieldState,
  controller: FormRunnerViewModel,
) {
  val timeProto = fieldState.value?.scalar_value?.time_value
  val formatted =
    if (timeProto != null) {
      "${timeProto.hours.toString().padStart(2, '0')}:${timeProto.minutes.toString().padStart(2, '0')}:${timeProto.seconds.toString().padStart(2, '0')}"
    } else {
      ""
    }
  var text by remember(path, formatted) { mutableStateOf(formatted) }

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    FormOutlinedTextField(
      value = text,
      onValueChange = { raw ->
        text = raw
        val parts = raw.trim().split(':')
        if (parts.size in 2..3) {
          val h = parts[0].toIntOrNull()
          val m = parts[1].toIntOrNull()
          val s = parts.getOrNull(2)?.toIntOrNull() ?: 0
          if (h != null && m != null && h in 0..23 && m in 0..59 && s in 0..59) {
            controller.updateTime(path, h, m, s)
          }
        } else if (raw.isBlank()) {
          controller.clearField(path)
        }
      },
      modifier = Modifier.weight(1f),
      singleLine = true,
      placeholder = { Text(stringResource(Res.string.forms_time_placeholder)) },
    )
    FilledTonalButton(
      onClick = {
        // The local time of day, not UTC's.
        val localSeconds = controller.session.environment.localClockEpochMillis().floorDiv(1000L)
        val totalSec = localSeconds.mod(86400L)
        val hours = (totalSec / 3600L).toInt()
        val minutes = ((totalSec % 3600L) / 60L).toInt()
        val seconds = (totalSec % 60L).toInt()
        controller.updateTime(path, hours, minutes, seconds)
      }
    ) {
      Text(
        stringResource(Res.string.forms_now),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        softWrap = false,
      )
    }
  }
}

@Composable
internal fun TimestampInputWidget(
  path: String,
  fieldState: FieldState,
  controller: FormRunnerViewModel,
) {
  val colors = MaterialTheme.colorScheme
  val ts = fieldState.value?.scalar_value?.timestamp_value
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = ts?.let(::formatIsoInstant) ?: stringResource(Res.string.forms_no_timestamp),
      style =
        MaterialTheme.typography.bodyMedium.copy(
          color = if (ts != null) colors.onSurface else colors.onSurfaceVariant
        ),
      modifier = Modifier.weight(1f),
    )
    Button(
      onClick = {
        val epochSeconds = controller.session.environment.clockEpochMillis() / 1000L
        controller.updateTimestamp(path, epochSeconds)
      }
    ) {
      Text(
        stringResource(Res.string.forms_capture_timestamp),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        softWrap = false,
      )
    }
  }
}
