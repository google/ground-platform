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
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.model.ComponentState
import org.openforis.collectone.core.forms.model.FieldState
import org.openforis.collectone.core.forms.model.ValidationStatus
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.ui.choice.BooleanInputWidget
import org.openforis.collectone.ui.choice.RankControlWidget
import org.openforis.collectone.ui.choice.SelectMultipleWidget
import org.openforis.collectone.ui.choice.SelectOneWidget
import org.openforis.collectone.ui.controls.Card
import org.openforis.collectone.ui.controls.OutlinedCard
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.datetime.DateInputWidget
import org.openforis.collectone.ui.datetime.TimeInputWidget
import org.openforis.collectone.ui.datetime.TimestampInputWidget
import org.openforis.collectone.ui.geo.GeoGeometryDrawingWidget
import org.openforis.collectone.ui.geo.GeoPointInputWidget
import org.openforis.collectone.ui.media.MediaCaptureWidget
import org.openforis.collectone.ui.resources.Res
import org.openforis.collectone.ui.resources.forms_badge_calculated
import org.openforis.collectone.ui.resources.forms_badge_read_only
import org.openforis.collectone.ui.resources.forms_hide_guidance
import org.openforis.collectone.ui.resources.forms_required_label
import org.openforis.collectone.ui.resources.forms_show_guidance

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
  val fieldState = control.fieldState
  val variant = LocalFormVariant.current
  val incompatibleType = incompatibleQuestionTypeForVariant(control, variant)
  var hasFocus by remember(control.canonicalPath) { mutableStateOf(false) }
  var hasBlurred by remember(control.canonicalPath) { mutableStateOf(false) }

  val isImmersive = LocalImmersiveQuestionLayout.current != null
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .onFocusChanged {
          if (hasFocus && !it.hasFocus) hasBlurred = true
          hasFocus = it.hasFocus
        }
        .padding(vertical = if (isImmersive) 0.dp else 4.dp),
    verticalArrangement = Arrangement.spacedBy(if (isImmersive) 8.dp else 12.dp),
  ) {
    QuestionPromptHeader(
      control = control,
      variant = variant,
      isIncompatible = incompatibleType != null,
    )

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

    val status = fieldState.validationStatus
    val revealOnBlur = hasBlurred && !hasFocus && !fieldState.isEmpty
    if (status is ValidationStatus.Invalid && (showValidationErrors || revealOnBlur)) {
      QuestionValidationErrorBanner(status)
    }
  }
}

@Composable
private fun QuestionPromptHeader(
  control: ComponentState.ControlState,
  variant: FormVariant,
  isIncompatible: Boolean,
) {
  val colors = MaterialTheme.colorScheme
  val fieldState = control.fieldState
  val labelText =
    control.label?.text?.takeIf { it.isNotBlank() } ?: control.canonicalPath.substringAfterLast('/')
  val hintText = hintTextForVariant(control, variant)
  val guidanceText =
    control.label?.guidanceText?.takeIf { it.isNotBlank() }
      ?: control.hint?.guidanceText?.takeIf { it.isNotBlank() }
  var isGuidanceExpanded by remember(control.canonicalPath) { mutableStateOf(false) }

  if (fieldState.isCalculated || fieldState.isReadOnly) {
    QuestionMetadataBadges(fieldState)
  }

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Row(verticalAlignment = Alignment.Top) {
      Text(
        text =
          if (fieldState.isRequired && !isIncompatible) {
            stringResource(Res.string.forms_required_label, labelText)
          } else {
            labelText
          },
        style =
          MaterialTheme.typography.titleMedium.copy(
            fontWeight = FontWeight.Bold,
            color = colors.onSurface,
          ),
        modifier = Modifier.weight(1f),
      )
    }

    if (hintText != null) {
      Text(
        text = hintText,
        style = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurfaceVariant),
      )
    }
  }

  if (guidanceText != null) {
    ExpandableGuidanceBanner(
      guidanceText = guidanceText,
      expanded = isGuidanceExpanded,
      onToggle = { isGuidanceExpanded = !isGuidanceExpanded },
    )
  }

  control.label?.media?.let { QuestionLabelMediaBadges(it) }
}

@Composable
private fun QuestionMetadataBadges(fieldState: FieldState) {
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

@Composable
private fun ExpandableGuidanceBanner(
  guidanceText: String,
  expanded: Boolean,
  onToggle: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Surface(
    onClick = onToggle,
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
            if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
          contentDescription = null,
          tint = colors.onSecondaryContainer,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text =
            stringResource(
              if (expanded) Res.string.forms_hide_guidance else Res.string.forms_show_guidance
            ),
          style =
            MaterialTheme.typography.labelMedium.copy(
              fontWeight = FontWeight.SemiBold,
              color = colors.onSecondaryContainer,
            ),
        )
      }
      if (expanded) {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = guidanceText,
          style = MaterialTheme.typography.bodySmall.copy(color = colors.onSecondaryContainer),
        )
      }
    }
  }
}

@Composable
private fun QuestionLabelMediaBadges(media: org.openforis.collectone.proto.forms.MediaRef) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    if (media.image_uri.isNotBlank()) TonalBadge(media.image_uri, BadgeTone.PRIMARY)
    if (media.big_image_uri.isNotBlank()) TonalBadge(media.big_image_uri, BadgeTone.PRIMARY)
    if (media.audio_uri.isNotBlank()) TonalBadge(media.audio_uri, BadgeTone.SECONDARY)
    if (media.video_uri.isNotBlank()) TonalBadge(media.video_uri, BadgeTone.TERTIARY)
  }
}

@Composable
private fun QuestionValidationErrorBanner(status: ValidationStatus.Invalid) {
  val colors = MaterialTheme.colorScheme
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

/** Dispatches to the appropriate multiplatform widget for [control]. */
@Composable
fun ControlWidget(control: ComponentState.ControlState, controller: FormRunnerViewModel) {
  val fieldState = control.fieldState
  if (fieldState.isReadOnly) {
    ReadOnlyValueBox(fieldState)
    return
  }

  when (control.controlDef.type) {
    ControlType.CONTROL_TYPE_SELECT_ONE ->
      SelectOneWidget(control = control, controller = controller)
    ControlType.CONTROL_TYPE_SELECT_MULTIPLE ->
      SelectMultipleWidget(control = control, controller = controller)
    ControlType.CONTROL_TYPE_RANGE -> RangeControlWidget(control = control, controller = controller)
    ControlType.CONTROL_TYPE_RANK -> RankControlWidget(control = control, controller = controller)
    ControlType.CONTROL_TYPE_UPLOAD ->
      MediaCaptureWidget(control = control, controller = controller)
    ControlType.CONTROL_TYPE_TRIGGER ->
      TriggerControlWidget(control = control, controller = controller)
    ControlType.CONTROL_TYPE_INPUT,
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
    DataType.DATA_TYPE_BOOLEAN -> BooleanInputWidget(path, fieldState, controller)
    DataType.DATA_TYPE_INT32,
    DataType.DATA_TYPE_INT64 -> IntegerInputWidget(path, fieldState, controller)
    DataType.DATA_TYPE_DOUBLE -> DecimalInputWidget(path, fieldState, controller)
    DataType.DATA_TYPE_DATE -> DateInputWidget(path, fieldState, controller)
    DataType.DATA_TYPE_TIME -> TimeInputWidget(path, fieldState, controller)
    DataType.DATA_TYPE_DATETIME -> TimestampInputWidget(path, fieldState, controller)
    DataType.DATA_TYPE_GEOPOINT ->
      GeoPointInputWidget(
        path = path,
        point = fieldState.value?.scalar_value?.geopoint_value,
        panAllowed = isMapPanAllowed(control.appearance),
        accuracyThreshold =
          control.controlDef.geo_config?.accuracy_threshold_meters?.takeIf { it > 0.0 },
        editState = controller.geoEditState(path),
        onPointChange = { point -> controller.answerGeoPoint(path, point) },
      )
    DataType.DATA_TYPE_GEOTRACE ->
      GeoGeometryDrawingWidget(
        vertices = fieldState.value?.scalar_value?.geotrace_value?.points.orEmpty(),
        isClosedShape = false,
        panAllowed = isMapPanAllowed(control.appearance),
        editState = controller.geoEditState(path),
        onVerticesChange = { points -> controller.updateGeoTrace(path, points) },
      )
    DataType.DATA_TYPE_GEOSHAPE ->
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
