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
package org.openforis.collectone.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.DataType

/**
 * How the host lays out a question whose main content is immersive (a map): the question gets a
 * bounded height instead of a scrolling page, so the immersive content takes all the height the
 * rest of the question leaves, and reaches both screen edges by drawing [horizontalBleed] past the
 * host's side margins.
 */
data class ImmersiveQuestionLayout(val horizontalBleed: Dp)

/**
 * The [ImmersiveQuestionLayout] of the question being composed, or `null` (the default) when the
 * question sits in a scrolling page and its content keeps its own fixed size.
 */
val LocalImmersiveQuestionLayout = compositionLocalOf<ImmersiveQuestionLayout?> { null }

/**
 * Whether [step] is a single question whose input is a map the collector works on (`geopoint`,
 * `geotrace`, or `geoshape`), which the mobile runner shows filling the screen. Read-only questions
 * and question types the [variant] can't collect show no map.
 */
fun isImmersiveQuestionStep(
  step: FormWizardStep,
  variant: FormVariant = FormVariant.MOBILE,
): Boolean {
  val control = (step as? FormWizardStep.QuestionStep)?.control ?: return false
  val isInput =
    control.controlDef.type == ControlType.CONTROL_TYPE_INPUT ||
      control.controlDef.type == ControlType.CONTROL_TYPE_UNSPECIFIED
  val isGeometry =
    when (control.fieldState.dataType) {
      DataType.DATA_TYPE_GEOPOINT,
      DataType.DATA_TYPE_GEOTRACE,
      DataType.DATA_TYPE_GEOSHAPE -> true
      else -> false
    }
  return isInput &&
    isGeometry &&
    !control.fieldState.isReadOnly &&
    incompatibleQuestionTypeForVariant(control, variant) == null
}

/** Lays the content out [bleed] wider on each side than the width its parent offers. */
internal fun Modifier.horizontalBleed(bleed: Dp): Modifier = layout { measurable, constraints ->
  val bleedPx = bleed.roundToPx()
  val width = constraints.maxWidth + 2 * bleedPx
  val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
  layout(constraints.maxWidth, placeable.height) { placeable.place(-bleedPx, 0) }
}
