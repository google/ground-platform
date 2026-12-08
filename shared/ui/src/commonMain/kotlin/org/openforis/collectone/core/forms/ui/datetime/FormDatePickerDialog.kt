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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.ui.DateInput
import org.openforis.collectone.core.forms.ui.FormDensity
import org.openforis.collectone.core.forms.ui.LocalFormDensity
import org.openforis.collectone.core.forms.ui.MAX_PICKER_YEAR
import org.openforis.collectone.core.forms.ui.MIN_PICKER_YEAR
import org.openforis.collectone.core.forms.ui.WEEKDAY_HEADERS
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.controls.TextButton
import org.openforis.collectone.core.forms.ui.formatShortMonthDayYear
import org.openforis.collectone.core.forms.ui.monthWeeks
import org.openforis.collectone.core.forms.ui.resources.Res
import org.openforis.collectone.core.forms.ui.resources.forms_cancel
import org.openforis.collectone.core.forms.ui.resources.forms_ok
import org.openforis.collectone.core.forms.ui.resources.forms_select_date
import org.openforis.collectone.core.forms.ui.shiftYearMonth

/**
 * Responsive calendar dialog for [DateInputWidget] that adapts its header, row heights, and touch
 * target minimums to compact viewports (such as Google Earth KML balloons) so calendar weeks never
 * overlap the weekday header or the action buttons.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FormDatePickerDialog(
  initialSelectedDate: DateInput.Valid?,
  today: DateInput.Valid,
  onDismissRequest: () -> Unit,
  onDateSelected: (DateInput.Valid) -> Unit,
) {
  var selectedDate by remember(initialSelectedDate) { mutableStateOf(initialSelectedDate) }
  var displayedYear by
    remember(initialSelectedDate, today) {
      mutableStateOf((initialSelectedDate ?: today).year.coerceIn(MIN_PICKER_YEAR, MAX_PICKER_YEAR))
    }
  var displayedMonth by
    remember(initialSelectedDate, today) {
      mutableStateOf((initialSelectedDate ?: today).month.coerceIn(1, 12))
    }
  var showYearPicker by remember { mutableStateOf(false) }
  val weeks = remember(displayedYear, displayedMonth) { monthWeeks(displayedYear, displayedMonth) }

  BasicAlertDialog(
    onDismissRequest = onDismissRequest,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    BoxWithConstraints(
      modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
      contentAlignment = Alignment.Center,
    ) {
      val metrics =
        computeDatePickerMetrics(
          isCompact =
            LocalFormDensity.current == FormDensity.COMPACT ||
              maxHeight < 480.dp ||
              maxWidth < 360.dp,
          maxHeight = maxHeight,
          weekCount = weeks.size,
        )
      DatePickerDialogSurface(
        metrics = metrics,
        maxHeight = maxHeight,
        displayedYear = displayedYear,
        displayedMonth = displayedMonth,
        selectedDate = selectedDate,
        today = today,
        weeks = weeks,
        showYearPicker = showYearPicker,
        callbacks =
          DatePickerDialogCallbacks(
            onToggleYearPicker = { showYearPicker = !showYearPicker },
            onShiftMonth = { delta ->
              val (y, m) = shiftYearMonth(displayedYear, displayedMonth, delta)
              displayedYear = y
              displayedMonth = m
            },
            onYearSelected = { year ->
              displayedYear = year
              showYearPicker = false
            },
            onDayClick = { day ->
              selectedDate = DateInput.Valid(displayedYear, displayedMonth, day)
            },
            onDismissRequest = onDismissRequest,
            onConfirm = { selectedDate?.let(onDateSelected) },
          ),
      )
    }
  }
}

private data class DatePickerMetrics(
  val isCompact: Boolean,
  val navHeight: androidx.compose.ui.unit.Dp,
  val weekdayHeight: androidx.compose.ui.unit.Dp,
  val footerHeight: androidx.compose.ui.unit.Dp,
  val rowHeight: androidx.compose.ui.unit.Dp,
)

private fun computeDatePickerMetrics(
  isCompact: Boolean,
  maxHeight: androidx.compose.ui.unit.Dp,
  weekCount: Int,
): DatePickerMetrics {
  val navHeight = if (isCompact) 34.dp else 42.dp
  val weekdayHeight = if (isCompact) 22.dp else 30.dp
  val footerHeight = if (isCompact) 34.dp else 42.dp
  val chromeHeight = (if (isCompact) 12.dp else 96.dp) + navHeight + weekdayHeight + footerHeight
  val availableGridHeight = (maxHeight - chromeHeight).coerceAtLeast(96.dp)
  val rowHeight = (availableGridHeight / weekCount).coerceIn(24.dp, if (isCompact) 32.dp else 40.dp)
  return DatePickerMetrics(
    isCompact = isCompact,
    navHeight = navHeight,
    weekdayHeight = weekdayHeight,
    footerHeight = footerHeight,
    rowHeight = rowHeight,
  )
}

private data class DatePickerDialogCallbacks(
  val onToggleYearPicker: () -> Unit,
  val onShiftMonth: (Int) -> Unit,
  val onYearSelected: (Int) -> Unit,
  val onDayClick: (Int) -> Unit,
  val onDismissRequest: () -> Unit,
  val onConfirm: () -> Unit,
)

@Composable
private fun DatePickerDialogSurface(
  metrics: DatePickerMetrics,
  maxHeight: androidx.compose.ui.unit.Dp,
  displayedYear: Int,
  displayedMonth: Int,
  selectedDate: DateInput.Valid?,
  today: DateInput.Valid,
  weeks: List<List<Int?>>,
  showYearPicker: Boolean,
  callbacks: DatePickerDialogCallbacks,
) {
  val colors = MaterialTheme.colorScheme
  val isCompact = metrics.isCompact
  CompositionLocalProvider(
    LocalMinimumInteractiveComponentSize provides if (isCompact) 0.dp else 48.dp
  ) {
    Surface(
      modifier =
        Modifier.widthIn(max = if (isCompact) 316.dp else 336.dp)
          .fillMaxWidth()
          .heightIn(max = maxHeight),
      shape = if (isCompact) MaterialTheme.shapes.large else MaterialTheme.shapes.extraLarge,
      color = colors.surfaceContainerHigh,
      tonalElevation = 6.dp,
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = if (isCompact) 6.dp else 12.dp)
      ) {
        if (!isCompact) {
          DatePickerHeadlineHeader(selectedDate)
        }
        DatePickerMonthBar(
          displayedYear = displayedYear,
          displayedMonth = displayedMonth,
          showYearPicker = showYearPicker,
          isCompact = isCompact,
          height = metrics.navHeight,
          onToggleYearPicker = callbacks.onToggleYearPicker,
          onShiftMonth = callbacks.onShiftMonth,
        )
        if (showYearPicker) {
          DatePickerYearGrid(
            displayedYear = displayedYear,
            isCompact = isCompact,
            modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
            onYearSelected = callbacks.onYearSelected,
          )
        } else {
          DatePickerWeekdayHeaderRow(isCompact = isCompact, weekdayHeight = metrics.weekdayHeight)
          DatePickerWeeksGrid(
            weeks = weeks,
            displayedYear = displayedYear,
            displayedMonth = displayedMonth,
            selectedDate = selectedDate,
            today = today,
            isCompact = isCompact,
            rowHeight = metrics.rowHeight,
            modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
            onDayClick = callbacks.onDayClick,
          )
        }
        DatePickerFooter(
          isCompact = isCompact,
          footerHeight = metrics.footerHeight,
          canConfirm = selectedDate != null,
          onDismissRequest = callbacks.onDismissRequest,
          onConfirm = callbacks.onConfirm,
        )
      }
    }
  }
}

@Composable
private fun DatePickerHeadlineHeader(selectedDate: DateInput.Valid?) {
  val colors = MaterialTheme.colorScheme
  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(
      text = stringResource(Res.string.forms_select_date),
      style = MaterialTheme.typography.labelMedium,
      color = colors.onSurfaceVariant,
    )
    Text(
      text =
        selectedDate?.let { formatShortMonthDayYear(it.year, it.month, it.day) }
          ?: stringResource(Res.string.forms_select_date),
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.Medium,
      color = colors.onSurface,
    )
  }
  HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
}

@Composable
private fun DatePickerWeekdayHeaderRow(
  isCompact: Boolean,
  weekdayHeight: androidx.compose.ui.unit.Dp,
) {
  val colors = MaterialTheme.colorScheme
  Row(
    modifier = Modifier.fillMaxWidth().height(weekdayHeight),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    WEEKDAY_HEADERS.forEach { dayInitial ->
      Box(
        modifier = Modifier.weight(1f).height(weekdayHeight),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = dayInitial,
          style =
            if (isCompact) MaterialTheme.typography.labelSmall
            else MaterialTheme.typography.bodySmall,
          color = colors.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}

@Composable
private fun DatePickerWeeksGrid(
  weeks: List<List<Int?>>,
  displayedYear: Int,
  displayedMonth: Int,
  selectedDate: DateInput.Valid?,
  today: DateInput.Valid,
  isCompact: Boolean,
  rowHeight: androidx.compose.ui.unit.Dp,
  modifier: Modifier = Modifier,
  onDayClick: (Int) -> Unit,
) {
  Column(modifier = modifier.verticalScroll(rememberScrollState())) {
    weeks.forEach { week ->
      Row(
        modifier = Modifier.fillMaxWidth().height(rowHeight),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        week.forEach { day ->
          Box(
            modifier = Modifier.weight(1f).height(rowHeight),
            contentAlignment = Alignment.Center,
          ) {
            if (day != null) {
              val isSelected =
                selectedDate?.let {
                  it.year == displayedYear && it.month == displayedMonth && it.day == day
                } == true
              val isToday =
                today.year == displayedYear && today.month == displayedMonth && today.day == day
              CalendarDayCell(
                year = displayedYear,
                month = displayedMonth,
                day = day,
                isSelected = isSelected,
                isToday = isToday,
                isCompact = isCompact,
                rowHeight = rowHeight,
                onClick = { onDayClick(day) },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DatePickerFooter(
  isCompact: Boolean,
  footerHeight: androidx.compose.ui.unit.Dp,
  canConfirm: Boolean,
  onDismissRequest: () -> Unit,
  onConfirm: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().height(footerHeight),
    horizontalArrangement = Arrangement.End,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    val buttonPadding =
      if (isCompact) PaddingValues(horizontal = 10.dp, vertical = 2.dp)
      else ButtonDefaults.TextButtonContentPadding
    val buttonTextStyle =
      if (isCompact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge
    TextButton(onClick = onDismissRequest, contentPadding = buttonPadding) {
      Text(stringResource(Res.string.forms_cancel), style = buttonTextStyle)
    }
    TextButton(onClick = onConfirm, enabled = canConfirm, contentPadding = buttonPadding) {
      Text(stringResource(Res.string.forms_ok), style = buttonTextStyle)
    }
  }
}
