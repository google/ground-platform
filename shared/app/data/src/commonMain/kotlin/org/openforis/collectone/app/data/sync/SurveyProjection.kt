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
  val mapLayers = ProtoSurveyMapper.mapLayersFromProto(surveyDef)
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
      .copy(isDownloaded = isDownloaded)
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
    putSurveyEditorDraft(surveyId, mappedDraft)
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
      },
  )
}
