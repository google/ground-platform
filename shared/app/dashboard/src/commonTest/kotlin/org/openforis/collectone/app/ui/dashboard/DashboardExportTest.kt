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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.datasource.local.store.seededStore
import org.openforis.collectone.app.data.repository.AuthRepositoryImpl
import org.openforis.collectone.app.data.repository.LibraryRepositoryImpl
import org.openforis.collectone.app.data.repository.LocalStoreTransactionRunner
import org.openforis.collectone.app.data.repository.OrganizationRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyEditorRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.repository.EntityTableRepository
import org.openforis.collectone.app.domain.repository.EntityTableSchema
import org.openforis.collectone.app.domain.usecase.CreateSurveyUseCase
import org.openforis.collectone.app.domain.usecase.ExportSurveyDataUseCase
import org.openforis.collectone.app.domain.usecase.ResolveLibraryUseCase

/** Exports from the web dashboard's data tables, and their export events. */
class DashboardExportTest {
  private val store = seededStore()
  private val surveys = SurveyRepositoryImpl(store)
  private val editor = SurveyEditorRepositoryImpl(store)
  private val runner = LocalStoreTransactionRunner(store)
  private val viewModel = viewModel(entityTable = null)

  private fun viewModel(entityTable: EntityTableRepository?) =
    DashboardExportsViewModel(
      surveyRepository = surveys,
      libraryRepository = LibraryRepositoryImpl(store),
      resolveLibraryUseCase = ResolveLibraryUseCase(),
      surveyEditorRepository = editor,
      exportSurveyData = ExportSurveyDataUseCase(),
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
  fun exportWithProfile_returnsGeoJson() {
    val file = assertNotNull(viewModel.exportWithProfile("coffee_parcels", "eudr_geojson"))
    assertTrue("\"producer_name\":\"Josephat Kamau\"" in file.content, file.content)
    assertNull(viewModel.exportWithProfile("coffee_parcels", "missing_profile"))
  }

  @Test
  fun exportGeoJson_isOnlyForMapLayers() {
    assertNotNull(viewModel.exportGeoJson("washing_stations"))
    assertNull(viewModel.exportGeoJson("farmers"))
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
  fun withLazyLoading_asyncExportsAreBuiltFromTheServerRows() {
    val local = dashboard.uiState.value.survey.entities.filter { it.datasetId == "coffee_parcels" }
    val lazy = viewModel(FakeEntityTable(isLazyLoadingEnabled = true, rows = local.take(1)))

    val file = assertNotNull(runNow { lazy.exportGeoJsonAsync("coffee_parcels") })

    assertTrue(local.first().id in file.content, file.content)
    assertFalse(local.last().id in file.content, file.content)
  }

  @Test
  fun withoutLazyLoading_exportsUseTheRowsOnTheDevice() {
    val local = dashboard.uiState.value.survey.entities.filter { it.datasetId == "coffee_parcels" }
    val table = FakeEntityTable(isLazyLoadingEnabled = false, rows = local.take(1))
    val eager = viewModel(table)

    assertEquals(local, runNow { eager.loadEntitiesForExport("coffee_parcels") })
    assertNotNull(runNow { eager.exportGeoJsonAsync("coffee_parcels") })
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
