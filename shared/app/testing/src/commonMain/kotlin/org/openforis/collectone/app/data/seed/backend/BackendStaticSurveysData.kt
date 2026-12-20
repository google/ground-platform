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

import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.MapThumbnailTheme
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.editor.PeerDataVisibility
import org.openforis.collectone.app.domain.model.editor.SharingPolicy
import org.openforis.collectone.app.domain.model.thumbnail.SurveyThumbnailGenerator
import org.openforis.collectone.core.forms.model.FormDefinition
import org.openforis.collectone.ui.WorkbenchExampleForm

/** Hardcoded sample surveys, forms, and XForms presets for the sample data. */
object BackendStaticSurveysData {
  fun builtInFallbackFormForForm(form: FormPreviewItem): FormDefinition =
    SampleFallbackForms.fallbackFormFor(form)

  /**
   * Default sample surveys shared with the user, including the 5 swappable Workbench Example
   * Surveys (each with its own preloaded entities, sample submissions, geometries, map layers, and
   * XForms definition) plus a remote undownloaded survey for offline download testing. Each is
   * owned by a person and optionally belongs to an organization ([SampleOrganizationsData]).
   */
  /** The default sample survey opened by sample fixtures (Kenya Coffee showcase). */
  const val DEFAULT_ACTIVE_SURVEY_ID = "00000033-6b50-51cd-ac94-baea2ea06d65"

  /** The sample survey that's already closed (its outcome question is due). */
  const val CLOSED_SURVEY_ID = "00000032-8d62-5717-8074-f4917e0cd76d"

  /** When [CLOSED_SURVEY_ID] was closed: more than 90 days before the sample data's dates. */
  const val CLOSED_SURVEY_CLOSED_AT = "2026-05-29T14:00:00Z"

  fun defaultSampleSurveys(): List<SurveyPreviewItem> =
    (listOf(
        SurveyPreviewItem(
          id = "00000036-1a1c-5c51-997f-28b67d813aa3",
          title = "Simple Point & Land Use Survey",
          description =
            "Single GPS point (map pan allowed, <= 10m accuracy required) and land-use classification. Forms auto-create land_use_observations entities via save_to.",
          location = "Arusha, Tanzania",
          surveyArea = BackendStaticSurveyEditorData.arushaSurveyArea(),
          isDownloaded = true,
          thumbnailTheme = MapThumbnailTheme.SAVANNA,
          entityCount = 3,
          sharingPolicy = SharingPolicy.PUBLIC,
          peerDataVisibility = PeerDataVisibility.ALL,
        ),
        SurveyPreviewItem(
          id = "00000034-c088-5ab9-8b98-e6bccb3dca71",
          title = "Sample Plot Forest Assessment Survey",
          description =
            "Predefined permanent sample plot entities (SP-01 to SP-05) with forest stand assessment form: selecting the sample plot entity, taking a canopy photo, canopy cover %, and basal area.",
          location = "Pará, Brazil",
          surveyArea = BackendStaticSurveyEditorData.paraSurveyArea(),
          isDownloaded = true,
          thumbnailTheme = MapThumbnailTheme.RAINFOREST,
          entityCount = 5,
        ),
        SurveyPreviewItem(
          id = "00000031-ffc6-5c8e-934c-d14ec07533ad",
          title = "Commodity Plot Perimeter & Center Mapping (EUDR)",
          description =
            "Map the boundary of a forest-risk commodity plot (GPS override / manual pan allowed) and capture the plot center point. Forms auto-create commodity_plots entities via save_to.",
          location = "Ashanti Region, Ghana",
          surveyArea = BackendStaticSurveyEditorData.ashantiSurveyArea(),
          isDownloaded = true,
          thumbnailTheme = MapThumbnailTheme.WATERSHED,
          entityCount = 3,
          sharingPolicy = SharingPolicy.ANYONE_WITH_LINK,
          peerDataVisibility = PeerDataVisibility.OWN_ONLY,
        ),
        SurveyPreviewItem(
          id = "00000032-8d62-5717-8074-f4917e0cd76d",
          title = "Household Panel Survey (Past Individuals)",
          description =
            "Household longitudinal survey using a preloaded roster of past household individuals (IND-101 to IND-106) for residency reconciliation, occupation updates, and new member enrollment.",
          location = "Kakamega, Western Province",
          surveyArea = BackendStaticSurveyEditorData.kakamegaSurveyArea(),
          isDownloaded = true,
          thumbnailTheme = MapThumbnailTheme.COASTAL_DELTA,
          entityCount = 6,
          // Closed months ago without answering "What happened with this data?", so the web
          // surveys page shows the "Was this data used?" badge.
          state = SurveyLifecycleState.CLOSED,
          closedAt = CLOSED_SURVEY_CLOSED_AT,
        ),
        SurveyPreviewItem(
          id = "00000033-6b50-51cd-ac94-baea2ea06d65",
          title = "Kenya Coffee Traceability & Shade-Tree Survey",
          description =
            "EUDR traceability polygon mapping, shade-tree biodiversity inventory, and cooperative coffee parcel monitoring in Nyeri County.",
          location = "Nyeri County, Kenya",
          surveyArea = BackendStaticSurveyEditorData.kenyaSurveyArea(),
          isDownloaded = true,
          thumbnailTheme = MapThumbnailTheme.HIGHLAND_AGRI,
          entityCount = 5,
        ),
        SurveyPreviewItem(
          id = AllQuestionTypesShowcaseData.SURVEY_ID,
          title = "All Question Types & Validation Showcase",
          description =
            "Two-form test survey: one form with every supported question type (all optional and skippable, with no GPS accuracy or distance blocks) and a second form demonstrating diverse validation checks (excluding GPS accuracy and required).",
          location = "Geneva, Switzerland",
          surveyArea = AllQuestionTypesShowcaseData.surveyArea(),
          isDownloaded = true,
          thumbnailTheme = MapThumbnailTheme.HIGHLAND_AGRI,
          entityCount = 0,
          sharingPolicy = SharingPolicy.PUBLIC,
          peerDataVisibility = PeerDataVisibility.ALL,
        ),
        SurveyPreviewItem(
          id = BackendStaticEntitiesData.GOOGLE_EARTH_SURVEY_ID,
          title = "Peatland & Canopy Change Interpretation (Google Earth)",
          description =
            "Visual interpretation of predefined permanent sample plots (PLT-GE-01 to PLT-GE-05) in Google Earth 3D & historical imagery: land-use transition, canopy stratum, crown cover %, disturbance drivers, and EUDR deforestation-free status (`save_to` updates `marker-symbol` ○ → ◐ → ✓).",
          location = "Central Kalimantan, Indonesia",
          surveyArea = BackendStaticSurveyEditorData.kalimantanSurveyArea(),
          isDownloaded = true,
          thumbnailTheme = MapThumbnailTheme.RAINFOREST,
          entityCount = 5,
          sharingPolicy = SharingPolicy.PUBLIC,
          peerDataVisibility = PeerDataVisibility.ALL,
        ),
        SurveyPreviewItem(
          id = "00000035-caf4-571e-b907-f506f92666ab",
          title = "Mekong Delta Mangrove Restoration",
          description =
            "Coastal shoreline erosion monitoring and sapling survival rate audits across intertidal restoration zones.",
          location = "Cần Thơ, Vietnam",
          surveyArea = BackendStaticSurveyEditorData.mekongDeltaSurveyArea(),
          isDownloaded = false,
          thumbnailTheme = MapThumbnailTheme.PEATLAND,
          entityCount = 204,
          sharingPolicy = SharingPolicy.ORGANIZATION,
          peerDataVisibility = PeerDataVisibility.ALL,
        ),
      ) + BackendStaticTemplateSurveysData.templateSurveys())
      .map { survey ->
        val orgId = BackendStaticOrganizationsData.organizationIdForSurvey(survey.id)
        val imageryIds = survey.imagerySourceIds.ifEmpty { defaultImagerySourceIds(orgId) }
        survey.copy(
          ownerEmail = BackendStaticOrganizationsData.ownerEmailForSurvey(survey.id),
          organizationId = orgId,
          imagerySourceIds = imageryIds,
          thumbnail =
            SurveyThumbnailGenerator.fromRuntime(
              surveyArea = survey.surveyArea,
              mapLayers = BackendStaticMapLayersData.mapLayersForSurvey(survey.id),
              entities = BackendStaticEntitiesData.entitiesForSurvey(survey.id),
            ),
        )
      }

  private fun defaultImagerySourceIds(organizationId: String?): List<String> {
    val organizations = BackendStaticOrganizationsData.defaultOrganizations()
    val allUsersIds =
      organizations.firstOrNull { it.isAllUsers }?.imagerySources?.map { it.id }.orEmpty()
    val orgIds =
      organizationId
        ?.let { id -> organizations.firstOrNull { it.id == id && !it.isAllUsers } }
        ?.imagerySources
        ?.map { it.id }
        .orEmpty()
    return allUsersIds + orgIds
  }

  /** Maps a [WorkbenchExampleForm] to its canonical Example Survey ID. */
  fun surveyIdForExampleForm(example: WorkbenchExampleForm): String =
    when (example) {
      WorkbenchExampleForm.SINGLE_POINT_LAND_USE -> "00000036-1a1c-5c51-997f-28b67d813aa3"
      WorkbenchExampleForm.SAMPLE_PLOTS_FOREST_ASSESSMENT -> "00000034-c088-5ab9-8b98-e6bccb3dca71"
      WorkbenchExampleForm.COMMODITY_PERIMETER_AND_CENTER -> "00000031-ffc6-5c8e-934c-d14ec07533ad"
      WorkbenchExampleForm.HOUSEHOLD_SURVEY_PAST_INDIVIDUALS ->
        "00000032-8d62-5717-8074-f4917e0cd76d"
      WorkbenchExampleForm.ALL_FIELD_TYPES -> "00000033-6b50-51cd-ac94-baea2ea06d65"
      WorkbenchExampleForm.GOOGLE_EARTH_PLOT_INTERPRETATION ->
        BackendStaticEntitiesData.GOOGLE_EARTH_SURVEY_ID
    }

  /** Maps an Example Survey ID to its corresponding [WorkbenchExampleForm]. */
  fun exampleFormForSurveyId(surveyId: String): WorkbenchExampleForm =
    when (surveyId) {
      "00000036-1a1c-5c51-997f-28b67d813aa3" -> WorkbenchExampleForm.SINGLE_POINT_LAND_USE
      "00000034-c088-5ab9-8b98-e6bccb3dca71" -> WorkbenchExampleForm.SAMPLE_PLOTS_FOREST_ASSESSMENT
      "00000031-ffc6-5c8e-934c-d14ec07533ad" -> WorkbenchExampleForm.COMMODITY_PERIMETER_AND_CENTER
      "00000032-8d62-5717-8074-f4917e0cd76d" ->
        WorkbenchExampleForm.HOUSEHOLD_SURVEY_PAST_INDIVIDUALS
      BackendStaticEntitiesData.GOOGLE_EARTH_SURVEY_ID ->
        WorkbenchExampleForm.GOOGLE_EARTH_PLOT_INTERPRETATION
      else -> WorkbenchExampleForm.ALL_FIELD_TYPES
    }

  /** Returns the preloaded entity count for [surveyId] without allocating entity lists. */
  fun preloadedEntityCountForSurvey(surveyId: String): Int =
    when {
      BackendStaticTemplateSurveysData.isTemplateSurvey(surveyId) -> 0
      surveyId == "00000036-1a1c-5c51-997f-28b67d813aa3" -> 3
      surveyId == "00000034-c088-5ab9-8b98-e6bccb3dca71" -> 5
      surveyId == "00000031-ffc6-5c8e-934c-d14ec07533ad" -> 3
      surveyId == "00000032-8d62-5717-8074-f4917e0cd76d" -> 6
      surveyId == BackendStaticEntitiesData.GOOGLE_EARTH_SURVEY_ID -> 5
      surveyId == AllQuestionTypesShowcaseData.SURVEY_ID -> 0
      else -> 5
    }

  /** Returns the preloaded submission count for [surveyId] without allocating submission lists. */
  fun preloadedSubmissionCountForSurvey(surveyId: String): Int =
    when {
      BackendStaticTemplateSurveysData.isTemplateSurvey(surveyId) -> 0
      surveyId == "00000036-1a1c-5c51-997f-28b67d813aa3" -> 3
      surveyId == "00000034-c088-5ab9-8b98-e6bccb3dca71" -> 3
      surveyId == "00000031-ffc6-5c8e-934c-d14ec07533ad" -> 3
      surveyId == "00000032-8d62-5717-8074-f4917e0cd76d" -> 4
      surveyId == BackendStaticEntitiesData.GOOGLE_EARTH_SURVEY_ID -> 3
      surveyId == AllQuestionTypesShowcaseData.SURVEY_ID -> 0
      else -> 9
    }

  /** Returns the preloaded [FormPreviewItem] list for [surveyId]. */
  fun formsForSurvey(surveyId: String): List<FormPreviewItem> {
    BackendStaticTemplateSurveysData.formsForSurvey(surveyId)?.let {
      return it
    }
    return when (surveyId) {
      "00000036-1a1c-5c51-997f-28b67d813aa3" ->
        listOf(
          FormPreviewItem(
            id = "form-single-point-land-use",
            title = "Simple Point & Land Use Observation",
            description =
              "Collect a single point (map pan allowed, <= 10m GPS accuracy required) and primary land-use category. Auto-saves to land_use_observations entity dataset.",
            version = "2026092401",
            targetDatasetId = "land_use_observations",
            targetDatasetName = "Land Use Observations",
            targetTypeNoun = "Land Use Observation",
            questionCount = 3,
            collectDataButtonLabel = "Collect Point & Land Use",
            requiresEntity = false,
            hasEntitySelectQuestion = false,
            openInGoogleEarth = false,
          )
        )
      "00000034-c088-5ab9-8b98-e6bccb3dca71" ->
        listOf(
          FormPreviewItem(
            id = "form-sample-plots-forest",
            title = "Sample Plot Entity & Forest Stand Assessment",
            description =
              "Select a predefined sample plot entity (SP-01 to SP-05), capture an upward canopy photo, and record canopy closure %, dominant species, basal area, sapling count, and disturbances.",
            version = "2026092401",
            targetDatasetId = "sample_plots",
            targetDatasetName = "Permanent Forest Sample Plots",
            targetTypeNoun = "Permanent Forest Sample Plot",
            questionCount = 9,
            collectDataButtonLabel = "Assess Forest Sample Plot",
            hasEntitySelectQuestion = true,
            openInGoogleEarth = false,
          )
        )
      "00000031-ffc6-5c8e-934c-d14ec07533ad" ->
        listOf(
          FormPreviewItem(
            id = "form-commodity-perimeter-center",
            title = "Commodity Plot Perimeter & Center Mapping",
            description =
              "Map the perimeter of a forest-risk commodity plot (manual pan / GPS override allowed) and capture the plot center point. Auto-saves to commodity_plots entity dataset.",
            version = "2026092401",
            targetDatasetId = "commodity_plots",
            targetDatasetName = "Commodity Plots",
            targetTypeNoun = "Commodity Plot",
            questionCount = 6,
            collectDataButtonLabel = "Map Plot Perimeter & Center",
            requiresEntity = false,
            hasEntitySelectQuestion = false,
            openInGoogleEarth = false,
          )
        )
      "00000032-8d62-5717-8074-f4917e0cd76d" ->
        listOf(
          FormPreviewItem(
            id = "form-household-past-individuals",
            title = "Household Follow-Up Survey (Past Individuals)",
            description =
              "Select a preloaded past individual (IND-101 to IND-106), reconcile residency & livelihood status since the 2022 baseline wave, and enroll new household members.",
            version = "2026092401",
            targetDatasetId = "past_individuals",
            targetDatasetName = "Preloaded Past Household Individuals",
            targetTypeNoun = "Preloaded Past Household Individual",
            questionCount = 11,
            collectDataButtonLabel = "Conduct Household Follow-Up",
            hasEntitySelectQuestion = true,
            openInGoogleEarth = true,
          )
        )
      BackendStaticEntitiesData.GOOGLE_EARTH_SURVEY_ID ->
        listOf(
          FormPreviewItem(
            id = "form-google-earth-interpretation",
            title = "Peatland & Canopy Change Interpretation (Google Earth)",
            description =
              "Interpret predefined sample plots (PLT-GE-01 to PLT-GE-05) in Google Earth 3D & historical imagery: land-use transition, canopy stratum, crown cover %, disturbance drivers, and deforestation-free status (`save_to` updates `marker-symbol` ○ → ◐ → ✓).",
            version = "1",
            targetDatasetId = "interpretation_plots",
            targetDatasetName = "Satellite Interpretation Sample Plots",
            targetTypeNoun = "Satellite Interpretation Sample Plot",
            questionCount = 7,
            collectDataButtonLabel = "Interpret Sample Plot",
            requiresEntity = true,
            hasEntitySelectQuestion = true,
            openInGoogleEarth = true,
          )
        )
      AllQuestionTypesShowcaseData.SURVEY_ID -> AllQuestionTypesShowcaseData.forms()
      else -> defaultForms()
    }
  }

  /**
   * Sample forms configured in the active survey, including 5 entity-targeted forms and 1
   * standalone ("Log Only") form (`targetDatasetId = ""`, `requiresEntity == false`).
   */
  fun defaultForms(): List<FormPreviewItem> =
    listOf(
      FormPreviewItem(
        id = "form-eudr-baseline",
        title = "EUDR Parcel Baseline Registration",
        description =
          "Parcel perimeter georeferencing, deforestation-free attestation, and cultivar count (`save_to` updates `marker-symbol` ○ → ◐ → ✓).",
        version = "v2026.09.1",
        targetDatasetId = "coffee_parcels",
        targetDatasetName = "Smallholder Coffee Parcels",
        targetTypeNoun = "Coffee Parcel",
        questionCount = 8,
        collectDataButtonLabel = "Register baseline parcel",
        hasEntitySelectQuestion = true,
        openInGoogleEarth = true,
      ),
      FormPreviewItem(
        id = "form-household-interview",
        title = "Smallholder Household Socio-Economic Survey",
        description =
          "Grower household interview, farm income diversification, and cooperative membership (`save_to` updates `marker-symbol` ○ → ◐ → ✓).",
        version = "v2026.09.1",
        targetDatasetId = "coffee_parcels",
        targetDatasetName = "Smallholder Coffee Parcels",
        targetTypeNoun = "Coffee Parcel",
        questionCount = 6,
        collectDataButtonLabel = "Interview household",
        hasEntitySelectQuestion = true,
        openInGoogleEarth = true,
      ),
      FormPreviewItem(
        id = "form-shade-canopy-audit",
        title = "Seasonal Shade Tree & Canopy Audit",
        description =
          "Longitudinal multi-wave monitoring of native shade tree survival, canopy percentage, and soil moisture.",
        version = "v2026.09.2",
        targetDatasetId = "shade_monitoring_plots",
        targetDatasetName = "Shade Tree Monitoring Plots",
        targetTypeNoun = "Shade Tree Monitoring Plot",
        questionCount = 11,
        collectDataButtonLabel = "Record canopy audit",
        hasEntitySelectQuestion = true,
        openInGoogleEarth = true,
      ),
      FormPreviewItem(
        id = "form-deforestation-alert",
        title = "GLAD Canopy Disturbance Alert Verification",
        description =
          "Field ground-truthing of satellite canopy disturbance and deforestation alerts.",
        version = "v2026.09.2",
        targetDatasetId = "shade_monitoring_plots",
        targetDatasetName = "Shade Tree Monitoring Plots",
        targetTypeNoun = "Shade Tree Monitoring Plot",
        questionCount = 5,
        collectDataButtonLabel = "Validate alert",
        hasEntitySelectQuestion = true,
        openInGoogleEarth = true,
      ),
      FormPreviewItem(
        id = "form-water-quality",
        title = "Washing Station Effluent & Water Check",
        description =
          "Periodic water pH, turbidity, and eco-pulper recycling inspection at cooperative stations.",
        version = "v2026.08.4",
        targetDatasetId = "washing_stations",
        targetDatasetName = "Cooperative Washing Stations",
        targetTypeNoun = "Cooperative Washing Station",
        questionCount = 6,
        collectDataButtonLabel = "Inspect water effluent",
        hasEntitySelectQuestion = true,
        openInGoogleEarth = true,
      ),
      FormPreviewItem(
        id = "form-pest-disease-sighting",
        title = "Opportunistic Berry Borer & Rust Sighting",
        description =
          "Standalone field observation log for coffee berry borer (Hypothenemus hampei), leaf rust hotspots, or roadside erosion not tied to a registered parcel.",
        version = "v2026.09.1",
        targetDatasetId = "",
        targetDatasetName = "",
        questionCount = 5,
        collectDataButtonLabel = "Log field sighting",
        hasEntitySelectQuestion = false,
      ),
    )
}
