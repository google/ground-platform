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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.repository.EntityTableRepository
import org.openforis.collectone.v2.app.domain.repository.LibraryRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyEditorRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.domain.usecase.ExportFile
import org.openforis.collectone.v2.app.domain.usecase.ExportSurveyDataUseCase
import org.openforis.collectone.v2.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.v2.app.domain.usecase.SurveyExportSource
import org.openforis.collectone.v2.app.domain.usecase.SurveyExportsUseCase
import org.openforis.collectone.v2.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.v2.app.ui.viewmodel.viewModelScopeOn

/** Exporting the survey's data. */
interface DashboardExportActions {
  /** Records a CSV download of dataset [datasetId] as an export event. */
  fun recordCsvExport(datasetId: String) {}

  /** Dataset [datasetId] as GeoJSON (recorded as an export event), or `null` if it has no map. */
  fun exportGeoJson(datasetId: String): ExportFile? = null

  /**
   * Dataset [datasetId] as a KML 2.2 file with embedded web forms hosted at [balloonAppUrl]
   * (recorded as an export event), or `null` if it has no map.
   */
  fun exportKml(
    datasetId: String,
    balloonAppUrl: String = "",
    serviceUrl: String = "",
  ): ExportFile? = null

  /**
   * All map layers of the active survey as a single KML 2.2 file with one `<Folder>` per map layer
   * (recorded as an export event), or `null` if the survey has no map layers.
   */
  fun exportSurveyKml(balloonAppUrl: String = "", serviceUrl: String = ""): ExportFile? = null

  /**
   * Google Earth Web deep-link URL (`https://earth.google.com/web/c/<OpenKmlDocument>`) that opens
   * the active survey's live KML endpoint in Google Earth (recorded as an export event), or `null`
   * when no survey or backend [serviceUrl] is configured.
   */
  fun googleEarthOpenUrl(
    balloonAppUrl: String = "",
    serviceUrl: String = "",
  ): String? = null

  /**
   * Dataset [datasetId] exported through export profile [profileId] (recorded as an export event
   * with the profile), or `null` if the profile isn't available for it.
   */
  fun exportWithProfile(datasetId: String, profileId: String): ExportFile? = null

  /**
   * Repository for lazy-loading server-backed table tiles and entity details on demand, or `null`
   * when all entity properties are already local.
   */
  fun tableRepository(): EntityTableRepository? = null

  /** Fetches full unmasked entities of [datasetId] for CSV export when lazy loading is active. */
  suspend fun loadEntitiesForExport(datasetId: String): List<GeospatialEntityItem> = emptyList()

  /** Async GeoJSON export that hydrates full entity properties when lazy loading is active. */
  suspend fun exportGeoJsonAsync(datasetId: String): ExportFile? = exportGeoJson(datasetId)

  /** Async KML export that hydrates full entity properties when lazy loading is active. */
  suspend fun exportKmlAsync(
    datasetId: String,
    balloonAppUrl: String = "",
    serviceUrl: String = "",
  ): ExportFile? = exportKml(datasetId, balloonAppUrl, serviceUrl)

  /**
   * Async multi-layer KML export that hydrates full entity properties when lazy loading is active.
   */
  suspend fun exportSurveyKmlAsync(
    balloonAppUrl: String = "",
    serviceUrl: String = "",
  ): ExportFile? = exportSurveyKml(balloonAppUrl, serviceUrl)

  /** Async profile export that hydrates full entity properties when lazy loading is active. */
  suspend fun exportWithProfileAsync(datasetId: String, profileId: String): ExportFile? =
    exportWithProfile(datasetId, profileId)
}

/**
 * ViewModel of the active survey's dataset exports: which exports each dataset offers
 * ([DashboardExportsUiState]) and the export files themselves (GeoJSON, KML, export profiles).
 *
 * It observes what exports are built from: the surveys, the active survey's content and editor
 * draft, and the organization libraries. Each export answers from the latest snapshot and is
 * recorded as an export event in the background, with the snapshot the file was built from.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DashboardExportsViewModel(
  surveyRepository: SurveyRepository,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
  /** Organization libraries, whose export profiles the datasets offer. */
  libraryRepository: LibraryRepository? = null,
  resolveLibraryUseCase: ResolveLibraryUseCase,
  /** The active survey's editor draft: dataset schemas and concept links for export profiles. */
  surveyEditorRepository: SurveyEditorRepository? = null,
  exportSurveyData: ExportSurveyDataUseCase,
  /** Lazy-loads remote entity table tiles, details, and full export rows on the web console. */
  entityTableRepository: EntityTableRepository? = null,
) : ViewModel(viewModelScopeOn(dispatcher)), DashboardExportActions {
  private val exports =
    SurveyExportsUseCase(exportSurveyData, resolveLibraryUseCase, entityTableRepository)

  /** What the exports of the active survey are built from, as one snapshot. */
  private val source: StateFlow<SurveyExportSource> =
    combine(
        surveyRepository.observeSurveys(),
        surveyRepository.observeActiveSurveyId().flatMapLatest { id ->
          surveyRepository.observeSurveyContent(id).map { id to it }
        },
        libraryRepository?.observeLibraries() ?: flowOf(emptyMap()),
        surveyRepository.observeActiveSurveyId().flatMapLatest { id ->
          surveyEditorRepository?.observeDraft(id)?.map<SurveyEditorDraft, SurveyEditorDraft?> {
            it
          } ?: flowOf(null)
        },
      ) { surveys, (activeId, content), libraries, draft ->
        SurveyExportSource(surveys, activeId, content, libraries, draft)
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, SurveyExportSource())

  val uiState: StateFlow<DashboardExportsUiState> =
    source
      .map {
        DashboardExportsUiState(
          exportOptions = exports.options(it),
          hasGoogleEarthForms = exports.hasGoogleEarthForms(it),
        )
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, DashboardExportsUiState())

  override fun recordCsvExport(datasetId: String) {
    recordExport(source.value, datasetId, profileId = null)
  }

  override fun exportGeoJson(datasetId: String): ExportFile? {
    val current = source.value
    val file = exports.geoJson(current, datasetId) ?: return null
    recordExport(current, datasetId, profileId = null)
    return file
  }

  override fun exportKml(
    datasetId: String,
    balloonAppUrl: String,
    serviceUrl: String,
  ): ExportFile? {
    val current = source.value
    val file = exports.kml(current, datasetId, balloonAppUrl, serviceUrl) ?: return null
    recordExport(current, datasetId, profileId = null)
    return file
  }

  override fun exportSurveyKml(balloonAppUrl: String, serviceUrl: String): ExportFile? {
    val current = source.value
    val file = exports.surveyKml(current, balloonAppUrl, serviceUrl) ?: return null
    viewModelScope.launch { exports.recordSurveyExport(current) }
    return file
  }

  override fun googleEarthOpenUrl(
    balloonAppUrl: String,
    serviceUrl: String,
  ): String? {
    val current = source.value
    val url = exports.googleEarthOpenUrl(current, balloonAppUrl, serviceUrl) ?: return null
    viewModelScope.launch { exports.recordSurveyExport(current) }
    return url
  }

  override fun exportWithProfile(datasetId: String, profileId: String): ExportFile? {
    val current = source.value
    val file = exports.withProfile(current, datasetId, profileId) ?: return null
    recordExport(current, datasetId, profileId)
    return file
  }

  override fun tableRepository(): EntityTableRepository? = exports.lazyTableRepository()

  override suspend fun loadEntitiesForExport(datasetId: String): List<GeospatialEntityItem> =
    exports.loadEntities(source.value, datasetId)

  override suspend fun exportGeoJsonAsync(datasetId: String): ExportFile? {
    val hydrated = exports.hydrated(source.value, datasetId)
    val file = exports.geoJson(hydrated, datasetId) ?: return null
    recordExport(hydrated, datasetId, profileId = null)
    return file
  }

  override suspend fun exportKmlAsync(
    datasetId: String,
    balloonAppUrl: String,
    serviceUrl: String,
  ): ExportFile? {
    val hydrated = exports.hydrated(source.value, datasetId)
    val file = exports.kml(hydrated, datasetId, balloonAppUrl, serviceUrl) ?: return null
    recordExport(hydrated, datasetId, profileId = null)
    return file
  }

  override suspend fun exportSurveyKmlAsync(
    balloonAppUrl: String,
    serviceUrl: String,
  ): ExportFile? {
    val hydrated = exports.hydrated(source.value, datasetId = "")
    val file = exports.surveyKml(hydrated, balloonAppUrl, serviceUrl) ?: return null
    viewModelScope.launch { exports.recordSurveyExport(hydrated) }
    return file
  }

  override suspend fun exportWithProfileAsync(datasetId: String, profileId: String): ExportFile? {
    val hydrated = exports.hydrated(source.value, datasetId)
    val file = exports.withProfile(hydrated, datasetId, profileId) ?: return null
    recordExport(hydrated, datasetId, profileId)
    return file
  }

  /** Records the export in the background, with the snapshot the file was built from. */
  private fun recordExport(current: SurveyExportSource, datasetId: String, profileId: String?) {
    viewModelScope.launch { exports.recordDatasetExport(current, datasetId, profileId) }
  }
}
