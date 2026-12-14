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
package org.openforis.collectone.app.data.mapper.survey

import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.app.domain.model.CachedProfile
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.InvitationStatus
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.domain.model.SurveyConfig
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.editor.Collaborator
import org.openforis.collectone.app.domain.model.editor.CollaboratorRole
import org.openforis.collectone.core.forms.model.FormDefinition
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.proto.forms.FormDef

/** A survey's [SurveyConfig] and Survey editor draft survive a trip through `SurveyDef`. */
class ProtoSurveyEditorRoundTripTest {
  private val plotVisit = FormDefinition(FormDef(form_id = "plot-visit", title = "Plot visit"))

  private val forms =
    listOf(
      FormPreviewItem(
        id = "plot-visit",
        title = "Plot visit",
        description = "Record a visit to a monitoring plot",
        version = "4",
        targetDatasetId = "monitoring_plots",
        targetDatasetName = "Monitoring plots",
        questionCount = 0,
        ctaLabel = "Visit plot",
      )
    )

  private val mapLayers =
    listOf(
      MapLayerItem(
        id = "layer-plots",
        label = "Monitoring plots",
        colorHex = 0xFF1565C0L,
        geometryType = GeometryType.POLYGON,
        isVisible = true,
        singularNoun = "plot",
        pluralNoun = "plots",
        datasetId = "monitoring_plots",
      )
    )

  private val survey =
    SurveyPreviewItem(
      id = "survey-1",
      title = "Shade tree monitoring",
      description = "Yearly shade tree census",
      location = "Nyeri, Kenya",
      isDownloaded = false,
      entityCount = 0,
      ownerEmail = "owner@example.org",
    )

  private val config =
    SurveyConfig(
      primaryForm = plotVisit,
      formsById = mapOf("plot-visit" to plotVisit),
      purposeIds = listOf("eudr"),
      programIds = listOf("program-1"),
      collaborators =
        listOf(
          Collaborator(
            email = "collector@example.org",
            role = CollaboratorRole.DATA_COLLECTOR,
            status = InvitationStatus.ACCEPTED,
            userId = "user-2",
            profile = CachedProfile(displayName = "Amina Otieno", cachedOn = "2026-04-01"),
          )
        ),
      ownerProfile = CachedProfile(displayName = "Owner", photoUrl = "avatar:3"),
    )

  @Test
  fun surveyConfig_roundTrips() {
    val (surveyDef, acl) =
      ProtoSurveyMapper.surveyToProto(
        survey = survey,
        forms = forms,
        mapLayers = mapLayers,
        config = config,
        editorDraft = null,
      )

    assertEquals(config, ProtoSurveyMapper.surveyConfigFromProto(surveyDef, acl))
  }

  @Test
  fun surveyEditorDraft_isUnchangedByAnotherTripThroughTheProto() {
    val (surveyDef, acl) =
      ProtoSurveyMapper.surveyToProto(
        survey = survey,
        forms = forms,
        mapLayers = mapLayers,
        config = config,
        editorDraft = null,
      )
    val draft =
      SurveyEditorDraftMapper.surveyEditorDraftFromWorkingCopyProto(surveyDef, acl, emptyList())

    val (savedDef, savedAcl) =
      ProtoSurveyMapper.surveyToProto(
        survey = survey,
        forms = forms,
        mapLayers = mapLayers,
        config = config,
        editorDraft = draft,
      )

    assertEquals(
      draft,
      SurveyEditorDraftMapper.surveyEditorDraftFromWorkingCopyProto(
        savedDef,
        savedAcl,
        emptyList(),
      ),
    )
  }
}
