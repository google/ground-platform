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
package org.openforis.collectone.v2.app.data.seed.backend

import org.openforis.collectone.v2.app.data.seed.GlobalLibrarySeedData
import org.openforis.collectone.v2.app.domain.exporter.publishedForm
import org.openforis.collectone.v2.app.domain.model.FormAvailability
import org.openforis.collectone.v2.app.domain.model.FormPreviewItem
import org.openforis.collectone.v2.app.domain.model.MapLayerItem
import org.openforis.collectone.v2.app.domain.model.MapThumbnailTheme
import org.openforis.collectone.v2.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.v2.app.domain.model.editor.DatasetIds
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.editor.EditorSaveTo
import org.openforis.collectone.v2.app.domain.model.editor.FormDatasetLinks
import org.openforis.collectone.v2.app.domain.model.editor.GeometryCapture
import org.openforis.collectone.v2.app.domain.model.editor.PeerDataVisibility
import org.openforis.collectone.v2.app.domain.model.editor.SaveToMode
import org.openforis.collectone.v2.app.domain.model.editor.SaveToRules
import org.openforis.collectone.v2.app.domain.model.editor.SharingPolicy
import org.openforis.collectone.v2.app.domain.model.editor.SharingSettings
import org.openforis.collectone.v2.app.domain.model.editor.SurveyDetails
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorProjection
import org.openforis.collectone.v2.app.domain.model.editor.TemplateOrigin
import org.openforis.collectone.v2.app.domain.model.hasGeometry
import org.openforis.collectone.v2.app.domain.model.library.FormTemplate
import org.openforis.collectone.v2.app.domain.model.library.LocalizedText
import org.openforis.collectone.v2.app.domain.model.library.PurposePack
import org.openforis.collectone.v2.core.forms.model.FormDefinition
import org.openforis.collectone.v2.core.ids.RecordIds

/**
 * One preseeded survey per global [FormTemplate] in [GlobalLibrarySeedData], owned by the sample
 * `"Template testers"` organization so every library template can be tested end-to-end out of the
 * box.
 */
object BackendStaticTemplateSurveysData {
  private const val SURVEY_ID_NAMESPACE = "collect-one:template-survey"

  private data class BuiltTemplateSurvey(
    val survey: SurveyPreviewItem,
    val forms: List<FormPreviewItem>,
    val mapLayers: List<MapLayerItem>,
    val compiledForm: FormDefinition,
  )

  private val builtBySurveyId: Map<String, BuiltTemplateSurvey> by lazy {
    val library = GlobalLibrarySeedData.library()
    val themes = MapThumbnailTheme.entries
    library.formTemplates
      .mapIndexed { index, template ->
        buildForTemplate(template, library.purposePacks, themes[index % themes.size])
      }
      .associateBy { it.survey.id }
  }

  private val compiledFormById: Map<String, FormDefinition> by lazy {
    builtBySurveyId.values.associate { built -> built.forms.first().id to built.compiledForm }
  }

  /** One sample [SurveyPreviewItem] for each global form template. */
  fun templateSurveys(): List<SurveyPreviewItem> = builtBySurveyId.values.map { it.survey }

  /** Whether [surveyId] is one of the preseeded template-tester surveys. */
  fun isTemplateSurvey(surveyId: String): Boolean = surveyId in builtBySurveyId

  /** Preloaded forms for [surveyId], or `null` if [surveyId] is not a template survey. */
  fun formsForSurvey(surveyId: String): List<FormPreviewItem>? = builtBySurveyId[surveyId]?.forms

  /** Preloaded map layers for [surveyId], or `null` if [surveyId] is not a template survey. */
  fun mapLayersForSurvey(surveyId: String): List<MapLayerItem>? =
    builtBySurveyId[surveyId]?.mapLayers

  /** Compiled [FormDefinition] for template survey form [formId], or `null` if unknown. */
  fun compiledFormFor(formId: String): FormDefinition? = compiledFormById[formId]

  /** Primary [FormDefinition] for template survey [surveyId], or `null` if unknown. */
  fun primaryFormForSurvey(surveyId: String): FormDefinition? =
    builtBySurveyId[surveyId]?.compiledForm

  private fun buildForTemplate(
    template: FormTemplate,
    packs: List<PurposePack>,
    theme: MapThumbnailTheme,
  ): BuiltTemplateSurvey {
    val surveyId = RecordIds.deterministicId(SURVEY_ID_NAMESPACE, template.id)
    val title = template.title.get(LocalizedText.DEFAULT_LANGUAGE).ifBlank { template.form.title }
    val description = template.description.get(LocalizedText.DEFAULT_LANGUAGE)
    val matchingPack = packs.firstOrNull { pack ->
      pack.effectiveStarterTemplates.any { template.id in it.formTemplateIds }
    }
    val matchingStarter =
      matchingPack?.effectiveStarterTemplates?.firstOrNull { template.id in it.formTemplateIds }

    val baseQuestions =
      template.form.questions.map { q ->
        if (q.type.isGeometry && q.capture == GeometryCapture.GPS_ONLY) {
          q.copy(capture = GeometryCapture.GPS_OR_MAP)
        } else {
          q
        }
      }
    val questions =
      if (template.form.hasGeometry) {
        baseQuestions
      } else {
        listOf(
          EditorQuestion(
            key = "location",
            name = "location",
            type = EditorQuestionType.LOCATION,
            label = "Record site location",
            required = true,
            capture = GeometryCapture.GPS_OR_MAP,
          )
        ) + baseQuestions
      }

    val formId = "form-template-${template.id.replace('_', '-')}"
    val editorForm =
      template.form.copy(
        formId = formId,
        title = title,
        questions = questions,
        availability = FormAvailability.BOTH,
        saveTo = EditorSaveTo(mode = SaveToMode.CREATE),
        templateOrigin = TemplateOrigin.of(template),
      )
    val formEntry = SurveyEditorForm(key = "f1", form = editorForm)
    val dataset =
      FormDatasetLinks.newLinkedDataset(
        form = editorForm,
        key = "d1",
        formKey = formEntry.key,
        displayName = title,
        id = DatasetIds.forName(title, takenIds = emptyList()),
      )
    val sharing =
      SharingSettings(
        ownerEmail = BackendStaticOrganizationsData.SIGNED_IN_EMAIL,
        policy = SharingPolicy.ORGANIZATION,
        peerDataVisibility = PeerDataVisibility.ALL,
      )
    val draft =
      SurveyEditorDraft(
        details =
          SurveyDetails(
            surveyId = surveyId,
            title = title,
            description = description,
            organizationId = BackendStaticOrganizationsData.TEMPLATE_TESTERS,
            purposeIds = listOfNotNull(matchingPack?.id),
            programIds = matchingStarter?.programIds.orEmpty(),
          ),
        sharing = sharing,
        forms = listOf(formEntry),
        datasets = SaveToRules.inheritConcepts(editorForm, formEntry.key, listOf(dataset)),
        nextKeyId = 3,
      )
    val projected =
      SurveyEditorProjection.project(
        draft = draft,
        previous = SurveyEditorDraft(details = draft.details, sharing = sharing),
        surveyId = surveyId,
        forms = emptyList(),
        mapLayers = emptyList(),
        entities = emptyList(),
      )
    val compiledForm = draft.publishedForm(formEntry)
    val survey =
      SurveyPreviewItem(
        id = surveyId,
        title = title,
        description = description,
        location = "Template sandbox",
        isDownloaded = true,
        thumbnailTheme = theme,
        entityCount = 0,
        sharingPolicy = SharingPolicy.ORGANIZATION,
        peerDataVisibility = PeerDataVisibility.ALL,
      )
    return BuiltTemplateSurvey(
      survey = survey,
      forms = projected.forms,
      mapLayers = projected.mapLayers,
      compiledForm = compiledForm,
    )
  }
}
