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
package org.openforis.collectone.web.ui.surveyeditor.layermap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.ui.common.FlatFilterChip
import org.openforis.collectone.core.forms.ui.BadgeTone
import org.openforis.collectone.core.forms.ui.TonalBadge
import org.openforis.collectone.core.forms.ui.controls.Button
import org.openforis.collectone.core.forms.ui.controls.TextButton
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_cancel
import org.openforis.collectone.web.resources.surveyeditor_map_add_line
import org.openforis.collectone.web.resources.surveyeditor_map_add_part
import org.openforis.collectone.web.resources.surveyeditor_map_add_point
import org.openforis.collectone.web.resources.surveyeditor_map_add_polygon
import org.openforis.collectone.web.resources.surveyeditor_map_draft_vertices
import org.openforis.collectone.web.resources.surveyeditor_map_example_badge
import org.openforis.collectone.web.resources.surveyeditor_map_example_title
import org.openforis.collectone.web.resources.surveyeditor_map_finish_line
import org.openforis.collectone.web.resources.surveyeditor_map_finish_part
import org.openforis.collectone.web.resources.surveyeditor_map_finish_point
import org.openforis.collectone.web.resources.surveyeditor_map_finish_polygon
import org.openforis.collectone.web.resources.surveyeditor_map_generated_locked
import org.openforis.collectone.web.resources.surveyeditor_map_title
import org.openforis.collectone.web.resources.surveyeditor_map_undo

internal enum class MapTool {
  SELECT,
  DRAW,
}

/** A noun the map toolbar uses for new features instead of the geometry type. */
enum class MapFeatureNoun {
  /** A part of a multi-part survey area. */
  PART
}

@Composable
internal fun MapToolbar(
  dataset: EntityDataset,
  editable: Boolean,
  isExamplePreview: Boolean = false,
  featureNoun: MapFeatureNoun?,
  showAddButtonInHeader: Boolean,
  tool: MapTool,
  draftSize: Int,
  onStartDrawing: () -> Unit,
  onUndo: () -> Unit,
  onFinish: () -> Unit,
  onCancel: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      stringResource(
        if (isExamplePreview) Res.string.surveyeditor_map_example_title
        else Res.string.surveyeditor_map_title
      ),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.weight(1f),
    )
    if (isExamplePreview) {
      TonalBadge(
        text = stringResource(Res.string.surveyeditor_map_example_badge),
        tone = BadgeTone.NEUTRAL,
      )
    } else if (!editable) {
      Icon(
        Icons.Outlined.Lock,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(16.dp),
      )
      Text(
        stringResource(Res.string.surveyeditor_map_generated_locked),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else if (tool == MapTool.DRAW) {
      DrawToolControls(
        geometryType = dataset.geometryType,
        featureNoun = featureNoun,
        draftSize = draftSize,
        onUndo = onUndo,
        onFinish = onFinish,
        onCancel = onCancel,
      )
    } else if (showAddButtonInHeader) {
      FlatFilterChip(
        selected = false,
        onClick = onStartDrawing,
        label = stringResource(addFeatureLabel(dataset.geometryType, featureNoun)),
        leadingIcon = {
          Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
        },
      )
    }
  }
}

@Composable
private fun DrawToolControls(
  geometryType: GeometryType,
  featureNoun: MapFeatureNoun?,
  draftSize: Int,
  onUndo: () -> Unit,
  onFinish: () -> Unit,
  onCancel: () -> Unit,
) {
  val min = geometryType.minVertices
  if (geometryType != GeometryType.POINT) {
    Text(
      stringResource(Res.string.surveyeditor_map_draft_vertices, draftSize, min),
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    TextButton(onClick = onUndo, enabled = draftSize > 0) {
      Text(stringResource(Res.string.surveyeditor_map_undo))
    }
    Button(onClick = onFinish, enabled = draftSize >= min) {
      Icon(Icons.Outlined.Done, contentDescription = null, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(6.dp))
      Text(stringResource(finishFeatureLabel(geometryType, featureNoun)))
    }
  }
  TextButton(onClick = onCancel) {
    Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp))
    Spacer(Modifier.width(4.dp))
    Text(stringResource(Res.string.surveyeditor_cancel))
  }
}

private fun addFeatureLabel(geometryType: GeometryType, featureNoun: MapFeatureNoun?) =
  when {
    featureNoun == MapFeatureNoun.PART -> Res.string.surveyeditor_map_add_part
    geometryType == GeometryType.POINT -> Res.string.surveyeditor_map_add_point
    geometryType == GeometryType.LINE_STRING -> Res.string.surveyeditor_map_add_line
    else -> Res.string.surveyeditor_map_add_polygon
  }

private fun finishFeatureLabel(geometryType: GeometryType, featureNoun: MapFeatureNoun?) =
  when {
    featureNoun == MapFeatureNoun.PART -> Res.string.surveyeditor_map_finish_part
    geometryType == GeometryType.POINT -> Res.string.surveyeditor_map_finish_point
    geometryType == GeometryType.LINE_STRING -> Res.string.surveyeditor_map_finish_line
    else -> Res.string.surveyeditor_map_finish_polygon
  }
