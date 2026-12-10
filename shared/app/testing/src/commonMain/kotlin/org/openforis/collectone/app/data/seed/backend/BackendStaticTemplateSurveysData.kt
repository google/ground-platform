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
package org.openforis.collectone.app.data.seed.backend

import org.openforis.collectone.app.data.seed.GlobalLibrarySeedData
import org.openforis.collectone.app.domain.exporter.publishedForm
import org.openforis.collectone.app.domain.model.FormAvailability
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.domain.model.MapThumbnailTheme
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.editor.DatasetIds
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EditorSaveTo
import org.openforis.collectone.app.domain.model.editor.FormDatasetLinks
import org.openforis.collectone.app.domain.model.editor.GeometryCapture
import org.openforis.collectone.app.domain.model.editor.PeerDataVisibility
import org.openforis.collectone.app.domain.model.editor.SaveToMode
import org.openforis.collectone.app.domain.model.editor.SaveToRules
import org.openforis.collectone.app.domain.model.editor.SharingPolicy
import org.openforis.collectone.app.domain.model.editor.SharingSettings
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.app.domain.model.editor.SurveyDetails
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.app.domain.model.editor.SurveyEditorProjection
import org.openforis.collectone.app.domain.model.editor.TemplateOrigin
import org.openforis.collectone.app.domain.model.hasGeometry
import org.openforis.collectone.app.domain.model.library.FormTemplate
import org.openforis.collectone.app.domain.model.library.LocalizedText
import org.openforis.collectone.app.domain.model.library.PurposePack
import org.openforis.collectone.core.forms.model.FormDefinition
import org.openforis.collectone.core.ids.RecordIds
import org.openforis.collectone.map.LatLng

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

  private data class TemplateLocation(
    val locationLabel: String,
    val surveyArea: SurveyArea,
    val theme: MapThumbnailTheme,
  )

  private fun rectangularSurveyArea(
    name: String,
    lat: Double,
    lng: Double,
    zoom: Double = 12.5,
    halfLat: Double = 0.025,
    halfLng: Double = 0.030,
  ): SurveyArea =
    SurveyArea(
      name = name,
      center = LatLng(lat, lng),
      zoom = zoom,
      parts =
        listOf(
          listOf(
            LatLng(lat + halfLat, lng - halfLng),
            LatLng(lat + halfLat, lng + halfLng),
            LatLng(lat - halfLat, lng + halfLng),
            LatLng(lat - halfLat, lng - halfLng),
          )
        ),
    )

  /**
   * Representative real-world AOI per global form template so every template survey renders a
   * distinct satellite thumbnail and opens on a relevant field landscape.
   */
  private val TEMPLATE_LOCATIONS: Map<String, TemplateLocation> =
    mapOf(
      "producer_profile" to
        TemplateLocation(
          locationLabel = "Huila, Colombia",
          surveyArea = rectangularSurveyArea("Pitalito Valley, Huila", 1.8537, -76.0507),
          theme = MapThumbnailTheme.HIGHLAND_AGRI,
        ),
      "eudr_plot_registration" to
        TemplateLocation(
          locationLabel = "Nawa Region, Côte d'Ivoire",
          surveyArea = rectangularSurveyArea("Soubré Cocoa Belt, Nawa", 5.7856, -6.5939),
          theme = MapThumbnailTheme.WATERSHED,
        ),
      "uk_frc_plot_registration" to
        TemplateLocation(
          locationLabel = "Mato Grosso, Brazil",
          surveyArea =
            rectangularSurveyArea("Sinop Transition Zone, Mato Grosso", -11.8608, -55.5095),
          theme = MapThumbnailTheme.SAVANNA,
        ),
      "ferm_monitoring_wave" to
        TemplateLocation(
          locationLabel = "Oromia, Ethiopia",
          surveyArea = rectangularSurveyArea("Bale Highlands, Oromia", 7.1300, 39.9800),
          theme = MapThumbnailTheme.HIGHLAND_AGRI,
        ),
      "protected_area_patrol" to
        TemplateLocation(
          locationLabel = "Puntarenas, Costa Rica",
          surveyArea = rectangularSurveyArea("Corcovado Buffer Zone, Osa", 8.5450, -83.5700),
          theme = MapThumbnailTheme.RAINFOREST,
        ),
      "community_land_mapping" to
        TemplateLocation(
          locationLabel = "Petén, Guatemala",
          surveyArea =
            rectangularSurveyArea("Uaxactún Forest Concession, Petén", 17.3940, -89.6330),
          theme = MapThumbnailTheme.RAINFOREST,
        ),
      "lulc_ground_truth" to
        TemplateLocation(
          locationLabel = "Chiang Mai, Thailand",
          surveyArea = rectangularSurveyArea("Mae Chaem Watershed, Chiang Mai", 18.5000, 98.3650),
          theme = MapThumbnailTheme.WATERSHED,
        ),
      "deforestation_activity_assessment" to
        TemplateLocation(
          locationLabel = "Madre de Dios, Peru",
          surveyArea =
            rectangularSurveyArea("Tambopata Frontier, Madre de Dios", -12.6000, -69.2500),
          theme = MapThumbnailTheme.RAINFOREST,
        ),
      "forest_carbon_inventory_plot" to
        TemplateLocation(
          locationLabel = "Tshopo, DR Congo",
          surveyArea = rectangularSurveyArea("Yangambi Biosphere Reserve, Tshopo", 0.7850, 24.4600),
          theme = MapThumbnailTheme.PEATLAND,
        ),
      "timber_harvest_felling" to
        TemplateLocation(
          locationLabel = "Sabah, Malaysia",
          surveyArea = rectangularSurveyArea("Deramakot Forest Reserve, Sabah", 5.3600, 117.4300),
          theme = MapThumbnailTheme.RAINFOREST,
        ),
    )

  private val DEFAULT_TEMPLATE_LOCATION =
    TemplateLocation(
      locationLabel = "Lazio, Italy",
      surveyArea = rectangularSurveyArea("Sabina Hills, Lazio", 42.2300, 12.6900),
      theme = MapThumbnailTheme.HIGHLAND_AGRI,
    )

  private val builtBySurveyId: Map<String, BuiltTemplateSurvey> by lazy {
    val library = GlobalLibrarySeedData.library()
    library.formTemplates
      .map { template ->
        buildForTemplate(
          template = template,
          packs = library.purposePacks,
          location = TEMPLATE_LOCATIONS[template.id] ?: DEFAULT_TEMPLATE_LOCATION,
        )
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
    location: TemplateLocation,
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
            surveyArea = location.surveyArea,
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
        location = location.locationLabel,
        surveyArea = location.surveyArea,
        isDownloaded = true,
        thumbnailTheme = location.theme,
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
