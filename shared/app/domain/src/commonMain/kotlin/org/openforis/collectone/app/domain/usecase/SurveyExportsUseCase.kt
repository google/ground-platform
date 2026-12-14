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
import org.openforis.collectone.app.domain.model.library.OrganizationLibrary
import org.openforis.collectone.app.domain.repository.EntityTableRepository
import org.openforis.collectone.app.domain.repository.SurveyContent

/**
 * What a survey's exports are built from, as one snapshot: the surveys and libraries on the device,
 * the active survey's content, and its editor draft.
 */
data class SurveyExportSource(
  val surveys: List<SurveyPreviewItem> = emptyList(),
  val activeSurveyId: String = "",
  val content: SurveyContent = SurveyContent(),
  val libraries: Map<String, OrganizationLibrary> = emptyMap(),
  /** The active survey's editor draft; exports need it, so without one none are offered. */
  val draft: SurveyEditorDraft? = null,
) {
  /** The records of dataset [datasetId] in the snapshot. */
  fun datasetEntities(datasetId: String): List<GeospatialEntityItem> =
    content.entities.filter { it.datasetId == datasetId }
}

/**
 * How a dataset of the active survey can be exported: CSV always, GeoJSON for Map layers, and the
 * export profiles its survey's purposes enable (with how their fields map and what's missing).
 */
data class DatasetExportOptions(
  val datasetId: String,
  val hasGeometry: Boolean,
  val profilePlans: List<ProfileExportPlan> = emptyList(),
)

/**
 * A survey's dataset exports, as functions of a [SurveyExportSource] snapshot: which export
 * profiles each dataset of the active survey offers, and the files they produce. Stateless; the
 * caller records each export as an event ([recordDatasetExport], [recordSurveyExport]) once the
 * file is built.
 *
 * Where records are loaded page by page ([lazyTableRepository]), a snapshot holds only the pages
 * seen so far; [hydrated] completes it before an export.
 *
 * Exports need the active survey's editor draft (its dataset schemas, forms, and purposes), so
 * without one nothing is offered and nothing is exported.
 */
class SurveyExportsUseCase(
  private val exportSurveyData: ExportSurveyDataUseCase,
  private val resolveLibraryUseCase: ResolveLibraryUseCase,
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

  /**
   * Export choices for each dataset of the active survey, by dataset ID. Profiles come from the
   * active survey's organization library, filtered to the survey's purposes and the templates its
   * forms came from; each dataset lists only the profiles whose fields it can fill.
   */
  fun options(data: SurveyExportSource): Map<String, DatasetExportOptions> {
    val draft = data.draft ?: return emptyMap()
    val library = activeLibrary(data)
    val profiles =
      exportSurveyData.enabledProfiles(
        library,
        draft.details.purposeIds,
        draft.forms.mapNotNull { it.form.templateOrigin?.templateId }.toSet(),
      )
    return draft.datasets.associate { dataset ->
      val hasGeometry = dataset.kind == DatasetKind.MAP_LAYER
      dataset.id to
        DatasetExportOptions(
          datasetId = dataset.id,
          hasGeometry = hasGeometry,
          profilePlans =
            exportSurveyData.applicablePlans(
              profiles = profiles,
              dataset = dataset,
              forms = draft.forms,
              library = library,
              entities = data.content.entities,
              language = draft.details.defaultLanguage,
            ),
        )
    }
  }

  /** Dataset [datasetId] as GeoJSON, or `null` when it isn't a Map layer (no geometry). */
  fun geoJson(data: SurveyExportSource, datasetId: String): ExportFile? {
    val dataset = data.dataset(datasetId) ?: return null
    if (dataset.kind != DatasetKind.MAP_LAYER) return null
    return exportSurveyData.geoJson(dataset, data.datasetEntities(datasetId))
  }

  /** Dataset [datasetId] through export profile [profileId], or `null` if it doesn't offer it. */
  fun withProfile(data: SurveyExportSource, datasetId: String, profileId: String): ExportFile? {
    val dataset = data.dataset(datasetId) ?: return null
    val plan =
      options(data)[datasetId]?.profilePlans?.firstOrNull { it.profile.id == profileId }
        ?: return null
    return exportSurveyData.profileGeoJson(plan, dataset, data.datasetEntities(datasetId))
  }

  /**
   * Records an export of dataset [datasetId]'s records in [data] (through [profileId] when made
   * with a profile).
   */
  suspend fun recordDatasetExport(data: SurveyExportSource, datasetId: String, profileId: String?) =
    exportSurveyData.recordExport(data.activeSurveyId, data.datasetEntities(datasetId), profileId)

  private fun activeLibrary(data: SurveyExportSource): ResolvedLibrary {
    val organizationId = data.surveys.firstOrNull { it.id == data.activeSurveyId }?.organizationId
    return resolveLibraryUseCase.forOrganization(data.libraries, organizationId)
  }

  private fun SurveyExportSource.dataset(datasetId: String): EntityDataset? =
    draft?.datasets?.firstOrNull { it.id == datasetId }
}
