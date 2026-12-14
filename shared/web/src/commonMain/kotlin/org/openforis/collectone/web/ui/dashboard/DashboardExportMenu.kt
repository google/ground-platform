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
package org.openforis.collectone.web.ui.dashboard

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.usecase.DatasetExportOptions
import org.openforis.collectone.app.domain.usecase.ExportFile
import org.openforis.collectone.app.ui.dashboard.DashboardExportActions
import org.openforis.collectone.ui.controls.DropdownMenuItem
import org.openforis.collectone.ui.controls.OutlinedButton
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.web_download
import org.openforis.collectone.web.resources.web_download_csv
import org.openforis.collectone.web.resources.web_download_geojson
import org.openforis.collectone.web.resources.web_download_section_selected_layer
import org.openforis.collectone.web.ui.common.downloadTextFile
import org.openforis.collectone.web.ui.dashboard.datatable.DashboardDataTable
import org.openforis.collectone.web.ui.dashboard.datatable.buildDashboardTableCsv
import org.openforis.collectone.web.ui.dashboard.datatable.dashboardTableCsvFileName

/** **Download** menu of a dashboard data table: CSV and GeoJSON (for Map layers). */
@Composable
internal fun DashboardExportButton(
  datasetId: String,
  buildLocalCsvTable: () -> DashboardDataTable,
  buildCsvTableFromEntities:
    (List<org.openforis.collectone.app.domain.model.GeospatialEntityItem>) -> DashboardDataTable,
  options: DatasetExportOptions?,
  actions: DashboardExportActions,
  download: (ExportFile) -> Unit = { file ->
    downloadTextFile(fileName = file.fileName, mimeType = file.mimeType, content = file.content)
  },
) {
  var expanded by remember { mutableStateOf(false) }
  val scope = rememberCoroutineScope()
  val lazyEnabled = actions.tableRepository()?.isLazyLoadingEnabled == true

  fun exportCsv() {
    if (lazyEnabled) {
      scope.launch {
        val fullEntities = actions.loadEntitiesForExport(datasetId)
        val csvTable =
          if (fullEntities.isNotEmpty()) buildCsvTableFromEntities(fullEntities)
          else buildLocalCsvTable()
        downloadCsvTable(csvTable, download)
      }
    } else {
      downloadCsvTable(buildLocalCsvTable(), download)
    }
  }

  Box {
    OutlinedButton(
      onClick = { expanded = true },
      modifier = Modifier.height(32.dp),
      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.Download,
        contentDescription = stringResource(Res.string.web_download),
        modifier = Modifier.size(16.dp),
      )
      Spacer(Modifier.width(6.dp))
      Text(stringResource(Res.string.web_download), style = MaterialTheme.typography.labelMedium)
      Spacer(Modifier.width(4.dp))
      Icon(
        imageVector = Icons.Outlined.ArrowDropDown,
        contentDescription = null,
        modifier = Modifier.size(16.dp),
      )
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      DashboardExportMenuItems(
        datasetId = datasetId,
        options = options,
        actions = actions,
        lazyEnabled = lazyEnabled,
        scope = scope,
        download = download,
        onExportCsv = ::exportCsv,
        onDismiss = { expanded = false },
      )
    }
  }
}

private fun downloadCsvTable(
  csvTable: DashboardDataTable,
  download: (ExportFile) -> Unit,
) {
  download(
    ExportFile(
      fileName = dashboardTableCsvFileName(csvTable),
      mimeType = "text/csv;charset=utf-8",
      content = buildDashboardTableCsv(csvTable),
    )
  )
}

@Composable
private fun DashboardExportMenuItems(
  datasetId: String,
  options: DatasetExportOptions?,
  actions: DashboardExportActions,
  lazyEnabled: Boolean,
  scope: CoroutineScope,
  download: (ExportFile) -> Unit,
  onExportCsv: () -> Unit,
  onDismiss: () -> Unit,
) {
  val hasGeometry = options?.hasGeometry == true
  ExportMenuSectionHeader(stringResource(Res.string.web_download_section_selected_layer))
  DropdownMenuItem(
    text = { Text(stringResource(Res.string.web_download_csv)) },
    leadingIcon = { Icon(Icons.Outlined.TableChart, contentDescription = null) },
    onClick = {
      onDismiss()
      onExportCsv()
    },
  )
  if (hasGeometry) {
    DashboardSelectedLayerGeospatialExportItems(
      datasetId = datasetId,
      actions = actions,
      lazyEnabled = lazyEnabled,
      scope = scope,
      download = download,
      onDismiss = onDismiss,
    )
  }
}

@Composable
private fun ExportMenuSectionHeader(title: String) {
  Text(
    text = title,
    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
  )
}

@Composable
private fun DashboardSelectedLayerGeospatialExportItems(
  datasetId: String,
  actions: DashboardExportActions,
  lazyEnabled: Boolean,
  scope: CoroutineScope,
  download: (ExportFile) -> Unit,
  onDismiss: () -> Unit,
) {
  DropdownMenuItem(
    text = { Text(stringResource(Res.string.web_download_geojson)) },
    leadingIcon = { Icon(Icons.Outlined.Map, contentDescription = null) },
    onClick = {
      onDismiss()
      if (lazyEnabled) {
        scope.launch { actions.exportGeoJsonAsync(datasetId)?.let(download) }
      } else {
        actions.exportGeoJson(datasetId)?.let(download)
      }
    },
  )
}
