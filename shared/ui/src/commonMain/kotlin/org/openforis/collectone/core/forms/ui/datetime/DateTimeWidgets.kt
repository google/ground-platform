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
package org.openforis.collectone.core.forms.ui.datetime

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.model.FieldState
import org.openforis.collectone.core.forms.temporal.formatIsoInstant
import org.openforis.collectone.core.forms.ui.COMPACT_TEXT_FIELD_MIN_HEIGHT
import org.openforis.collectone.core.forms.ui.DateInput
import org.openforis.collectone.core.forms.ui.FormOutlinedTextField
import org.openforis.collectone.core.forms.ui.FormRunnerViewModel
import org.openforis.collectone.core.forms.ui.FormUiText
import org.openforis.collectone.core.forms.ui.controls.Button
import org.openforis.collectone.core.forms.ui.controls.FilledTonalButton
import org.openforis.collectone.core.forms.ui.controls.IconButton
import org.openforis.collectone.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.core.forms.ui.daysInMonth
import org.openforis.collectone.core.forms.ui.formatIsoDate
import org.openforis.collectone.core.forms.ui.formatTimeOfDay
import org.openforis.collectone.core.forms.ui.isCompactDensity
import org.openforis.collectone.core.forms.ui.parseDateInput
import org.openforis.collectone.core.forms.ui.resolve
import org.openforis.collectone.core.forms.ui.resources.Res
import org.openforis.collectone.core.forms.ui.resources.forms_capture_timestamp
import org.openforis.collectone.core.forms.ui.resources.forms_clear_date
import org.openforis.collectone.core.forms.ui.resources.forms_clear_time
import org.openforis.collectone.core.forms.ui.resources.forms_date_placeholder
import org.openforis.collectone.core.forms.ui.resources.forms_no_timestamp
import org.openforis.collectone.core.forms.ui.resources.forms_now
import org.openforis.collectone.core.forms.ui.resources.forms_select_date
import org.openforis.collectone.core.forms.ui.resources.forms_select_time
import org.openforis.collectone.core.forms.ui.utcMillisToCivilDate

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
        parseError = applyParsedDateInput(raw, path, controller)
      },
      modifier = Modifier.fillMaxWidth(),
      singleLine = true,
      isError = parseError != null,
      placeholder = { Text(stringResource(Res.string.forms_date_placeholder)) },
      trailingIcon = {
        DateTrailingIcons(
          hasText = text.isNotEmpty(),
          onClear = {
            text = ""
            parseError = null
            controller.clearField(path)
          },
          onOpenPicker = { showDatePicker = true },
        )
      },
    )
    parseError?.let { error ->
      Text(
        text = error.resolve(),
        style = MaterialTheme.typography.labelSmall.copy(color = colors.error),
      )
    }
  }

  if (showDatePicker) {
    val today = utcMillisToCivilDate(controller.session.environment.localClockEpochMillis())
    FormDatePickerDialog(
      initialSelectedDate = dateProto.toValidDateInput(),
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

private fun applyParsedDateInput(
  raw: String,
  path: String,
  controller: FormRunnerViewModel,
): FormUiText? =
  when (val parsed = parseDateInput(raw)) {
    is DateInput.Empty -> {
      controller.clearField(path)
      null
    }
    is DateInput.Invalid -> parsed.message
    is DateInput.Valid -> {
      controller.updateDate(path, parsed.year, parsed.month, parsed.day)
      null
    }
  }

private fun com.google.type.Date?.toValidDateInput(): DateInput.Valid? {
  val date = this ?: return null
  val validYearAndMonth = date.year > 0 && date.month in 1..12
  return if (validYearAndMonth && date.day in 1..daysInMonth(date.year, date.month)) {
    DateInput.Valid(date.year, date.month, date.day)
  } else {
    null
  }
}

@Composable
private fun DateTrailingIcons(
  hasText: Boolean,
  onClear: () -> Unit,
  onOpenPicker: () -> Unit,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    if (hasText) {
      IconButton(onClick = onClear) {
        Icon(
          imageVector = Icons.Default.Close,
          contentDescription = stringResource(Res.string.forms_clear_date),
        )
      }
    }
    IconButton(onClick = onOpenPicker) {
      Icon(
        imageVector = Icons.Default.DateRange,
        contentDescription = stringResource(Res.string.forms_select_date),
      )
    }
  }
}

/**
 * Time question (`type="time"`): a field showing the answer that opens the Material 3 time picker
 * ([FormTimePickerDialog]) when tapped, so collectors never type the colons, next to a "Now"
 * button.
 *
 * Collectors pick hours and minutes only; a picked or "Now" time is stored with zero seconds. An
 * existing answer that has seconds (from another XForms tool, or an earlier app version) is shown
 * with them and keeps them until the collector picks a new time.
 */
@Composable
internal fun TimeInputWidget(
  path: String,
  fieldState: FieldState,
  controller: FormRunnerViewModel,
) {
  val timeProto = fieldState.value?.scalar_value?.time_value
  val formatted = timeProto?.let { formatTimeOfDay(it.hours, it.minutes, it.seconds) }
  var showTimePicker by remember(path) { mutableStateOf(false) }

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    TimeFieldCard(
      formatted = formatted,
      onOpenPicker = { showTimePicker = true },
      onClear = { controller.clearField(path) },
      modifier = Modifier.weight(1f),
    )
    FilledTonalButton(
      onClick = {
        // The local time of day, not UTC's, to the minute.
        val localSeconds = controller.session.environment.localClockEpochMillis().floorDiv(1000L)
        val (hours, minutes) = hourAndMinuteOfDay(localSeconds)
        controller.updateTime(path, hours, minutes)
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

  if (showTimePicker) {
    val (nowHour, nowMinute) =
      hourAndMinuteOfDay(controller.session.environment.localClockEpochMillis().floorDiv(1000L))
    FormTimePickerDialog(
      initialHour = timeProto?.hours ?: nowHour,
      initialMinute = timeProto?.minutes ?: nowMinute,
      onDismissRequest = { showTimePicker = false },
      onTimeSelected = { hour, minute ->
        controller.updateTime(path, hour, minute)
        showTimePicker = false
      },
    )
  }
}

@Composable
private fun TimeFieldCard(
  formatted: String?,
  onOpenPicker: () -> Unit,
  onClear: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val selectTimeLabel = stringResource(Res.string.forms_select_time)
  OutlinedCard(
    onClick = onOpenPicker,
    modifier = modifier.testTag(TIME_FIELD_TAG),
    shape = OutlinedTextFieldDefaults.shape,
    colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
    border = BorderStroke(1.dp, colors.outline),
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = if (isCompactDensity()) COMPACT_TEXT_FIELD_MIN_HEIGHT else 56.dp)
          .padding(start = 16.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = formatted ?: selectTimeLabel,
        style =
          if (isCompactDensity()) MaterialTheme.typography.bodyMedium
          else MaterialTheme.typography.bodyLarge,
        color = if (formatted != null) colors.onSurface else colors.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      if (formatted != null) {
        IconButton(onClick = onClear) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = stringResource(Res.string.forms_clear_time),
          )
        }
      }
      Icon(
        imageVector = TimeIcon,
        // With an answer the field's text is the time, so the icon names the action.
        contentDescription = if (formatted != null) selectTimeLabel else null,
        tint = colors.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 12.dp).size(24.dp),
      )
    }
  }
}

/** Test tag of the field of a time question that opens the time picker. */
internal const val TIME_FIELD_TAG = "form-time-field"

/** The hour (0..23) and minute (0..59) of the day at [epochSeconds], dropping the seconds. */
internal fun hourAndMinuteOfDay(epochSeconds: Long): Pair<Int, Int> {
  val secondOfDay = epochSeconds.mod(86400L)
  return (secondOfDay / 3600L).toInt() to ((secondOfDay % 3600L) / 60L).toInt()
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
