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
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.UploadFile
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
import org.openforis.collectone.app.ui.text.toUiText
import org.openforis.collectone.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.core.geo.io.GeoIssueSeverity
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_area_choose_file
import org.openforis.collectone.web.resources.surveyeditor_area_choose_shapefile
import org.openforis.collectone.web.resources.surveyeditor_area_edit_in_draw_tab
import org.openforis.collectone.web.resources.surveyeditor_area_ignored_features
import org.openforis.collectone.web.resources.surveyeditor_area_no_polygons
import org.openforis.collectone.web.resources.surveyeditor_area_upload_empty
import org.openforis.collectone.web.resources.surveyeditor_area_upload_geojson_body
import org.openforis.collectone.web.resources.surveyeditor_area_upload_geojson_title
import org.openforis.collectone.web.resources.surveyeditor_area_upload_shapefile_body
import org.openforis.collectone.web.resources.surveyeditor_area_upload_shapefile_title
import org.openforis.collectone.web.ui.common.TextFilePicker
import org.openforis.collectone.web.ui.surveyeditor.IssueLine
import org.openforis.collectone.web.ui.surveyeditor.IssueList
import org.openforis.collectone.web.ui.surveyeditor.MAX_DRAW_EDIT_VERTICES
import org.openforis.collectone.web.ui.surveyeditor.SurveyAreaEditorUiState
import org.openforis.collectone.web.ui.surveyeditor.SurveyAreaEditorViewModel
import org.openforis.collectone.web.ui.surveyeditor.sampling.InfoLine
import org.openforis.collectone.web.ui.surveyeditor.toIssueLine
import org.openforis.collectone.web.ui.text.resolve

@Composable
internal fun UploadTab(
  editor: SurveyAreaEditorViewModel,
  uiState: SurveyAreaEditorUiState,
  pickTextFile: TextFilePicker,
) {
  val upload = uiState.upload
  val area = uiState.uploadedArea()
  Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    Column(
      modifier = Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      UploadOption(
        icon = Icons.Outlined.UploadFile,
        title = stringResource(Res.string.surveyeditor_area_upload_geojson_title),
        body = stringResource(Res.string.surveyeditor_area_upload_geojson_body),
        action = stringResource(Res.string.surveyeditor_area_choose_file),
        onClick = { pickTextFile(GEOMETRY_FILE_ACCEPT, editor::onFilePicked) },
      )
      UploadOption(
        icon = Icons.Outlined.FolderZip,
        title = stringResource(Res.string.surveyeditor_area_upload_shapefile_title),
        body = stringResource(Res.string.surveyeditor_area_upload_shapefile_body),
        action = stringResource(Res.string.surveyeditor_area_choose_shapefile),
        onClick = editor::chooseShapefile,
      )
      uiState.uploadMessage?.let { message -> InfoLine(message.resolve()) }
    }
    UploadPreviewColumn(
      editor = editor,
      uiState = uiState,
      modifier = Modifier.weight(1f).fillMaxHeight(),
    )
  }
}

@Composable
private fun UploadPreviewColumn(
  editor: SurveyAreaEditorViewModel,
  uiState: SurveyAreaEditorUiState,
  modifier: Modifier = Modifier,
) {
  val upload = uiState.upload
  val area = uiState.uploadedArea()
  Column(
    modifier = modifier.verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (upload == null) {
      Text(
        stringResource(Res.string.surveyeditor_area_upload_empty),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      return
    }
    Text(
      upload.fileName,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
    )
    if (area != null) {
      Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        SurveyAreaThumbnail(area = area, modifier = Modifier.size(width = 280.dp, height = 200.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(area.name, style = MaterialTheme.typography.titleSmall)
          Text(areaSummaryText(area), style = MaterialTheme.typography.bodySmall)
          if (area.vertexCount <= MAX_DRAW_EDIT_VERTICES) {
            OutlinedButton(onClick = editor::editUploadInDrawTab) {
              Text(stringResource(Res.string.surveyeditor_area_edit_in_draw_tab))
            }
          }
        }
      }
    }
    IssueList(buildUploadIssues(uiState, area != null))
  }
}

private fun buildUploadIssues(
  uiState: SurveyAreaEditorUiState,
  hasArea: Boolean,
): List<IssueLine> {
  val upload = uiState.upload ?: return emptyList()
  val ignored = uiState.ignoredUploadFeatures
  return buildList {
    upload.result.errors.mapTo(this) { it.toIssueLine() }
    upload.result.warnings.mapTo(this) { it.toIssueLine() }
    if (ignored > 0) {
      add(
        IssueLine(
          GeoIssueSeverity.WARNING,
          Res.plurals.surveyeditor_area_ignored_features.toUiText(ignored, ignored),
        )
      )
    }
    if (!hasArea && upload.result.errors.isEmpty()) {
      add(IssueLine(GeoIssueSeverity.ERROR, Res.string.surveyeditor_area_no_polygons.toUiText()))
    }
  }
}

@Composable
private fun UploadOption(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  body: String,
  action: String,
  onClick: () -> Unit,
) {
  OutlinedCard(modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
      }
      Text(
        body,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      OutlinedButton(onClick = onClick) { Text(action) }
    }
  }
}
