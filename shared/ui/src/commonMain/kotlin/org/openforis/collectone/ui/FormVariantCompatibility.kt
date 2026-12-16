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
package org.openforis.collectone.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.engine.CompiledForm
import org.openforis.collectone.core.forms.model.ControlState
import org.openforis.collectone.core.forms.model.allControls
import org.openforis.collectone.core.forms.model.legacyControlType
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.resources.Res
import org.openforis.collectone.ui.resources.forms_incompatible_type_line
import org.openforis.collectone.ui.resources.forms_incompatible_type_location
import org.openforis.collectone.ui.resources.forms_incompatible_type_photo
import org.openforis.collectone.ui.resources.forms_incompatible_type_polygon
import org.openforis.collectone.ui.resources.forms_unsupported_question_warning
import org.openforis.collectone.ui.resources.forms_variant_google_earth
import org.openforis.collectone.ui.resources.forms_variant_incompatible_warning
import org.openforis.collectone.ui.resources.forms_variant_web

/**
 * Runtime form surface variant where a form is rendered.
 *
 * Used to gracefully skip rendering input controls that are already present in a saved survey but
 * cannot be answered on the active variant (for example, geometry and media upload questions in
 * [GOOGLE_EARTH] KML balloons).
 */
enum class FormVariant {
  /** Native/offline mobile app runner (`MobileFormRunner`), where all field types are supported. */
  MOBILE,

  /** Web dashboard / browser form runner (`CompactFormRunner`). */
  WEB,

  /** Embedded KML placemark balloon form runner (`BalloonFormScreen`) in Google Earth. */
  GOOGLE_EARTH,
}

/** Active [FormVariant] for form question cards; defaults to [FormVariant.MOBILE]. */
val LocalFormVariant = compositionLocalOf { FormVariant.MOBILE }

/**
 * Why a question cannot be answered on the active [FormVariant]: its type, whose [labelRes] is
 * displayed in [VariantIncompatibleQuestionWarning], isn't available there, or the question is
 * [UNSUPPORTED] on every variant.
 */
enum class IncompatibleQuestionType(val labelRes: StringResource?) {
  LOCATION(Res.string.forms_incompatible_type_location),
  LINE(Res.string.forms_incompatible_type_line),
  POLYGON(Res.string.forms_incompatible_type_polygon),
  PHOTO(Res.string.forms_incompatible_type_photo),

  /**
   * A question saved with a type that was removed since (a range slider, a ranking, or an upload of
   * anything other than a photo). It is shown, but can't be answered anywhere.
   */
  UNSUPPORTED(labelRes = null),
}

/**
 * The hint of [control] to show on [variant], or `null` when it has none. Outside the mobile app
 * that is the hint's web wording ([ControlState.webHint]) when the question has one.
 */
fun hintTextForVariant(control: ControlState, variant: FormVariant): String? {
  val hint = if (variant == FormVariant.MOBILE) control.hint else control.webHint ?: control.hint
  return hint?.text?.takeIf { it.isNotBlank() }
}

/**
 * Returns the [IncompatibleQuestionType] if [control] cannot be answered on [variant], or `null`
 * when [control] is compatible with [variant].
 */
fun incompatibleQuestionTypeForVariant(
  control: ControlState,
  variant: FormVariant,
): IncompatibleQuestionType? =
  incompatibleQuestionTypeForVariant(
    controlDef = control.controlDef,
    dataType = control.fieldState.dataType,
    variant = variant,
  )

/** Static variant compatibility check over a control's [ControlDef] and resolved [DataType]. */
fun incompatibleQuestionTypeForVariant(
  controlDef: ControlDef,
  dataType: DataType,
  variant: FormVariant,
): IncompatibleQuestionType? =
  when {
    controlDef.legacyControlType() != null -> IncompatibleQuestionType.UNSUPPORTED
    variant != FormVariant.GOOGLE_EARTH -> null
    dataType == DataType.DATA_TYPE_GEOPOINT -> IncompatibleQuestionType.LOCATION
    dataType == DataType.DATA_TYPE_GEOTRACE -> IncompatibleQuestionType.LINE
    dataType == DataType.DATA_TYPE_GEOSHAPE -> IncompatibleQuestionType.POLYGON
    controlDef.type == ControlType.CONTROL_TYPE_UPLOAD || dataType == DataType.DATA_TYPE_BINARY ->
      IncompatibleQuestionType.PHOTO
    else -> null
  }

/**
 * Collects the normalized relative paths of all controls in [compiledForm] that are incompatible
 * with [variant].
 */
fun collectIncompatibleFieldPaths(
  compiledForm: CompiledForm,
  variant: FormVariant,
): Set<String> {
  if (variant == FormVariant.MOBILE) return emptySet()
  val paths = linkedSetOf<String>()
  for (controlDef in compiledForm.formDef.allControls()) {
    val relative = compiledForm.relativePathOf(controlDef.field_ref)
    if (relative.isEmpty()) continue
    val isIncompatible =
      incompatibleQuestionTypeForVariant(
        controlDef = controlDef,
        dataType = compiledForm.resolveDataType(relative),
        variant = variant,
      ) != null
    if (isIncompatible) paths.add(relative)
  }
  return paths
}

/** Test tag prefix for [VariantIncompatibleQuestionWarning] banners, followed by `fieldPath`. */
const val VARIANT_INCOMPATIBLE_WARNING_TAG_PREFIX = "variant_incompatible_warning_"

/**
 * User-friendly fallback notice rendered in place of an incompatible input widget when a saved
 * survey already contains a question that cannot be answered on [variant], or anywhere.
 */
@Composable
fun VariantIncompatibleQuestionWarning(
  incompatibleType: IncompatibleQuestionType,
  variant: FormVariant,
  fieldPath: String,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val variantLabel =
    when (variant) {
      FormVariant.WEB -> stringResource(Res.string.forms_variant_web)
      FormVariant.GOOGLE_EARTH -> stringResource(Res.string.forms_variant_google_earth)
      FormVariant.MOBILE -> ""
    }
  val typeLabelRes = incompatibleType.labelRes
  val warningText =
    if (typeLabelRes == null) {
      stringResource(Res.string.forms_unsupported_question_warning)
    } else {
      stringResource(
        Res.string.forms_variant_incompatible_warning,
        stringResource(typeLabelRes),
        variantLabel,
      )
    }
  Surface(
    modifier =
      modifier.fillMaxWidth().testTag("$VARIANT_INCOMPATIBLE_WARNING_TAG_PREFIX$fieldPath"),
    shape = MaterialTheme.shapes.small,
    color = colors.tertiaryContainer,
    contentColor = colors.onTertiaryContainer,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Default.Warning,
        contentDescription = null,
        tint = colors.onTertiaryContainer,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = warningText,
        style = MaterialTheme.typography.bodySmall,
        color = colors.onTertiaryContainer,
      )
    }
  }
}
