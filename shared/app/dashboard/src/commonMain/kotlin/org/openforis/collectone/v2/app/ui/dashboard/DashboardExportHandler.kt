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

/**
 * Exporting the survey's data (GeoJSON, KML, export profiles) and recording that it was exported.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DashboardExportHandler(
  private val core: DashboardStore,
  private val entityTableRepository: EntityTableRepository?,
) : DashboardExportActions {
  private val data
    get() = core.data

  private val exports
    get() = core.exports

  private val viewModelScope
    get() = core.scope

  // --- Exports ---

  override fun recordCsvExport(datasetId: String) {
    val current = data.value
    recordExport(current, datasetId, profileId = null)
  }

  override fun exportGeoJson(datasetId: String): ExportFile? {
    val current = data.value
    val file = exports.geoJson(current.exportSource, datasetId) ?: return null
    recordExport(current, datasetId, profileId = null)
    return file
  }

  override fun exportKml(
    datasetId: String,
    balloonAppUrl: String,
    serviceUrl: String,
  ): ExportFile? {
    val current = data.value
    val file =
      exports.kml(current.exportSource, datasetId, balloonAppUrl, serviceUrl) ?: return null
    recordExport(current, datasetId, profileId = null)
    return file
  }

  override fun exportSurveyKml(balloonAppUrl: String, serviceUrl: String): ExportFile? {
    val current = data.value
    val file = exports.surveyKml(current.exportSource, balloonAppUrl, serviceUrl) ?: return null
    viewModelScope.launch { exports.record(current.activeSurveyId, current.content.entities, null) }
    return file
  }

  override fun googleEarthOpenUrl(
    balloonAppUrl: String,
    serviceUrl: String,
  ): String? {
    val current = data.value
    val url =
      exports.googleEarthOpenUrl(current.exportSource, balloonAppUrl, serviceUrl) ?: return null
    viewModelScope.launch { exports.record(current.activeSurveyId, current.content.entities, null) }
    return url
  }

  override fun exportWithProfile(datasetId: String, profileId: String): ExportFile? {
    val current = data.value
    val file = exports.withProfile(current.exportSource, datasetId, profileId) ?: return null
    recordExport(current, datasetId, profileId)
    return file
  }

  override fun tableRepository(): EntityTableRepository? = entityTableRepository?.takeIf {
    it.isLazyLoadingEnabled
  }

  override suspend fun loadEntitiesForExport(datasetId: String): List<GeospatialEntityItem> {
    val current = data.value
    val repo = tableRepository() ?: return current.datasetEntities(datasetId)
    if (current.activeSurveyId.isBlank()) return current.datasetEntities(datasetId)
    return repo.fetchAllEntitiesForExport(current.activeSurveyId, datasetId)
  }

  override suspend fun exportGeoJsonAsync(datasetId: String): ExportFile? {
    val hydrated = hydratedForExport(datasetId)
    val file = exports.geoJson(hydrated.exportSource, datasetId) ?: return null
    recordExport(hydrated, datasetId, profileId = null)
    return file
  }

  override suspend fun exportKmlAsync(
    datasetId: String,
    balloonAppUrl: String,
    serviceUrl: String,
  ): ExportFile? {
    val hydrated = hydratedForExport(datasetId)
    val file =
      exports.kml(hydrated.exportSource, datasetId, balloonAppUrl, serviceUrl) ?: return null
    recordExport(hydrated, datasetId, profileId = null)
    return file
  }

  override suspend fun exportSurveyKmlAsync(
    balloonAppUrl: String,
    serviceUrl: String,
  ): ExportFile? {
    val hydrated = hydratedForExport(datasetId = "")
    val file = exports.surveyKml(hydrated.exportSource, balloonAppUrl, serviceUrl) ?: return null
    viewModelScope.launch {
      exports.record(hydrated.activeSurveyId, hydrated.content.entities, null)
    }
    return file
  }

  override suspend fun exportWithProfileAsync(datasetId: String, profileId: String): ExportFile? {
    val hydrated = hydratedForExport(datasetId)
    val file = exports.withProfile(hydrated.exportSource, datasetId, profileId) ?: return null
    recordExport(hydrated, datasetId, profileId)
    return file
  }

  private suspend fun hydratedForExport(datasetId: String): DashboardData {
    val current = data.value
    val repo = tableRepository() ?: return current
    if (current.activeSurveyId.isBlank()) return current
    val fetched = repo.fetchAllEntitiesForExport(current.activeSurveyId, datasetId)
    val merged =
      if (datasetId.isBlank()) {
        fetched
      } else {
        current.content.entities.filterNot { it.datasetId == datasetId } + fetched
      }
    return current.copy(content = current.content.copy(entities = merged))
  }

  /** Records the export in the background, with the snapshot the file was built from. */
  private fun recordExport(current: DashboardData, datasetId: String, profileId: String?) {
    val entities = current.datasetEntities(datasetId)
    viewModelScope.launch { exports.record(current.activeSurveyId, entities, profileId) }
  }
}
