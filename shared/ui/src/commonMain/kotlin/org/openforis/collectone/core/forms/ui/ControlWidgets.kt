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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import openforis.collectone.v1.forms.ControlType
import openforis.collectone.v1.forms.DataType
import openforis.collectone.v1.forms.GeoPoint
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.model.ComponentState
import org.openforis.collectone.core.forms.model.FieldState
import org.openforis.collectone.core.forms.model.ValidationStatus
import org.openforis.collectone.core.forms.ui.choice.BooleanInputWidget
import org.openforis.collectone.core.forms.ui.choice.RankControlWidget
import org.openforis.collectone.core.forms.ui.choice.SelectMultipleWidget
import org.openforis.collectone.core.forms.ui.choice.SelectOneWidget
import org.openforis.collectone.core.forms.ui.controls.Card
import org.openforis.collectone.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.datetime.DateInputWidget
import org.openforis.collectone.core.forms.ui.datetime.TimeInputWidget
import org.openforis.collectone.core.forms.ui.datetime.TimestampInputWidget
import org.openforis.collectone.core.forms.ui.geo.GeoGeometryDrawingWidget
import org.openforis.collectone.core.forms.ui.geo.GeoPointInputWidget
import org.openforis.collectone.core.forms.ui.media.MediaCaptureWidget
import org.openforis.collectone.core.forms.ui.resources.Res
import org.openforis.collectone.core.forms.ui.resources.forms_badge_calculated
import org.openforis.collectone.core.forms.ui.resources.forms_badge_read_only
import org.openforis.collectone.core.forms.ui.resources.forms_hide_guidance
import org.openforis.collectone.core.forms.ui.resources.forms_required_label
import org.openforis.collectone.core.forms.ui.resources.forms_show_guidance

/**
 * Renders a single [ComponentState.ControlState] as a mobile question: its label, hint, guidance,
 * input, and errors, directly on the page (no container of its own) and as wide as the page allows.
 *
 * Under a [LocalImmersiveQuestionLayout], the caller bounds the question's height through
 * [modifier] and the input takes all the height the rest of the question leaves.
 */
@Composable
fun QuestionControlCard(
  control: ComponentState.ControlState,
  controller: FormRunnerViewModel,
  showValidationErrors: Boolean,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val fieldState = control.fieldState
  val variant = LocalFormVariant.current
  val incompatibleType = incompatibleQuestionTypeForVariant(control, variant)
  val labelText =
    control.label?.text?.takeIf { it.isNotBlank() } ?: control.canonicalPath.substringAfterLast('/')
  val hintText = control.hint?.text?.takeIf { it.isNotBlank() }
  val guidanceText =
    control.label?.guidanceText?.takeIf { it.isNotBlank() }
      ?: control.hint?.guidanceText?.takeIf { it.isNotBlank() }
  var isGuidanceExpanded by remember(control.canonicalPath) { mutableStateOf(false) }
  var hasFocus by remember(control.canonicalPath) { mutableStateOf(false) }
  var hasBlurred by remember(control.canonicalPath) { mutableStateOf(false) }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .onFocusChanged {
          if (hasFocus && !it.hasFocus) hasBlurred = true
          hasFocus = it.hasFocus
        }
        .padding(vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Top metadata badges (read-only / calculated). Required questions use an inline asterisk (*)
    // on the title rather than a red top chip.
    if (fieldState.isCalculated || fieldState.isReadOnly) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (fieldState.isCalculated) {
          TonalBadge(
            text = stringResource(Res.string.forms_badge_calculated),
            tone = BadgeTone.TERTIARY,
          )
        } else if (fieldState.isReadOnly) {
          TonalBadge(
            text = stringResource(Res.string.forms_badge_read_only),
            tone = BadgeTone.NEUTRAL,
          )
        }
      }
    }

    // Primary Question Prompt Label
    Row(verticalAlignment = Alignment.Top) {
      Text(
        text =
          if (fieldState.isRequired && incompatibleType == null) {
            stringResource(Res.string.forms_required_label, labelText)
          } else {
            labelText
          },
        style =
          MaterialTheme.typography.titleMedium.copy(
            fontWeight = FontWeight.Bold,
            color = colors.onSurface,
            lineHeight = 22.sp,
          ),
        modifier = Modifier.weight(1f),
      )
    }

    // Secondary Helper Hint
    if (hintText != null) {
      Text(
        text = hintText,
        style =
          MaterialTheme.typography.bodyMedium.copy(
            color = colors.onSurfaceVariant,
            lineHeight = 20.sp,
          ),
      )
    }

    // Expandable Guidance Hint
    if (guidanceText != null) {
      Surface(
        onClick = { isGuidanceExpanded = !isGuidanceExpanded },
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = colors.secondaryContainer,
        contentColor = colors.onSecondaryContainer,
      ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector =
                if (isGuidanceExpanded) Icons.Default.KeyboardArrowUp
                else Icons.Default.KeyboardArrowDown,
              contentDescription = null,
              tint = colors.onSecondaryContainer,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text =
                stringResource(
                  if (isGuidanceExpanded) Res.string.forms_hide_guidance
                  else Res.string.forms_show_guidance
                ),
              style =
                MaterialTheme.typography.labelMedium.copy(
                  fontWeight = FontWeight.SemiBold,
                  color = colors.onSecondaryContainer,
                ),
            )
          }
          if (isGuidanceExpanded) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = guidanceText,
              style = MaterialTheme.typography.bodySmall.copy(color = colors.onSecondaryContainer),
            )
          }
        }
      }
    }

    // Media Attachment Indicators (if present on label)
    val media = control.label?.media
    if (media != null) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (media.image_uri.isNotBlank()) {
          TonalBadge(media.image_uri, BadgeTone.PRIMARY)
        }
        if (media.big_image_uri.isNotBlank()) {
          TonalBadge(media.big_image_uri, BadgeTone.PRIMARY)
        }
        if (media.audio_uri.isNotBlank()) {
          TonalBadge(media.audio_uri, BadgeTone.SECONDARY)
        }
        if (media.video_uri.isNotBlank()) {
          TonalBadge(media.video_uri, BadgeTone.TERTIARY)
        }
      }
    }

    // Interactive Control Widget (or variant-incompatibility fallback warning)
    if (incompatibleType != null) {
      VariantIncompatibleQuestionWarning(
        incompatibleType = incompatibleType,
        variant = variant,
        fieldPath = control.canonicalPath,
      )
    } else if (LocalImmersiveQuestionLayout.current != null) {
      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        ControlWidget(control = control, controller = controller)
      }
    } else {
      ControlWidget(control = control, controller = controller)
    }

    // Validation Error Banner (shown on blur or Next/Submit rather than on every keystroke)
    val status = fieldState.validationStatus
    if (
      status is ValidationStatus.Invalid &&
        (showValidationErrors || (hasBlurred && !hasFocus && !fieldState.isEmpty))
    ) {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors =
          CardDefaults.cardColors(
            containerColor = colors.errorContainer,
            contentColor = colors.onErrorContainer,
          ),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          status.errors.forEach { err ->
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = colors.onErrorContainer,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = err.message,
                style =
                  MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onErrorContainer,
                  ),
              )
            }
          }
        }
      }
    }
  }
}

/** Dispatches to the appropriate multiplatform widget for [control]. */
@Composable
fun ControlWidget(control: ComponentState.ControlState, controller: FormRunnerViewModel) {
  val fieldState = control.fieldState
  if (fieldState.isReadOnly) {
    ReadOnlyValueBox(fieldState)
    return
  }

  when (control.controlDef.type) {
    ControlType.CONTROL_SELECT_ONE -> SelectOneWidget(control = control, controller = controller)
    ControlType.CONTROL_SELECT_MULTIPLE ->
      SelectMultipleWidget(control = control, controller = controller)
    ControlType.CONTROL_RANGE -> RangeControlWidget(control = control, controller = controller)
    ControlType.CONTROL_RANK -> RankControlWidget(control = control, controller = controller)
    ControlType.CONTROL_UPLOAD -> MediaCaptureWidget(control = control, controller = controller)
    ControlType.CONTROL_TRIGGER -> TriggerControlWidget(control = control, controller = controller)
    ControlType.CONTROL_INPUT,
    ControlType.CONTROL_TYPE_UNSPECIFIED ->
      InputByDataTypeWidget(control = control, controller = controller)
  }
}

@Composable
private fun ReadOnlyValueBox(fieldState: FieldState) {
  val colors = MaterialTheme.colorScheme
  OutlinedCard(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.outlinedCardColors(containerColor = colors.surfaceContainer),
  ) {
    Box(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
      Text(
        text = fieldValueDisplayText(fieldState.value, fieldState.dataType),
        style =
          MaterialTheme.typography.bodyLarge.copy(
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface,
          ),
      )
    }
  }
}

@Composable
private fun InputByDataTypeWidget(
  control: ComponentState.ControlState,
  controller: FormRunnerViewModel,
) {
  val path = control.canonicalPath
  val fieldState = control.fieldState
  val isMultiline = "multiline" in appearanceTokens(control.appearance)

  when (fieldState.dataType) {
    DataType.TYPE_BOOLEAN -> BooleanInputWidget(path, fieldState, controller)
    DataType.TYPE_INT32,
    DataType.TYPE_INT64 -> IntegerInputWidget(path, fieldState, controller)
    DataType.TYPE_DOUBLE -> DecimalInputWidget(path, fieldState, controller)
    DataType.TYPE_DATE -> DateInputWidget(path, fieldState, controller)
    DataType.TYPE_TIME -> TimeInputWidget(path, fieldState, controller)
    DataType.TYPE_DATETIME -> TimestampInputWidget(path, fieldState, controller)
    DataType.TYPE_GEOPOINT ->
      GeoPointInputWidget(
        path = path,
        point = fieldState.value?.scalar_value?.geopoint_value,
        panAllowed = isMapPanAllowed(control.appearance),
        accuracyThreshold =
          control.controlDef.geo_config?.accuracy_threshold_meters?.takeIf { it > 0.0 },
        editState = controller.geoEditState(path),
        onPointChange = { point -> controller.answerGeoPoint(path, point) },
      )
    DataType.TYPE_GEOTRACE ->
      GeoGeometryDrawingWidget(
        vertices = fieldState.value?.scalar_value?.geotrace_value?.points.orEmpty(),
        isClosedShape = false,
        panAllowed = isMapPanAllowed(control.appearance),
        editState = controller.geoEditState(path),
        onVerticesChange = { points -> controller.updateGeoTrace(path, points) },
      )
    DataType.TYPE_GEOSHAPE ->
      GeoGeometryDrawingWidget(
        vertices = fieldState.value?.scalar_value?.geoshape_value?.points.orEmpty(),
        isClosedShape = true,
        panAllowed = isMapPanAllowed(control.appearance),
        editState = controller.geoEditState(path),
        onVerticesChange = { points -> controller.updateGeoShape(path, points) },
      )
    else -> StringInputWidget(path, fieldState, isMultiline, controller)
  }
}

/** Answers the geopoint question at [path] with [point], or clears it when [point] is `null`. */
private fun FormRunnerViewModel.answerGeoPoint(path: String, point: GeoPoint?) {
  if (point == null) {
    clearField(path)
  } else {
    updateGeoPoint(
      path = path,
      latitude = point.latitude,
      longitude = point.longitude,
      altitudeMeters = point.altitude_meters,
      accuracyMeters = point.accuracy_meters,
    )
  }
}
