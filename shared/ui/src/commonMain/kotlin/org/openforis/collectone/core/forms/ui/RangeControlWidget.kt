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
package org.openforis.collectone.core.forms.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import openforis.collectone.v1.forms.DataType
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.model.ComponentState
import org.openforis.collectone.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.core.forms.ui.controls.Slider
import org.openforis.collectone.core.forms.ui.resources.Res
import org.openforis.collectone.core.forms.ui.resources.forms_range_max
import org.openforis.collectone.core.forms.ui.resources.forms_range_min
import org.openforis.collectone.core.forms.ui.resources.forms_range_selected

private data class RangeSpec(val min: Double, val max: Double, val step: Double)

private fun resolveRangeSpec(control: ComponentState.ControlState): RangeSpec {
  val rangeCfg = control.controlDef.range_config
  val min = rangeCfg?.start ?: 0.0
  val max = (rangeCfg?.end ?: 100.0).let { if (it <= min) min + 10.0 else it }
  val step = (rangeCfg?.step ?: 1.0).let { if (it <= 0.0) 1.0 else it }
  return RangeSpec(min = min, max = max, step = step)
}

private fun currentRangeValue(control: ComponentState.ControlState, fallback: Double): Double {
  val scalar = control.fieldState.value?.scalar_value
  return scalar?.double_value
    ?: scalar?.int64_value?.toDouble()
    ?: scalar?.int32_value?.toDouble()
    ?: fallback
}

private fun applyRangeValue(
  control: ComponentState.ControlState,
  controller: FormRunnerViewModel,
  spec: RangeSpec,
  nextVal: Double,
) {
  val snapped =
    (spec.min + ((nextVal - spec.min) / spec.step).roundToInt() * spec.step).coerceIn(
      spec.min,
      spec.max,
    )
  val path = control.canonicalPath
  if (
    control.fieldState.dataType == DataType.TYPE_INT32 ||
      control.fieldState.dataType == DataType.TYPE_INT64
  ) {
    controller.updateInt(path, snapped.roundToInt())
  } else {
    controller.updateDouble(path, (snapped * 1000.0).roundToInt() / 1000.0)
  }
}

@Composable
internal fun RangeControlWidget(
  control: ComponentState.ControlState,
  controller: FormRunnerViewModel,
) {
  val colors = MaterialTheme.colorScheme
  val spec = resolveRangeSpec(control)
  val currentVal = currentRangeValue(control, spec.min)

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = stringResource(Res.string.forms_range_min, spec.min.toString()),
        style = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant),
      )
      TonalBadge(
        text = stringResource(Res.string.forms_range_selected, currentVal.toString()),
        tone = BadgeTone.PRIMARY,
      )
      Text(
        text = stringResource(Res.string.forms_range_max, spec.max.toString()),
        style = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant),
      )
    }
    Slider(
      value = currentVal.toFloat().coerceIn(spec.min.toFloat(), spec.max.toFloat()),
      onValueChange = { applyRangeValue(control, controller, spec, it.toDouble()) },
      valueRange = spec.min.toFloat()..spec.max.toFloat(),
      thumbWidth = RangeThumbWidth,
    )
    // Like the number fields, the compact web layout relies on the slider alone.
    if (showNumericSteppers(LocalFormDensity.current)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        OutlinedButton(
          onClick = { applyRangeValue(control, controller, spec, currentVal - spec.step) }
        ) {
          Text("- ${spec.step}", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
        }
        OutlinedButton(
          onClick = { applyRangeValue(control, controller, spec, currentVal + spec.step) }
        ) {
          Text("+ ${spec.step}", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
        }
      }
    }
  }
}

/**
 * Width of the handle collectors drag on a range question: three times the Material default, so it
 * is easier to see and grab with a thumb.
 */
internal val RangeThumbWidth = 12.dp
