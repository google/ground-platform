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
package org.openforis.collectone.app.domain.usecase

import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.repository.EntityTableRepository
import org.openforis.collectone.app.domain.repository.SurveyContent

/**
 * What a survey's exports are built from, as one snapshot: the surveys on the device, the active
 * survey's content, and its editor draft.
 */
data class SurveyExportSource(
  val surveys: List<SurveyPreviewItem> = emptyList(),
  val activeSurveyId: String = "",
  val content: SurveyContent = SurveyContent(),
  /** The active survey's editor draft; exports need it, so without one none are offered. */
  val draft: SurveyEditorDraft? = null,
) {
  /** The records of dataset [datasetId] in the snapshot. */
  fun datasetEntities(datasetId: String): List<GeospatialEntityItem> =
    content.entities.filter { it.datasetId == datasetId }
}

/** How a dataset of the active survey can be exported: CSV always, GeoJSON for Map layers. */
data class DatasetExportOptions(val datasetId: String, val hasGeometry: Boolean)

/**
 * A survey's dataset exports, as functions of a [SurveyExportSource] snapshot: which export options
 * each dataset of the active survey offers, and the files they produce. Stateless.
 *
 * Where records are loaded page by page ([lazyTableRepository]), a snapshot holds only the pages
 * seen so far; [hydrated] completes it before an export.
 *
 * Exports need the active survey's editor draft (its dataset schemas), so without one nothing is
 * offered and nothing is exported.
 */
class SurveyExportsUseCase(
  private val exportSurveyData: ExportSurveyDataUseCase,
  /** Loads the records of remote entity tables page by page, and in full for exports. */
  private val entityTableRepository: EntityTableRepository? = null,
) {
  /** The entity table repository, when records are loaded page by page; otherwise `null`. */
  fun lazyTableRepository(): EntityTableRepository? = entityTableRepository?.takeIf {
    it.isLazyLoadingEnabled
  }

  /**
   * All records of dataset [datasetId]: fetched in full where records are loaded page by page, and
   * otherwise those in [data].
   */
  suspend fun loadEntities(
    data: SurveyExportSource,
    datasetId: String,
  ): List<GeospatialEntityItem> {
    val repo = lazyTableRepository() ?: return data.datasetEntities(datasetId)
    if (data.activeSurveyId.isBlank()) return data.datasetEntities(datasetId)
    return repo.fetchAllEntitiesForExport(data.activeSurveyId, datasetId)
  }

  /**
   * [data] with all records of dataset [datasetId] (of every dataset when blank), fetched in full
   * where records are loaded page by page; otherwise [data] as is.
   */
  suspend fun hydrated(data: SurveyExportSource, datasetId: String): SurveyExportSource {
    val repo = lazyTableRepository() ?: return data
    if (data.activeSurveyId.isBlank()) return data
    val fetched = repo.fetchAllEntitiesForExport(data.activeSurveyId, datasetId)
    val merged =
      if (datasetId.isBlank()) {
        fetched
      } else {
        data.content.entities.filterNot { it.datasetId == datasetId } + fetched
      }
    return data.copy(content = data.content.copy(entities = merged))
  }

  /** Export choices for each dataset of the active survey, by dataset ID. */
  fun options(data: SurveyExportSource): Map<String, DatasetExportOptions> {
    val draft = data.draft ?: return emptyMap()
    return draft.datasets.associate { dataset ->
      val hasGeometry = dataset.kind == DatasetKind.MAP_LAYER
      dataset.id to DatasetExportOptions(datasetId = dataset.id, hasGeometry = hasGeometry)
    }
  }

  /** Dataset [datasetId] as GeoJSON, or `null` when it isn't a Map layer (no geometry). */
  fun geoJson(data: SurveyExportSource, datasetId: String): ExportFile? {
    val dataset = data.dataset(datasetId) ?: return null
    if (dataset.kind != DatasetKind.MAP_LAYER) return null
    return exportSurveyData.geoJson(dataset, data.datasetEntities(datasetId))
  }

  private fun SurveyExportSource.dataset(datasetId: String): EntityDataset? =
    draft?.datasets?.firstOrNull { it.id == datasetId }
}
