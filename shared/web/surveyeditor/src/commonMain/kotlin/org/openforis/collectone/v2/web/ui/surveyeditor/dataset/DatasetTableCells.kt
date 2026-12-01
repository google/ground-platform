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
package org.openforis.collectone.v2.web.ui.surveyeditor.dataset

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key as eventKey
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.EntityProperty
import org.openforis.collectone.v2.app.domain.model.editor.EntityRow
import org.openforis.collectone.v2.app.domain.model.editor.GeometryText
import org.openforis.collectone.v2.app.domain.model.editor.PropertyType
import org.openforis.collectone.v2.app.domain.model.editor.SamplePlotProperties
import org.openforis.collectone.v2.core.forms.ui.appMonospaceFontFamily
import org.openforis.collectone.v2.core.forms.ui.controls.Checkbox
import org.openforis.collectone.v2.core.forms.ui.controls.clickable
import org.openforis.collectone.v2.map.LatLng
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_samples_count
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_samples_none
import org.openforis.collectone.v2.web.ui.surveyeditor.area.text

internal val CellWidth = 160.dp

internal val GeometryCellWidth = 280.dp

internal val IndexCellWidth = 44.dp

internal val CellHeight = 38.dp

@Composable
internal fun DatasetPropertyCell(
  dataset: EntityDataset,
  property: EntityProperty,
  value: String,
  width: Dp = CellWidth,
  isReadOnly: Boolean,
  editing: Boolean,
  textColor: Color,
  onSelectRow: () -> Unit,
  onStartEditing: () -> Unit,
  onStopEditing: () -> Unit,
  onValueChange: (String) -> Unit,
) {
  val reserved = dataset.isGenerated && property.name in SamplePlotProperties.all
  if (reserved || (isReadOnly && property.type != PropertyType.BOOLEAN)) {
    ReadOnlyCell(
      if (property.name == SamplePlotProperties.SAMPLES) samplesSummary(value) else value,
      width = width,
      onClick = onSelectRow,
    )
  } else if (property.type == PropertyType.BOOLEAN) {
    BooleanCell(value, width = width, enabled = !isReadOnly, onValueChange = onValueChange)
  } else {
    val isError =
      !property.type.accepts(value) ||
        (value.isBlank() && (property.required || property.name == dataset.keyProperty))
    TextCell(
      value = value,
      editing = editing,
      onStartEditing = onStartEditing,
      onStopEditing = onStopEditing,
      onValueChange = onValueChange,
      width = width,
      isError = isError,
      textColor = textColor,
    )
  }
}

@Composable
internal fun HeaderCell(text: String, width: Dp) {
  Box(
    modifier =
      Modifier.width(width)
        .height(CellHeight)
        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        .padding(horizontal = 8.dp),
    contentAlignment = Alignment.CenterStart,
  ) {
    Text(
      text,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurface,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

/**
 * An editable table cell that renders a lightweight [Text] until clicked and mounts a
 * [BasicTextField] only while [editing] is true, keeping large spreadsheets responsive in Wasm.
 */
@Composable
private fun TextCell(
  value: String,
  editing: Boolean,
  onStartEditing: () -> Unit,
  onStopEditing: () -> Unit,
  onValueChange: (String) -> Unit,
  width: Dp,
  isError: Boolean,
  monospace: Boolean = false,
  textColor: Color = MaterialTheme.colorScheme.onSurface,
) {
  val colors = MaterialTheme.colorScheme
  val style = MaterialTheme.typography.bodySmall.copy(color = textColor)
  val textStyle = if (monospace) style.copy(fontFamily = appMonospaceFontFamily()) else style
  val frameModifier =
    Modifier.width(width)
      .height(CellHeight)
      .border(
        if (isError) 1.5.dp else 0.5.dp,
        if (isError) colors.error else colors.outlineVariant,
      )
  if (!editing) {
    Box(
      modifier = frameModifier.clickable(onClick = onStartEditing).padding(horizontal = 8.dp),
      contentAlignment = Alignment.CenterStart,
    ) {
      Text(
        text = value,
        style = textStyle,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    return
  }
  val focusRequester = remember { FocusRequester() }
  var hadFocus by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) { focusRequester.requestFocus() }
  @Suppress("DEPRECATION")
  BasicTextField(
    value = value,
    onValueChange = onValueChange,
    singleLine = true,
    textStyle = textStyle,
    cursorBrush = SolidColor(colors.primary),
    modifier =
      frameModifier
        .focusRequester(focusRequester)
        .onPreviewKeyEvent { event ->
          if (event.type == KeyEventType.KeyDown && event.eventKey == Key.Escape) {
            onStopEditing()
            true
          } else {
            false
          }
        }
        .onFocusChanged {
          if (it.isFocused) {
            hadFocus = true
          } else if (hadFocus) {
            onStopEditing()
          }
        }
        .padding(horizontal = 8.dp, vertical = 10.dp),
  )
}

/** A table cell that shows [text] without letting it be edited (generated values). */
@Composable
internal fun ReadOnlyCell(
  text: String,
  width: Dp = CellWidth,
  monospace: Boolean = false,
  onClick: () -> Unit = {},
) {
  val colors = MaterialTheme.colorScheme
  Box(
    modifier =
      Modifier.width(width)
        .height(CellHeight)
        .background(colors.surfaceContainerLow)
        .border(0.5.dp, colors.outlineVariant)
        .clickable(onClick = onClick)
        .padding(horizontal = 8.dp),
    contentAlignment = Alignment.CenterStart,
  ) {
    Text(
      text,
      style =
        MaterialTheme.typography.bodySmall.let {
          if (monospace) it.copy(fontFamily = appMonospaceFontFamily()) else it
        },
      color = colors.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

/** "25 points", for a plot's `samples` geotrace. */
@Composable
private fun samplesSummary(geotrace: String): String =
  when (val n = SamplePlotProperties.geotraceSize(geotrace)) {
    0 -> stringResource(Res.string.surveyeditor_dataset_samples_none)
    else -> pluralStringResource(Res.plurals.surveyeditor_dataset_samples_count, n, n)
  }

@Composable
private fun BooleanCell(
  value: String,
  width: Dp = CellWidth,
  enabled: Boolean = true,
  onValueChange: (String) -> Unit,
) {
  val checked = value.lowercase() in setOf("yes", "true")
  Box(
    modifier =
      Modifier.width(width)
        .height(CellHeight)
        .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    contentAlignment = Alignment.CenterStart,
  ) {
    Checkbox(
      checked = checked,
      enabled = enabled,
      onCheckedChange = { onValueChange(if (it) "yes" else "no") },
    )
  }
}

@Composable
internal fun GeometryCell(
  dataset: EntityDataset,
  row: EntityRow,
  editing: Boolean,
  onStartEditing: () -> Unit,
  onStopEditing: () -> Unit,
  textColor: Color = MaterialTheme.colorScheme.onSurface,
  onChange: (List<LatLng>) -> Unit,
) {
  var text by remember(row.key, row.geometry) { mutableStateOf(GeometryText.format(row.geometry)) }
  val isError =
    if (editing) {
      val parsed = GeometryText.parse(text)
      parsed == null || parsed.size < dataset.geometryType.minVertices
    } else {
      row.geometry.size < dataset.geometryType.minVertices
    }
  TextCell(
    value = text,
    editing = editing,
    onStartEditing = onStartEditing,
    onStopEditing = onStopEditing,
    onValueChange = {
      text = it
      GeometryText.parse(it)?.let(onChange)
    },
    width = GeometryCellWidth,
    isError = isError,
    monospace = true,
    textColor = textColor,
  )
}

// ---------------------------------------------------------------------------------------------
// Settings, style & schema
// ---------------------------------------------------------------------------------------------
