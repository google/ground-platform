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
package org.openforis.collectone.v2.web.ui.formeditor.properties

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.editor.GeometryCapture
import org.openforis.collectone.v2.app.domain.model.editor.MediaSource
import org.openforis.collectone.v2.app.ui.text.descriptionRes
import org.openforis.collectone.v2.app.ui.text.labelRes
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_capture
import org.openforis.collectone.v2.web.resources.formeditor_capture_walk_boundary
import org.openforis.collectone.v2.web.resources.formeditor_capture_walk_boundary_description
import org.openforis.collectone.v2.web.resources.formeditor_capture_walk_path
import org.openforis.collectone.v2.web.resources.formeditor_capture_walk_path_description
import org.openforis.collectone.v2.web.resources.formeditor_decimal_places
import org.openforis.collectone.v2.web.resources.formeditor_decimal_places_up_to
import org.openforis.collectone.v2.web.resources.formeditor_decimal_places_zero
import org.openforis.collectone.v2.web.resources.formeditor_media_source
import org.openforis.collectone.v2.web.ui.common.DropdownSelector
import org.openforis.collectone.v2.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.v2.web.ui.formeditor.QuestionActions
import org.openforis.collectone.v2.web.ui.formeditor.text

// ---------------------------------------------------------------------------------------------
// Properties panel
// ---------------------------------------------------------------------------------------------

/**
 * **Decimal places** setting of a [EditorQuestionType.NUMBER] question: `0` for whole numbers
 * (integer), or `1`..[EditorQuestion.MAX_DECIMAL_PLACES] for decimal numbers.
 */
@Composable
internal fun DecimalPlacesSelector(
  actions: QuestionActions,
  question: EditorQuestion,
  enabled: Boolean = true,
) {
  OutlinedTextField(
    value = question.decimalPlaces.toString(),
    onValueChange = { v ->
      val parsed =
        if (v.isBlank()) 0
        else v.trim().toIntOrNull()?.coerceIn(0, EditorQuestion.MAX_DECIMAL_PLACES)
      if (parsed != null) {
        actions.updateDecimalPlaces(question.key, parsed)
      }
    },
    enabled = enabled,
    label = { Text(stringResource(Res.string.formeditor_decimal_places)) },
    supportingText = {
      Text(
        if (question.decimalPlaces <= 0) stringResource(Res.string.formeditor_decimal_places_zero)
        else
          pluralStringResource(
            Res.plurals.formeditor_decimal_places_up_to,
            question.decimalPlaces,
            question.decimalPlaces,
          )
      )
    },
    singleLine = true,
    modifier = Modifier.fillMaxWidth(),
  )
}

@Composable
private fun geometryCaptureLabel(type: EditorQuestionType, capture: GeometryCapture): String =
  when (capture) {
    GeometryCapture.GPS_ONLY ->
      when (type) {
        EditorQuestionType.POLYGON -> stringResource(Res.string.formeditor_capture_walk_boundary)
        EditorQuestionType.LINE -> stringResource(Res.string.formeditor_capture_walk_path)
        else -> stringResource(GeometryCapture.GPS_ONLY.labelRes)
      }
    GeometryCapture.GPS_OR_MAP -> stringResource(GeometryCapture.GPS_OR_MAP.labelRes)
  }

@Composable
private fun geometryCaptureDescription(
  type: EditorQuestionType,
  capture: GeometryCapture,
): String =
  when (capture) {
    GeometryCapture.GPS_ONLY ->
      when (type) {
        EditorQuestionType.POLYGON ->
          stringResource(Res.string.formeditor_capture_walk_boundary_description)
        EditorQuestionType.LINE ->
          stringResource(Res.string.formeditor_capture_walk_path_description)
        else -> stringResource(GeometryCapture.GPS_ONLY.descriptionRes)
      }
    GeometryCapture.GPS_OR_MAP -> stringResource(GeometryCapture.GPS_OR_MAP.descriptionRes)
  }

/**
 * **Capture** setting of a geometry question: GPS only, or GPS or draw on the map. Shows the chosen
 * mode's description and, when GPS only would leave the Form unanswerable in the web dashboard, the
 * incompatibility error (also listed in the question's issues).
 */
@Composable
internal fun GeometryCaptureSelector(
  uiState: FormEditorUiState,
  actions: QuestionActions,
  question: EditorQuestion,
) {
  val colors = MaterialTheme.colorScheme
  val captureLabels =
    GeometryCapture.entries.associateWith { geometryCaptureLabel(question.type, it) }
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    DropdownSelector(
      label = stringResource(Res.string.formeditor_capture),
      selectedText = captureLabels.getValue(question.capture),
      options = GeometryCapture.entries,
      optionText = { captureLabels.getValue(it) },
      enabled = !uiState.isReadOnly,
      onSelect = { actions.updateCapture(question.key, it) },
    )
    Text(
      text = geometryCaptureDescription(question.type, question.capture),
      style = MaterialTheme.typography.bodySmall,
      color = colors.onSurfaceVariant,
      modifier = Modifier.padding(horizontal = 16.dp),
    )
  }
}

/**
 * **Media source** setting of a photo, video, or audio question: capture or upload (the ODK
 * default), or capture only (the `new` appearance). Shows the chosen mode's description.
 */
@Composable
internal fun MediaSourceSelector(
  uiState: FormEditorUiState,
  actions: QuestionActions,
  question: EditorQuestion,
) {
  val sourceLabels = MediaSource.entries.associateWith { stringResource(it.labelRes) }
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    DropdownSelector(
      label = stringResource(Res.string.formeditor_media_source),
      selectedText = sourceLabels.getValue(question.mediaSource),
      options = MediaSource.entries,
      optionText = { sourceLabels.getValue(it) },
      enabled = !uiState.isReadOnly,
      onSelect = { actions.updateMediaSource(question.key, it) },
    )
    Text(
      text = stringResource(question.mediaSource.descriptionRes),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(horizontal = 16.dp),
    )
  }
}
