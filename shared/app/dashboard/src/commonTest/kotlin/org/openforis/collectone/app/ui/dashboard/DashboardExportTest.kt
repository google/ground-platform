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
@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package org.openforis.collectone.app.ui.dashboard

import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.datasource.local.store.seededStore
import org.openforis.collectone.app.data.repository.AuthRepositoryImpl
import org.openforis.collectone.app.data.repository.ImpactEventRepositoryImpl
import org.openforis.collectone.app.data.repository.LibraryRepositoryImpl
import org.openforis.collectone.app.data.repository.LocalStoreTransactionRunner
import org.openforis.collectone.app.data.repository.OrganizationRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyEditorRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.ImpactEventType
import org.openforis.collectone.app.domain.repository.ConnectivityRepository
import org.openforis.collectone.app.domain.repository.EntityTableRepository
import org.openforis.collectone.app.domain.repository.EntityTableSchema
import org.openforis.collectone.app.domain.usecase.CreateSurveyUseCase
import org.openforis.collectone.app.domain.usecase.ExportSurveyDataUseCase
import org.openforis.collectone.app.domain.usecase.RecordImpactEventUseCase
import org.openforis.collectone.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.app.domain.usecase.SurveyExportSource
import org.openforis.collectone.app.domain.usecase.SurveyExportsUseCase
import org.openforis.collectone.app.testing.FakeClock

/** Exports from the web dashboard's data tables, and their export events. */
class DashboardExportTest {
  private val store = seededStore()
  private val surveys = SurveyRepositoryImpl(store)
  private val editor = SurveyEditorRepositoryImpl(store)
  private val runner = LocalStoreTransactionRunner(store)
  private val events = ImpactEventRepositoryImpl(store)
  private var nextId = 0
  private val recorder =
    RecordImpactEventUseCase(
      impactEventRepository = events,
      surveyRepository = surveys,
      surveyEditorRepository = editor,
      authRepository = AuthRepositoryImpl(),
      connectivityRepository = ConnectivityRepository(),
      clock = FakeClock(Instant.parse("2026-10-10T00:00:00Z")),
      newId = { "event-${++nextId}" },
    )
  private val viewModel = viewModel(entityTable = null)

  private fun viewModel(entityTable: EntityTableRepository?) =
    DashboardExportsViewModel(
      surveyRepository = surveys,
      libraryRepository = LibraryRepositoryImpl(store),
      resolveLibraryUseCase = ResolveLibraryUseCase(),
      surveyEditorRepository = editor,
      exportSurveyData = ExportSurveyDataUseCase(recorder),
      entityTableRepository = entityTable,
    )

  private val dashboard = DashboardViewModel(surveyRepository = surveys)

  /** The surveys directory over the same store, to open another survey. */
  private val dashboardSurveys =
    DashboardSurveysViewModel(
      surveyRepository = surveys,
      organizationRepository = OrganizationRepositoryImpl(store),
      authRepository = AuthRepositoryImpl(),
      createSurveyUseCase = CreateSurveyUseCase(surveys, editor, runner),
      libraryRepository = LibraryRepositoryImpl(store),
      resolveLibraryUseCase = ResolveLibraryUseCase(),
    )

  private val ui
    get() = viewModel.uiState.value

  private fun recorded() = runNow { events.getEvents() }

  @Test
  fun eudrPurpose_offersTheEudrProfile_forMapLayersOnly() {
    val parcels = assertNotNull(ui.exportOptions["coffee_parcels"])
    assertTrue(parcels.hasGeometry)
    val plan = parcels.profilePlans.single()
    assertEquals("eudr_geojson", plan.profile.id)
    // The seeded coffee parcels link the owner and commodity to standard fields, not the country.
    assertEquals(
      "farmer_owner",
      plan.fields.first { it.outputField == "producer_name" }.propertyName,
    )
    assertTrue(plan.fields.first { it.conceptId == "eudr.commodity" }.isMapped)
    assertTrue(
      plan.warnings.any { "Country" in it && "Commodity" !in it },
      plan.warnings.toString(),
    )
    val farmers = assertNotNull(ui.exportOptions["farmers"])
    assertFalse(farmers.hasGeometry)
    assertTrue(farmers.profilePlans.isEmpty())
  }

  @Test
  fun exportWithProfile_returnsGeoJson_andRecordsAnExportWithTheProfile() {
    val file = assertNotNull(viewModel.exportWithProfile("coffee_parcels", "eudr_geojson"))
    assertTrue("\"producer_name\":\"Josephat Kamau\"" in file.content, file.content)
    val event = recorded().single()
    assertEquals(ImpactEventType.EXPORT, event.type)
    assertEquals("eudr_geojson", event.exportProfileId)
    assertEquals(3, event.featureCount)
    assertEquals(1.84 + 2.45 + 1.56, event.areaHa, 1e-9)
    assertNull(viewModel.exportWithProfile("coffee_parcels", "missing_profile"))
  }

  @Test
  fun plainExports_recordExportEventsWithoutAProfile() {
    viewModel.recordCsvExport("coffee_parcels")
    assertNotNull(viewModel.exportGeoJson("washing_stations"))
    assertNull(viewModel.exportGeoJson("farmers"))
    val logged = recorded()
    assertEquals(listOf(3, 1), logged.map { it.featureCount })
    assertTrue(logged.all { it.type == ImpactEventType.EXPORT && it.exportProfileId == null })
  }

  @Test
  fun exportKml_buildsBalloonFormKmlForMapLayers_andRecordsExportEvent() {
    val kml =
      assertNotNull(
        viewModel.exportKml(
          datasetId = "coffee_parcels",
          balloonAppUrl = "https://example.org/balloon/balloon-form.html",
        )
      )
    assertTrue(kml.fileName.endsWith(".kml"), kml.fileName)
    assertTrue("<gx:displayMode>panel</gx:displayMode>" in kml.content)
    assertTrue("https://example.org/balloon/balloon-form.html" in kml.content)
    assertTrue("<Folder id=" in kml.content)
    assertTrue("<Placemark" in kml.content)
    assertNull(viewModel.exportKml("farmers"))
    val event = recorded().single()
    assertEquals(ImpactEventType.EXPORT, event.type)
    assertEquals(3, event.featureCount)
  }

  @Test
  fun exportSurveyKmlAndGoogleEarthDeepLinkIncludeAllMapLayerFolders() {
    val surveyKml =
      assertNotNull(
        viewModel.exportSurveyKml(
          balloonAppUrl = "https://example.org/balloon/balloon-form.html",
          serviceUrl = "https://api.example.org",
        )
      )
    assertTrue("<Folder id=\"layer-coffee-parcels\">" in surveyKml.content, surveyKml.content)
    assertTrue("<Folder id=\"layer-water-points\">" in surveyKml.content, surveyKml.content)
    assertFalse("token:" in surveyKml.content, surveyKml.content)
    assertFalse("devRole:" in surveyKml.content, surveyKml.content)
    assertTrue("collectone:open-external-url" in surveyKml.content, surveyKml.content)

    // Google Earth fetches the live KML without credentials, so the deep link needs a survey
    // shared with the public or with anyone who has the link.
    dashboardSurveys.openSurveyOnWeb(PUBLIC_GOOGLE_EARTH_SURVEY)
    val earthUrl =
      assertNotNull(
        viewModel.googleEarthOpenUrl(
          balloonAppUrl = "https://example.org/balloon/balloon-form.html",
          serviceUrl = "https://api.example.org",
        )
      )
    assertTrue(earthUrl.startsWith("https://earth.google.com/web/c/"), earthUrl)
    assertNull(viewModel.googleEarthOpenUrl(serviceUrl = ""))
    // Opening in Google Earth only builds a NetworkLink URL; only the KML file export above is
    // recorded.
    assertEquals(1, recorded().size)
  }

  @Test
  fun exportKml_includesOnlyFormsWithOpenInGoogleEarthEnabled() {
    val activeId = dashboardSurveys.uiState.value.activeSurveyId
    val content = runNow { surveys.observeSurveyContent(activeId).first() }
    val draft = assertNotNull(runNow { editor.observeDraft(activeId).first() })
    val exports = SurveyExportsUseCase(ExportSurveyDataUseCase(recorder), ResolveLibraryUseCase())
    val baseData =
      SurveyExportSource(
        surveys = dashboardSurveys.uiState.value.surveys,
        activeSurveyId = activeId,
        content = content,
        draft = draft,
      )

    val bothEnabledKml =
      assertNotNull(
        exports.kml(
          data = baseData,
          datasetId = "coffee_parcels",
          balloonAppUrl = "https://example.org/balloon/balloon-form.html",
        )
      )
    val bothFormsJson = decodeSharedFormsJson(bothEnabledKml.content)
    assertTrue("\"id\":\"form-eudr-baseline\"" in bothFormsJson, bothFormsJson)
    assertTrue("\"id\":\"form-household-interview\"" in bothFormsJson, bothFormsJson)
    assertFalse("\"id\":\"form-pest-disease-sighting\"" in bothFormsJson, bothFormsJson)

    val oneDisabledData =
      baseData.copy(
        content =
          content.copy(
            forms =
              content.forms.map { form ->
                if (form.id == "form-household-interview") {
                  form.copy(openInGoogleEarth = false)
                } else {
                  form
                }
              }
          )
      )
    val oneEnabledKml =
      assertNotNull(
        exports.kml(
          data = oneDisabledData,
          datasetId = "coffee_parcels",
          balloonAppUrl = "https://example.org/balloon/balloon-form.html",
        )
      )
    val oneFormJson = decodeSharedFormsJson(oneEnabledKml.content)
    assertTrue("\"id\":\"form-eudr-baseline\"" in oneFormJson, oneFormJson)
    assertFalse("\"id\":\"form-household-interview\"" in oneFormJson, oneFormJson)
  }

  @Test
  fun googleEarthOpenActionIsNotOfferedForASurveyGoogleEarthCannotFetch() {
    // Kenya Coffee has Google Earth-enabled forms on its map layers, but is restricted: Google
    // Earth fetches without credentials, so the server would refuse it.
    assertTrue(ui.hasGoogleEarthForms)
    assertFalse(ui.canOpenInGoogleEarth)
    val parcels = assertNotNull(ui.exportOptions["coffee_parcels"])
    assertTrue(parcels.hasGoogleEarthForms)
    assertFalse(parcels.canOpenInGoogleEarth)
    assertNull(
      viewModel.googleEarthOpenUrl(
        balloonAppUrl = "https://example.org/balloon/balloon-form.html",
        serviceUrl = "https://api.example.org",
      )
    )
    // Its KML file export, whose forms ask collectors to sign in, is still offered.
    assertNotNull(
      viewModel.exportKml(
        "coffee_parcels",
        balloonAppUrl = "https://example.org/balloon/balloon-form.html",
        serviceUrl = "https://api.example.org",
      )
    )
  }

  @Test
  fun googleEarthOpenActionIsGatedOnEarthEnabledForms_andKmlFallsBackToReadOnlyProperties() {
    // The public Google Earth survey has Google Earth-enabled forms on its map layer.
    dashboardSurveys.openSurveyOnWeb(PUBLIC_GOOGLE_EARTH_SURVEY)
    assertTrue(ui.hasGoogleEarthForms)
    assertTrue(ui.canOpenInGoogleEarth)
    assertTrue(ui.exportOptions.values.any { it.hasGoogleEarthForms && it.canOpenInGoogleEarth })
    assertNotNull(
      viewModel.googleEarthOpenUrl(
        balloonAppUrl = "https://example.org/balloon/balloon-form.html",
        serviceUrl = "https://api.example.org",
      )
    )

    // Simple Point & Land Use Survey has no Google Earth-enabled forms (CREATE + geopoint).
    dashboardSurveys.openSurveyOnWeb("00000036-1a1c-5c51-997f-28b67d813aa3")
    assertFalse(ui.hasGoogleEarthForms)
    val landUseOptions = assertNotNull(ui.exportOptions["land_use_observations"])
    assertTrue(landUseOptions.hasGeometry)
    assertFalse(landUseOptions.hasGoogleEarthForms)
    assertNull(
      viewModel.googleEarthOpenUrl(
        balloonAppUrl = "https://example.org/balloon/balloon-form.html",
        serviceUrl = "https://api.example.org",
      )
    )

    // Manual KML download still works and renders a read-only properties balloon without iframe.
    val kml =
      assertNotNull(
        viewModel.exportKml(
          datasetId = "land_use_observations",
          balloonAppUrl = "https://example.org/balloon/balloon-form.html",
          serviceUrl = "https://api.example.org",
        )
      )
    assertFalse("balloon-form.html" in kml.content, kml.content)
    assertFalse("sharedForms" in kml.content, kml.content)
    assertTrue("\$[land_use]" in kml.content, kml.content)
  }

  private fun decodeSharedFormsJson(kmlContent: String): String {
    val encoded =
      Regex("""var sharedForms = "([^"]*)";""").find(kmlContent)?.groupValues?.get(1).orEmpty()
    if (encoded.isEmpty()) return ""
    return Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)
      .decode(encoded)
      .decodeToString()
  }

  @Test
  fun withLazyLoading_exportsLoadEveryRowFromTheServer() {
    val local = dashboard.uiState.value.survey.entities.filter { it.datasetId == "coffee_parcels" }
    val table = FakeEntityTable(isLazyLoadingEnabled = true, rows = local.take(1))
    val lazy = viewModel(table)

    val loaded = runNow { lazy.loadEntitiesForExport("coffee_parcels") }

    assertEquals(local.take(1), loaded)
    assertEquals(
      listOf(dashboardSurveys.uiState.value.activeSurveyId to "coffee_parcels"),
      table.requests,
    )
    assertNotNull(lazy.tableRepository())
  }

  @Test
  fun withLazyLoading_asyncExportsAreBuiltFromAndRecordTheServerRows() {
    val local = dashboard.uiState.value.survey.entities.filter { it.datasetId == "coffee_parcels" }
    val lazy = viewModel(FakeEntityTable(isLazyLoadingEnabled = true, rows = local.take(1)))

    val file = assertNotNull(runNow { lazy.exportGeoJsonAsync("coffee_parcels") })

    assertTrue(local.first().id in file.content, file.content)
    assertFalse(local.last().id in file.content, file.content)
    assertEquals(1, recorded().single().featureCount)
  }

  @Test
  fun withoutLazyLoading_exportsUseTheRowsOnTheDevice() {
    val local = dashboard.uiState.value.survey.entities.filter { it.datasetId == "coffee_parcels" }
    val table = FakeEntityTable(isLazyLoadingEnabled = false, rows = local.take(1))
    val eager = viewModel(table)

    assertEquals(local, runNow { eager.loadEntitiesForExport("coffee_parcels") })
    assertNotNull(runNow { eager.exportGeoJsonAsync("coffee_parcels") })
    assertEquals(local.size, recorded().single().featureCount)
    assertTrue(table.requests.isEmpty())
    assertNull(eager.tableRepository())
    assertEquals(local, runNow { viewModel.loadEntitiesForExport("coffee_parcels") })
  }

  /** An entity table whose export rows are [rows], recording what was asked for. */
  private class FakeEntityTable(
    override val isLazyLoadingEnabled: Boolean,
    private val rows: List<GeospatialEntityItem>,
  ) : EntityTableRepository {
    val requests = mutableListOf<Pair<String, String>>()

    override suspend fun fetchSchema(surveyId: String, datasetId: String) =
      EntityTableSchema(totalCount = rows.size, propertyKeys = emptyList())

    override suspend fun fetchEntityProperties(
      surveyId: String,
      datasetId: String,
      entityIds: List<String>,
      propertyKeys: List<String>,
    ): Map<String, Map<String, String>> = emptyMap()

    override suspend fun fetchEntityProperties(
      surveyId: String,
      datasetId: String,
      entityId: String,
    ): Map<String, String>? = null

    override suspend fun fetchAllEntitiesForExport(
      surveyId: String,
      datasetId: String,
    ): List<GeospatialEntityItem> {
      requests += surveyId to datasetId
      return rows
    }
  }

  private companion object {
    /** Shared with the public in the seed, with Google Earth-enabled forms. */
    const val PUBLIC_GOOGLE_EARTH_SURVEY = "00000037-7e4a-5b2c-9d18-3f8a61c4e902"
  }
}
