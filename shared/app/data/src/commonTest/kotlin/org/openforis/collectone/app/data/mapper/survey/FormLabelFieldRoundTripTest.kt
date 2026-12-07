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
import org.openforis.collectone.app.domain.exporter.publishedForm
import org.openforis.collectone.app.domain.exporter.toEditorDataset
import org.openforis.collectone.app.domain.model.SurveyConfig
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.FormDatasetLinks
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.app.domain.model.editor.SurveyEditorProjection

/** The label field picked in Form settings survives saving the survey and loading it again. */
class FormLabelFieldRoundTripTest {
  private val surveyId = "00000099-56d7-5c1d-9457-7457267120a3"
  private val form =
    EditorForm(
      formId = "site_visit",
      title = "Site visit",
      questions =
        listOf(
          EditorQuestion("q1", "location", EditorQuestionType.LOCATION, "Location"),
          EditorQuestion("q2", "site_name", EditorQuestionType.TEXT, "Site name"),
          EditorQuestion("q3", "remarks", EditorQuestionType.TEXT, "Remarks"),
        ),
    )
  private val survey =
    SurveyPreviewItem(
      id = surveyId,
      title = "Sites",
      description = "",
      location = "Nyeri, Kenya",
      isDownloaded = false,
      entityCount = 0,
      ownerEmail = "owner@example.org",
    )

  @Test
  fun chosenLabelField_survivesSaveAndReload() {
    val layer = FormDatasetLinks.newLinkedDataset(form, "d1", "site_visit", "Sites", "sites")
    assertEquals("site_name", layer.labelProperty)
    val draft =
      SurveyEditorDraft.blank(surveyId, title = "Sites")
        .copy(
          forms = listOf(SurveyEditorForm("site_visit", form)),
          datasets = listOf(layer.copy(labelProperty = "remarks")),
        )
    val projected =
      SurveyEditorProjection.project(
        draft = draft,
        previous = SurveyEditorDraft.blank(surveyId),
        surveyId = surveyId,
        forms = emptyList(),
        mapLayers = emptyList(),
        entities = emptyList(),
      )
    val published = draft.forms.associate { it.form.formId to draft.publishedForm(it) }
    val config = SurveyConfig(primaryForm = published.values.first(), formsById = published)
    val (surveyDef, acl) =
      ProtoSurveyMapper.surveyToProto(
        survey = survey,
        forms = projected.forms,
        mapLayers = projected.mapLayers,
        config = config,
        editorDraft = draft,
      )

    val restored =
      SurveyEditorDraftMapper.surveyEditorDraftFromProto(
        surveyDef = surveyDef,
        acl = acl,
        surveyPreview = survey,
        forms = projected.forms,
        config = config,
        mapLayers = projected.mapLayers,
        entities = projected.entities,
      )

    val restoredForm = restored.forms.single()
    val restoredLayer = restored.datasets.single()
    assertEquals(
      "remarks",
      FormDatasetLinks.labelQuestion(
          restoredForm.form,
          restoredLayer.toEditorDataset(restoredForm.key),
        )
        ?.name,
    )
    assertEquals("remarks", restoredLayer.labelProperty)
  }
}
