/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.core.forms.ui.datetime

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.ui.FormDensity
import org.openforis.collectone.core.forms.ui.LocalFormDensity
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.controls.TextButton
import org.openforis.collectone.core.forms.ui.resources.Res
import org.openforis.collectone.core.forms.ui.resources.forms_cancel
import org.openforis.collectone.core.forms.ui.resources.forms_ok
import org.openforis.collectone.core.forms.ui.resources.forms_select_time

/** Test tag of the time picker dialog's surface. */
internal const val TIME_PICKER_DIALOG_TAG = "form-time-picker-dialog"

/** Test tag of the button that confirms the time picked in the time picker dialog. */
internal const val TIME_PICKER_CONFIRM_TAG = "form-time-picker-confirm"

/** The least room the Material clock dial needs; smaller viewports get the two number fields. */
private val TimePickerDialMinHeight: Dp = 560.dp
private val TimePickerDialMinWidth: Dp = 328.dp

/**
 * Whether the time picker dialog shows the Material clock dial (`true`) or the hour and minute
 * number fields (`false`): the dial needs a viewport of at least [TimePickerDialMinWidth] by
 * [TimePickerDialMinHeight] and the comfortable density, so compact web layouts and small embedded
 * viewports get the fields.
 */
internal fun showsTimePickerDial(density: FormDensity, maxWidth: Dp, maxHeight: Dp): Boolean =
  density != FormDensity.COMPACT &&
    maxWidth >= TimePickerDialMinWidth &&
    maxHeight >= TimePickerDialMinHeight

/**
 * Time picker dialog of [TimeInputWidget]: the Material 3 time picker, which picks hours and
 * minutes only (no seconds), in 24-hour time to match the stored XForms `time` value.
 *
 * @param initialHour hour (0..23) the picker opens on.
 * @param initialMinute minute (0..59) the picker opens on.
 * @param onTimeSelected called with the picked hour (0..23) and minute (0..59) on confirm.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FormTimePickerDialog(
  initialHour: Int,
  initialMinute: Int,
  onDismissRequest: () -> Unit,
  onTimeSelected: (hour: Int, minute: Int) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val state =
    rememberTimePickerState(
      initialHour = initialHour.coerceIn(0, 23),
      initialMinute = initialMinute.coerceIn(0, 59),
      is24Hour = true,
    )

  BasicAlertDialog(
    onDismissRequest = onDismissRequest,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    BoxWithConstraints(
      modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
      contentAlignment = Alignment.Center,
    ) {
      val showDial = showsTimePickerDial(LocalFormDensity.current, maxWidth, maxHeight)
      Surface(
        modifier =
          Modifier.widthIn(max = 336.dp).heightIn(max = maxHeight).testTag(TIME_PICKER_DIALOG_TAG),
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.surfaceContainerHigh,
        tonalElevation = 6.dp,
      ) {
        Column(
          modifier =
            Modifier.verticalScroll(rememberScrollState())
              .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 12.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          Text(
            text = stringResource(Res.string.forms_select_time),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
          )
          if (showDial) {
            TimePicker(state = state, modifier = Modifier.align(Alignment.CenterHorizontally))
          } else {
            TimeInput(state = state, modifier = Modifier.align(Alignment.CenterHorizontally))
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            TextButton(onClick = onDismissRequest) { Text(stringResource(Res.string.forms_cancel)) }
            TextButton(
              onClick = { onTimeSelected(state.hour, state.minute) },
              modifier = Modifier.testTag(TIME_PICKER_CONFIRM_TAG),
            ) {
              Text(stringResource(Res.string.forms_ok))
            }
          }
        }
      }
    }
  }
}

/** Material Design `Schedule` (clock) icon (`24x24` viewport). */
internal val TimeIcon: ImageVector by lazy {
  ImageVector.Builder(
      name = "App.Schedule",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    )
    .path(fill = SolidColor(Color.Black)) {
      moveTo(11.99f, 2f)
      curveTo(6.47f, 2f, 2f, 6.48f, 2f, 12f)
      reflectiveCurveToRelative(4.47f, 10f, 9.99f, 10f)
      curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
      reflectiveCurveTo(17.52f, 2f, 11.99f, 2f)
      close()
      moveTo(12f, 20f)
      curveToRelative(-4.42f, 0f, -8f, -3.58f, -8f, -8f)
      reflectiveCurveToRelative(3.58f, -8f, 8f, -8f)
      reflectiveCurveToRelative(8f, 3.58f, 8f, 8f)
      reflectiveCurveToRelative(-3.58f, 8f, -8f, 8f)
      close()
      moveTo(12.5f, 7f)
      horizontalLineTo(11f)
      verticalLineToRelative(6f)
      lineToRelative(5.25f, 3.15f)
      lineToRelative(0.75f, -1.23f)
      lineToRelative(-4.5f, -2.67f)
      close()
    }
    .build()
}
