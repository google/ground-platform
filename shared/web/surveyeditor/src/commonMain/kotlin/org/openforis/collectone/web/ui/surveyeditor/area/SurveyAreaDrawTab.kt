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
package org.openforis.collectone.web.ui.surveyeditor.area

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.SurveyAreaGeometry
import org.openforis.collectone.core.forms.ui.controls.IconButton
import org.openforis.collectone.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.core.forms.ui.controls.clickable
import org.openforis.collectone.map.CameraPosition
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_area_delete_part
import org.openforis.collectone.web.resources.surveyeditor_area_draw_boundary_hint
import org.openforis.collectone.web.resources.surveyeditor_area_draw_instructions
import org.openforis.collectone.web.resources.surveyeditor_area_drawing_corners
import org.openforis.collectone.web.resources.surveyeditor_area_name
import org.openforis.collectone.web.resources.surveyeditor_area_no_parts
import org.openforis.collectone.web.resources.surveyeditor_area_part_number
import org.openforis.collectone.web.resources.surveyeditor_area_part_vertices_area
import org.openforis.collectone.web.resources.surveyeditor_area_parts
import org.openforis.collectone.web.resources.surveyeditor_map_add_part
import org.openforis.collectone.web.ui.surveyeditor.SurveyAreaEditorUiState
import org.openforis.collectone.web.ui.surveyeditor.SurveyAreaEditorViewModel
import org.openforis.collectone.web.ui.surveyeditor.layermap.InteractiveLayerMapCard
import org.openforis.collectone.web.ui.surveyeditor.layermap.MapFeatureNoun
import org.openforis.collectone.web.ui.surveyeditor.sampling.InfoLine
import org.openforis.collectone.web.ui.text.resolve

@Composable
internal fun DrawTab(
  editor: SurveyAreaEditorViewModel,
  uiState: SurveyAreaEditorUiState,
  center: LatLng,
  zoom: Double,
) {
  val dataset = uiState.partsDataset
  var selectedPart by remember { mutableStateOf<String?>(dataset.rows.firstOrNull()?.key) }
  var drawRequestToken by remember { mutableStateOf(0) }
  var isDrawing by remember { mutableStateOf(dataset.rows.isEmpty()) }
  var draftVertexCount by remember { mutableStateOf(0) }
  Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    InteractiveLayerMapCard(
      editor = editor.drawEditor,
      dataset = dataset,
      selectedRow = selectedPart,
      onSelectRow = { selectedPart = it },
      modifier = Modifier.weight(1f).fillMaxHeight(),
      featureNoun = MapFeatureNoun.PART,
      showLabels = false,
      emptyCamera = CameraPosition(center, zoom),
      startInDrawMode = dataset.rows.isEmpty(),
      showAddButtonInHeader = false,
      drawRequestToken = drawRequestToken,
      onDrawStateChange = { drawing, count ->
        isDrawing = drawing
        draftVertexCount = count
      },
    )
    DrawPartsSidebar(
      drawName = uiState.drawName,
      onDrawNameChange = editor::updateDrawName,
      rows = dataset.rows,
      selectedPart = selectedPart,
      isDrawing = isDrawing,
      draftVertexCount = draftVertexCount,
      onSelectPart = { selectedPart = it },
      onDeletePart = { index ->
        if (dataset.rows.getOrNull(index)?.key == selectedPart) selectedPart = null
        editor.deleteDrawnPart(index)
      },
      onAddPart = { drawRequestToken++ },
    )
  }
}

@Composable
private fun DrawPartsSidebar(
  drawName: String,
  onDrawNameChange: (String) -> Unit,
  rows: List<org.openforis.collectone.app.domain.model.editor.EntityRow>,
  selectedPart: String?,
  isDrawing: Boolean,
  draftVertexCount: Int,
  onSelectPart: (String?) -> Unit,
  onDeletePart: (Int) -> Unit,
  onAddPart: () -> Unit,
) {
  Column(
    modifier = Modifier.width(280.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    OutlinedTextField(
      value = drawName,
      onValueChange = onDrawNameChange,
      label = { Text(stringResource(Res.string.surveyeditor_area_name)) },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
    InfoLine(stringResource(Res.string.surveyeditor_area_draw_instructions))
    Text(
      stringResource(Res.string.surveyeditor_area_parts),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.Bold,
    )
    if (rows.isEmpty() && !isDrawing) {
      Text(
        stringResource(Res.string.surveyeditor_area_no_parts),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    rows.forEachIndexed { index, row ->
      val selected = row.key == selectedPart
      DrawnPartRow(
        index = index,
        geometry = row.geometry,
        selected = selected,
        onToggleSelect = { onSelectPart(if (selected) null else row.key) },
        onDelete = { onDeletePart(index) },
      )
    }
    if (isDrawing) {
      DrawingPartIndicator(partNumber = rows.size + 1, draftVertexCount = draftVertexCount)
    }
    OutlinedButton(
      onClick = onAddPart,
      enabled = !isDrawing,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(6.dp))
      Text(stringResource(Res.string.surveyeditor_map_add_part))
    }
  }
}

@Composable
private fun DrawnPartRow(
  index: Int,
  geometry: List<LatLng>,
  selected: Boolean,
  onToggleSelect: () -> Unit,
  onDelete: () -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.small)
        .background(
          if (selected) MaterialTheme.colorScheme.secondaryContainer
          else MaterialTheme.colorScheme.surfaceContainerLow,
          MaterialTheme.shapes.small,
        )
        .clickable(onClick = onToggleSelect)
        .padding(start = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        stringResource(Res.string.surveyeditor_area_part_number, index + 1),
        style = MaterialTheme.typography.bodyMedium,
        color =
          if (selected) MaterialTheme.colorScheme.onSecondaryContainer
          else MaterialTheme.colorScheme.onSurface,
      )
      Text(
        pluralStringResource(
          Res.plurals.surveyeditor_area_part_vertices_area,
          geometry.size,
          geometry.size,
          surveyAreaText(SurveyAreaGeometry.ringAreaSquareMeters(geometry)).resolve(),
        ),
        style = MaterialTheme.typography.bodySmall,
        color =
          if (selected) MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
          else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    IconButton(onClick = onDelete) {
      Icon(
        Icons.Outlined.Delete,
        contentDescription = stringResource(Res.string.surveyeditor_area_delete_part, index + 1),
        tint =
          if (selected) MaterialTheme.colorScheme.onSecondaryContainer
          else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun DrawingPartIndicator(partNumber: Int, draftVertexCount: Int) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.small)
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        stringResource(Res.string.surveyeditor_area_part_number, partNumber),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
      )
      Text(
        if (draftVertexCount == 0) {
          stringResource(Res.string.surveyeditor_area_draw_boundary_hint)
        } else {
          pluralStringResource(
            Res.plurals.surveyeditor_area_drawing_corners,
            draftVertexCount,
            draftVertexCount,
          )
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
      )
    }
  }
}

// ---------------------------------------------------------------------------------------------
// Upload
// ---------------------------------------------------------------------------------------------
