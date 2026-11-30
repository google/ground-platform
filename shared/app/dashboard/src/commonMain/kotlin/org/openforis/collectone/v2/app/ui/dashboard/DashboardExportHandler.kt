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
package org.openforis.collectone.v2.app.ui.dashboard

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.repository.EntityTableRepository
import org.openforis.collectone.v2.app.domain.usecase.ExportFile
import org.openforis.collectone.v2.app.domain.usecase.SurveyExportSource

/**
 * Exporting the survey's data (GeoJSON, KML, export profiles) and recording that it was exported.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DashboardExportHandler(private val core: DashboardStore) : DashboardExportActions {
  /** What the exports are built from, as of now. */
  private val source
    get() = core.data.value.exportSource

  private val exports
    get() = core.exports

  private val viewModelScope
    get() = core.scope

  // --- Exports ---

  override fun recordCsvExport(datasetId: String) {
    recordExport(source, datasetId, profileId = null)
  }

  override fun exportGeoJson(datasetId: String): ExportFile? {
    val current = source
    val file = exports.geoJson(current, datasetId) ?: return null
    recordExport(current, datasetId, profileId = null)
    return file
  }

  override fun exportKml(
    datasetId: String,
    balloonAppUrl: String,
    serviceUrl: String,
  ): ExportFile? {
    val current = source
    val file = exports.kml(current, datasetId, balloonAppUrl, serviceUrl) ?: return null
    recordExport(current, datasetId, profileId = null)
    return file
  }

  override fun exportSurveyKml(balloonAppUrl: String, serviceUrl: String): ExportFile? {
    val current = source
    val file = exports.surveyKml(current, balloonAppUrl, serviceUrl) ?: return null
    viewModelScope.launch { exports.recordSurveyExport(current) }
    return file
  }

  override fun googleEarthOpenUrl(
    balloonAppUrl: String,
    serviceUrl: String,
  ): String? {
    val current = source
    val url = exports.googleEarthOpenUrl(current, balloonAppUrl, serviceUrl) ?: return null
    viewModelScope.launch { exports.recordSurveyExport(current) }
    return url
  }

  override fun exportWithProfile(datasetId: String, profileId: String): ExportFile? {
    val current = source
    val file = exports.withProfile(current, datasetId, profileId) ?: return null
    recordExport(current, datasetId, profileId)
    return file
  }

  override fun tableRepository(): EntityTableRepository? = exports.lazyTableRepository()

  override suspend fun loadEntitiesForExport(datasetId: String): List<GeospatialEntityItem> =
    exports.loadEntities(source, datasetId)

  override suspend fun exportGeoJsonAsync(datasetId: String): ExportFile? {
    val hydrated = exports.hydrated(source, datasetId)
    val file = exports.geoJson(hydrated, datasetId) ?: return null
    recordExport(hydrated, datasetId, profileId = null)
    return file
  }

  override suspend fun exportKmlAsync(
    datasetId: String,
    balloonAppUrl: String,
    serviceUrl: String,
  ): ExportFile? {
    val hydrated = exports.hydrated(source, datasetId)
    val file = exports.kml(hydrated, datasetId, balloonAppUrl, serviceUrl) ?: return null
    recordExport(hydrated, datasetId, profileId = null)
    return file
  }

  override suspend fun exportSurveyKmlAsync(
    balloonAppUrl: String,
    serviceUrl: String,
  ): ExportFile? {
    val hydrated = exports.hydrated(source, datasetId = "")
    val file = exports.surveyKml(hydrated, balloonAppUrl, serviceUrl) ?: return null
    viewModelScope.launch { exports.recordSurveyExport(hydrated) }
    return file
  }

  override suspend fun exportWithProfileAsync(datasetId: String, profileId: String): ExportFile? {
    val hydrated = exports.hydrated(source, datasetId)
    val file = exports.withProfile(hydrated, datasetId, profileId) ?: return null
    recordExport(hydrated, datasetId, profileId)
    return file
  }

  /** Records the export in the background, with the snapshot the file was built from. */
  private fun recordExport(current: SurveyExportSource, datasetId: String, profileId: String?) {
    viewModelScope.launch { exports.recordDatasetExport(current, datasetId, profileId) }
  }
}
