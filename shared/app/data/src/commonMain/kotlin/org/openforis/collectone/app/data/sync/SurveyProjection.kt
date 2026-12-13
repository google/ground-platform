/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.app.data.sync

import org.openforis.collectone.app.data.datasource.local.store.LocalStoreTransaction
import org.openforis.collectone.app.data.datasource.local.store.SurveyBase
import org.openforis.collectone.app.data.mapper.survey.ProtoSurveyMapper
import org.openforis.collectone.app.data.mapper.survey.SurveyEditorDraftMapper
import org.openforis.collectone.app.data.mapper.survey.SurveyOverviewMapper
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.derivation.SamplePlotDatasets
import org.openforis.collectone.app.domain.model.editor.derivation.SurveyEditorDerivation
import org.openforis.collectone.proto.survey.SurveyOverview

/**
 * Projects a survey's revisions and ACL into the survey list, forms, map layers, config, and (for a
 * working copy) the survey editor draft. Uses [overview] for the survey list entry when given.
 */
internal fun LocalStoreTransaction.projectSurvey(
  surveyId: String,
  effective: SurveyBase,
  overview: SurveyOverview?,
) {
  val surveyDef = effective.saved ?: effective.workingCopy ?: return
  val existingDraft = surveyEditorDraft(surveyId)
  val forms = ProtoSurveyMapper.formsFromProto(surveyDef)
  val mapLayers =
    ProtoSurveyMapper.mapLayersFromProto(surveyDef).preservingSampleDesigns(existingDraft)
  val config = ProtoSurveyMapper.surveyConfigFromProto(surveyDef, effective.acl)
  val currentEntities = entities(surveyId)
  val isDownloaded = surveyId in syncState().downloadedSurveyIds
  val workingCopy = effective.workingCopy
  val effectiveDefForPreview =
    if (
      surveyDef.entity_datasets.isEmpty() &&
        workingCopy != null &&
        workingCopy.entity_datasets.isNotEmpty()
    ) {
      surveyDef.copy(entity_datasets = workingCopy.entity_datasets)
    } else {
      surveyDef
    }
  val preview =
    if (overview != null) {
        SurveyOverviewMapper.surveyPreviewFromOverviewProto(
          overview = overview,
          mapLayers = mapLayers,
          entities = currentEntities,
        )
      } else {
        SurveyOverviewMapper.surveyPreviewFromProto(
          surveyDef = effectiveDefForPreview,
          acl = effective.acl,
          mapLayers = mapLayers,
          entities = currentEntities,
        )
      }
      .copy(
        isDownloaded = isDownloaded,
        imagerySourceIds = surveyDef.map_config?.imagery_source_ids.orEmpty(),
      )
  upsertSurvey(preview)
  putForms(surveyId, forms)
  putMapLayers(surveyId, mapLayers)
  putSurveyConfig(surveyId, config)
  // The stored editor draft is the saved revision; unsaved working-copy edits are kept apart (see
  // `putSurveyWorkingCopyDraft` below) so the editor can offer to continue or discard them.
  if (workingCopy != null || existingDraft != null || surveyDef.entity_datasets.isNotEmpty()) {
    val mappedDraft =
      SurveyEditorDraftMapper.surveyEditorDraftFromProto(
        surveyDef = surveyDef,
        acl = effective.acl,
        surveyPreview = preview,
        forms = forms,
        config = config,
        mapLayers = mapLayers,
        entities = currentEntities,
      )
    putSurveyEditorDraft(surveyId, mappedDraft.preservingGeneratedLayers(existingDraft))
  }
  putSurveyWorkingCopyDraft(
    surveyId,
    workingCopy
      ?.takeIf { SurveyEditorDraftMapper.differsFromSaved(it, surveyDef) }
      ?.let {
        SurveyEditorDraftMapper.surveyEditorDraftFromWorkingCopyProto(
            workingCopy = it,
            acl = effective.acl,
            entities = currentEntities,
          )
          .preservingGeneratedLayers(surveyWorkingCopyDraft(surveyId) ?: existingDraft)
      },
  )
}

/**
 * Preserves sample designs from [existing] on any projected map layer whose saved definition didn't
 * carry its dataset's `sampling` block yet.
 */
private fun List<MapLayerItem>.preservingSampleDesigns(
  existing: SurveyEditorDraft?
): List<MapLayerItem> {
  val designsByDatasetId =
    existing
      ?.datasets
      ?.mapNotNull { ds -> ds.generator?.let { ds.id to it.toSampleDesign() } }
      ?.toMap()
  if (designsByDatasetId.isNullOrEmpty()) return this
  return map { layer ->
    val fallback =
      if (layer.sampleDesign == null) layer.datasetId?.let(designsByDatasetId::get) else null
    if (fallback != null) layer.copy(sampleDesign = fallback) else layer
  }
}

/**
 * This draft with the sample designs, schema, style, and (when the mapped layer has none) rows of
 * the generated Map layers in [existing], which the survey's runtime data doesn't fully carry.
 */
private fun SurveyEditorDraft.preservingGeneratedLayers(
  existing: SurveyEditorDraft?
): SurveyEditorDraft {
  val existingById =
    existing?.datasets?.mapNotNull { ds -> ds.generator?.let { ds.id to (ds to it) } }?.toMap()
  if (existingById.isNullOrEmpty()) return this
  return copy(
    datasets =
      datasets.map { ds ->
        val (existingDs, existingGen) = existingById[ds.id] ?: return@map ds
        val normalizedExisting = SamplePlotDatasets.normalizeSamplePlotDataset(existingDs)
        val existingNames = normalizedExisting.properties.map { it.name }.toSet()
        val extraDsProps =
          ds.properties.filterNot {
            it.name in existingNames ||
              it.name == SurveyEditorDerivation.ID_PROPERTY ||
              it.name == SurveyEditorDerivation.LABEL_PROPERTY
          }
        val dsGen = ds.generator
        val mergedGen =
          if (
            dsGen != null &&
              (dsGen.toSampleDesign() != existingGen.toSampleDesign() ||
                dsGen.areaSource != existingGen.areaSource)
          ) {
            dsGen.copy(gridSpacingAuto = existingGen.gridSpacingAuto)
          } else {
            existingGen.copy(lastRun = dsGen?.lastRun ?: existingGen.lastRun)
          }
        SamplePlotDatasets.normalizeSamplePlotDataset(
          ds.copy(
            geometryType = normalizedExisting.geometryType,
            keyProperty = normalizedExisting.keyProperty,
            labelProperty = normalizedExisting.labelProperty,
            properties = normalizedExisting.properties + extraDsProps,
            rows = if (ds.rows.isEmpty()) normalizedExisting.rows else ds.rows,
            style = normalizedExisting.style,
            generator = mergedGen,
          )
        )
      }
  )
}
