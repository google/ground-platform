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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.app.domain.model.editor.SurveyAreaGeometry
import org.openforis.collectone.core.forms.ui.controls.Button
import org.openforis.collectone.core.forms.ui.controls.IconButton
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.controls.Tab
import org.openforis.collectone.core.forms.ui.controls.TextButton
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_area_close_editor
import org.openforis.collectone.web.resources.surveyeditor_area_parts_count
import org.openforis.collectone.web.resources.surveyeditor_area_save
import org.openforis.collectone.web.resources.surveyeditor_area_title
import org.openforis.collectone.web.resources.surveyeditor_area_vertices_count
import org.openforis.collectone.web.resources.surveyeditor_cancel
import org.openforis.collectone.web.ui.common.TextFilePicker
import org.openforis.collectone.web.ui.common.openPlatformTextFilePicker
import org.openforis.collectone.web.ui.surveyeditor.SurveyAreaEditorTab
import org.openforis.collectone.web.ui.surveyeditor.SurveyAreaEditorViewModel
import org.openforis.collectone.web.ui.surveyeditor.placeToSurveyArea
import org.openforis.collectone.web.ui.text.resolve

/** File types offered by the Upload tab's file picker. */
const val GEOMETRY_FILE_ACCEPT =
  ".geojson,.json,.kml,application/geo+json,application/vnd.google-earth.kml+xml"

/**
 * Full-size dialog for setting the survey area by place search, by drawing parts on a map, or by
 * uploading a GeoJSON or KML file. A Shapefile option is shown but not supported yet.
 *
 * @param pickTextFile opens a file picker; tests and non-browser platforms can replace it.
 */
@Composable
internal fun SurveyAreaEditorDialog(
  surveyId: String,
  surveyLocationLabel: String,
  current: SurveyArea?,
  localPlaces: List<SurveyPlaceItem>,
  searchPlaces: PlaceSearch,
  onSave: (SurveyArea) -> Unit,
  onDismiss: () -> Unit,
  pickTextFile: TextFilePicker = ::openPlatformTextFilePicker,
) {
  val editor = remember(current) { SurveyAreaEditorViewModel(current) }
  DisposableEffect(editor) { onDispose { editor.close() } }
  val uiState by editor.uiState.collectAsState()
  val activeArea = uiState.drawnArea() ?: uiState.uploadedArea() ?: current
  val surveyCenter = activeArea?.center ?: LatLng(-0.4198, 36.9512)
  val surveyZoom = activeArea?.zoom ?: 13.0
  val pending =
    when (uiState.tab) {
      SurveyAreaEditorTab.SEARCH -> null
      SurveyAreaEditorTab.DRAW -> uiState.drawnArea()
      SurveyAreaEditorTab.UPLOAD -> uiState.uploadedArea()
    }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = MaterialTheme.shapes.extraLarge,
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      modifier = Modifier.widthIn(max = 1080.dp).fillMaxWidth(0.94f).fillMaxHeight(0.9f),
    ) {
      Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
        SurveyAreaDialogHeader(onDismiss = onDismiss)
        PrimaryTabRow(
          selectedTabIndex = uiState.tab.ordinal,
          containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
          SurveyAreaEditorTab.entries.forEach { t ->
            Tab(
              selected = uiState.tab == t,
              onClick = { editor.selectTab(t) },
              text = { Text(stringResource(t.label)) },
            )
          }
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 16.dp)) {
          when (uiState.tab) {
            SurveyAreaEditorTab.SEARCH ->
              SearchTab(
                surveyId = surveyId,
                surveyLocationLabel = surveyLocationLabel,
                surveyCenter = surveyCenter,
                currentAreaName = current?.name,
                localPlaces = localPlaces,
                searchPlaces = searchPlaces,
                onSelect = { place ->
                  onSave(placeToSurveyArea(place))
                  onDismiss()
                },
              )
            SurveyAreaEditorTab.DRAW -> DrawTab(editor, uiState, surveyCenter, surveyZoom)
            SurveyAreaEditorTab.UPLOAD -> UploadTab(editor, uiState, pickTextFile)
          }
        }
        SurveyAreaDialogFooter(
          tab = uiState.tab,
          pending = pending,
          onSave = {
            pending?.let(onSave)
            onDismiss()
          },
          onDismiss = onDismiss,
        )
      }
    }
  }
}

@Composable
private fun SurveyAreaDialogHeader(onDismiss: () -> Unit) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(Icons.Outlined.Map, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.width(8.dp))
    Text(
      stringResource(Res.string.surveyeditor_area_title),
      style = MaterialTheme.typography.headlineSmall,
      modifier = Modifier.weight(1f),
    )
    IconButton(onClick = onDismiss) {
      Icon(
        Icons.Outlined.Close,
        contentDescription = stringResource(Res.string.surveyeditor_area_close_editor),
      )
    }
  }
}

@Composable
private fun SurveyAreaDialogFooter(
  tab: SurveyAreaEditorTab,
  pending: SurveyArea?,
  onSave: () -> Unit,
  onDismiss: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (pending != null) {
      Text(
        areaSummaryText(pending),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.weight(1f),
      )
    }
    TextButton(onClick = onDismiss) { Text(stringResource(Res.string.surveyeditor_cancel)) }
    if (tab != SurveyAreaEditorTab.SEARCH) {
      Button(onClick = onSave, enabled = pending != null) {
        Text(stringResource(Res.string.surveyeditor_area_save))
      }
    }
  }
}

/** Summary of [area], e.g. "3 parts • 1,204 vertices • 850 ha". */
@Composable
internal fun areaSummaryText(area: SurveyArea): String {
  val parts = area.parts.size
  val vertices = area.vertexCount
  return listOf(
      pluralStringResource(Res.plurals.surveyeditor_area_parts_count, parts, parts),
      pluralStringResource(
        Res.plurals.surveyeditor_area_vertices_count,
        vertices,
        SurveyAreaGeometry.groupThousands(vertices.toLong()),
      ),
      surveyAreaText(SurveyAreaGeometry.areaSquareMeters(area.parts)).resolve(),
    )
    .joinToString(" • ")
}

// ---------------------------------------------------------------------------------------------
// Search
// ---------------------------------------------------------------------------------------------
