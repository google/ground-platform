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
package org.openforis.collectone.web.ui.surveyeditor.dataset

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.LayerStyle
import org.openforis.collectone.app.domain.model.editor.parseHexColor
import org.openforis.collectone.core.forms.ui.appMonospaceFontFamily
import org.openforis.collectone.core.forms.ui.controls.Slider
import org.openforis.collectone.core.forms.ui.controls.Switch
import org.openforis.collectone.core.forms.ui.controls.clickable
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_dataset_color
import org.openforis.collectone.web.resources.surveyeditor_dataset_fill_opacity
import org.openforis.collectone.web.resources.surveyeditor_dataset_stroke_width
import org.openforis.collectone.web.resources.surveyeditor_dataset_visible_by_default
import org.openforis.collectone.web.resources.surveyeditor_dataset_visible_by_default_description

private val PresetColors =
  listOf("#F37C22", "#D13135", "#7A279F", "#2278CF", "#3C8D40", "#F9BF40", "#2E7D32", "#6D4C41")

@Composable
internal fun LayerStyleEditor(
  dataset: EntityDataset,
  enabled: Boolean = true,
  update: ((LayerStyle) -> LayerStyle) -> Unit,
) {
  val style = dataset.style
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      PresetColors.forEach { hex ->
        val selected = hex.equals(style.colorHex, ignoreCase = true)
        val color = parseHexColor(hex)?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
        Box(
          modifier =
            Modifier.size(28.dp)
              .clip(CircleShape)
              .background(color)
              .border(
                if (selected) 3.dp else 0.dp,
                if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                CircleShape,
              )
              .clickable(enabled = enabled) { update { it.copy(colorHex = hex) } }
        )
      }
    }
    OutlinedTextField(
      value = style.colorHex,
      onValueChange = { v -> update { it.copy(colorHex = v.trim()) } },
      enabled = enabled,
      label = { Text(stringResource(Res.string.surveyeditor_dataset_color)) },
      singleLine = true,
      isError = enabled && parseHexColor(style.colorHex) == null,
      textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = appMonospaceFontFamily()),
      modifier = Modifier.fillMaxWidth(),
    )
    if (dataset.geometryType == GeometryType.POINT) {
      LayerIconPicker(
        selectedIconName = style.iconName,
        layerColor =
          parseHexColor(style.colorHex)?.let { Color(it) } ?: MaterialTheme.colorScheme.primary,
        enabled = enabled,
        onSelect = { name -> update { it.copy(iconName = name) } },
      )
    }
    if (dataset.geometryType != GeometryType.POINT) {
      Text(
        stringResource(Res.string.surveyeditor_dataset_stroke_width, style.strokeWidth.toInt()),
        style = MaterialTheme.typography.bodySmall,
      )
      Slider(
        value = style.strokeWidth.toFloat(),
        onValueChange = { v -> update { it.copy(strokeWidth = v.toDouble()) } },
        enabled = enabled,
        valueRange = 1f..8f,
        steps = 6,
      )
    }
    if (dataset.geometryType == GeometryType.POLYGON) {
      Text(
        stringResource(
          Res.string.surveyeditor_dataset_fill_opacity,
          (style.fillOpacity * 100).toInt(),
        ),
        style = MaterialTheme.typography.bodySmall,
      )
      Slider(
        value = style.fillOpacity.toFloat(),
        onValueChange = { v -> update { it.copy(fillOpacity = v.toDouble()) } },
        enabled = enabled,
        valueRange = 0f..1f,
      )
    }
    SwitchRow(
      title = stringResource(Res.string.surveyeditor_dataset_visible_by_default),
      description = stringResource(Res.string.surveyeditor_dataset_visible_by_default_description),
      checked = style.visibleByDefault,
      enabled = enabled,
      onCheckedChange = { v -> update { it.copy(visibleByDefault = v) } },
    )
  }
}

@Composable
private fun SwitchRow(
  title: String,
  description: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  enabled: Boolean = true,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.bodyLarge)
      Text(
        description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
  }
}
