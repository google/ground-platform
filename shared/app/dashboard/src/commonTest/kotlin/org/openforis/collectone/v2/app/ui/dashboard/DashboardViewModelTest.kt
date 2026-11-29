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
package org.openforis.collectone.v2.app.ui.dashboard

import app.cash.turbine.test
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.openforis.collectone.v2.app.data.datasource.local.store.runNow
import org.openforis.collectone.v2.app.data.datasource.local.store.seededStore
import org.openforis.collectone.v2.app.data.repository.AuthRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.LibraryRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.LocalStoreTransactionRunner
import org.openforis.collectone.v2.app.data.repository.MutationRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.OrganizationRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.SurveyEditorRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.v2.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.v2.app.domain.model.MutationSyncState
import org.openforis.collectone.v2.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.v2.app.domain.model.UploadStatusFilter
import org.openforis.collectone.v2.app.domain.repository.ConnectivityRepository
import org.openforis.collectone.v2.app.domain.usecase.CreateSurveyUseCase
import org.openforis.collectone.v2.app.domain.usecase.ExportSurveyDataUseCase
import org.openforis.collectone.v2.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.v2.app.domain.usecase.SyncMutationsUseCase
import org.openforis.collectone.v2.app.ui.navigation.EntityDetailsPane

/**
 * Fixtures are built outside [runNow] on purpose: the view model's `Dispatchers.Unconfined` scope
 * only runs nested coroutines after the current one yields, so a fixture built inside an Unconfined
 * block would not see its own state updates until the block ends.
 */
class DashboardViewModelTest {
  private class Fixture {
    val store = seededStore()
    val surveyRepository = SurveyRepositoryImpl(store)
    val mutationRepository = MutationRepositoryImpl(store)
    val surveyEditorRepository = SurveyEditorRepositoryImpl(store)
    val transactionRunner = LocalStoreTransactionRunner(store)
    val viewModel =
      DashboardViewModel(
        surveyRepository = surveyRepository,
        organizationRepository = OrganizationRepositoryImpl(store),
        authRepository = AuthRepositoryImpl(),
        mutationRepository = mutationRepository,
        createSurveyUseCase =
          CreateSurveyUseCase(surveyRepository, surveyEditorRepository, transactionRunner),
        syncMutationsUseCase =
          SyncMutationsUseCase(
            mutationRepository,
            surveyRepository,
            transactionRunner,
            ConnectivityRepository(),
          ),
        resolveLibraryUseCase = ResolveLibraryUseCase(),
        exportSurveyData = ExportSurveyDataUseCase(),
      )

    val uiState
      get() = viewModel.uiState.value
  }

  @Test
  fun initialState_hasDefaultLayout_andSeededData() {
    val f = Fixture()
    assertTrue(f.uiState.layout.isSidePanelExpanded)
    assertEquals(DashboardUiState.DEFAULT_SIDE_PANEL_WIDTH_DP, f.uiState.layout.sidePanelWidthDp)
    assertTrue(f.uiState.layout.isDetailsPanelExpanded)
    assertFalse(f.uiState.layout.isDashboardTableExpanded)
    assertNull(f.uiState.layout.dashboardTableDatasetId)
    assertNull(f.uiState.layout.selectedLayerDatasetId)
    assertEquals(EntityDetailsPane.PROPERTIES, f.uiState.layout.entityDetailsPane)
    assertTrue(f.uiState.survey.surveys.isNotEmpty())
    assertTrue(f.uiState.hasOpenableActiveSurvey)
    assertTrue(f.uiState.survey.entities.isNotEmpty())
    assertTrue(f.uiState.entityDatasetLayers.isNotEmpty())
    assertEquals(SampleOrganizationsData.SIGNED_IN_EMAIL, f.uiState.survey.signedInUserEmail)
    assertTrue(f.uiState.signedInUserOrganizations.isNotEmpty())
    assertEquals(9, f.uiState.uploads.allMutationsSorted.size)
    assertEquals(4, f.uiState.outboxMutationCount)
    assertEquals(5, f.uiState.uploadedMutationCount)
  }

  @Test
  fun sidePanelWidth_isClamped_ignoresNonFinite_andKeptWhileCollapsed() {
    val f = Fixture()
    f.viewModel.updateSidePanelWidth(420f)
    assertEquals(420f, f.uiState.layout.sidePanelWidthDp)
    f.viewModel.updateSidePanelWidth(DashboardUiState.MIN_SIDE_PANEL_WIDTH_DP - 100f)
    assertEquals(DashboardUiState.MIN_SIDE_PANEL_WIDTH_DP, f.uiState.layout.sidePanelWidthDp)
    f.viewModel.updateSidePanelWidth(DashboardUiState.MAX_SIDE_PANEL_WIDTH_DP + 100f)
    assertEquals(DashboardUiState.MAX_SIDE_PANEL_WIDTH_DP, f.uiState.layout.sidePanelWidthDp)
    f.viewModel.updateSidePanelWidth(Float.NaN)
    f.viewModel.updateSidePanelWidth(Float.POSITIVE_INFINITY)
    assertEquals(DashboardUiState.MAX_SIDE_PANEL_WIDTH_DP, f.uiState.layout.sidePanelWidthDp)

    f.viewModel.collapseSidePanel()
    assertFalse(f.uiState.layout.isSidePanelExpanded)
    f.viewModel.toggleSidePanel()
    assertTrue(f.uiState.layout.isSidePanelExpanded)
    assertEquals(DashboardUiState.MAX_SIDE_PANEL_WIDTH_DP, f.uiState.layout.sidePanelWidthDp)
  }

  @Test
  fun dashboardTable_andDetailsPanel_dockEachOther() {
    val f = Fixture()
    // Opening the bottom data table docks the right-hand details panel.
    f.viewModel.updateDashboardTableExpanded(true)
    assertTrue(f.uiState.layout.isDashboardTableExpanded)
    assertFalse(f.uiState.layout.isDetailsPanelExpanded)

    // Expanding the details panel docks the bottom data table.
    f.viewModel.expandDetailsPanel()
    assertTrue(f.uiState.layout.isDetailsPanelExpanded)
    assertFalse(f.uiState.layout.isDashboardTableExpanded)

    // Toggling the table back open docks the details panel again; closing the table leaves details
    // docked so the map stays unobstructed.
    f.viewModel.toggleDashboardTableExpanded()
    assertTrue(f.uiState.layout.isDashboardTableExpanded)
    assertFalse(f.uiState.layout.isDetailsPanelExpanded)
    f.viewModel.toggleDashboardTableExpanded()
    assertFalse(f.uiState.layout.isDashboardTableExpanded)
    assertFalse(f.uiState.layout.isDetailsPanelExpanded)
  }

  @Test
  fun selections_expandDetailsPanelAndDockTheTable() {
    val f = Fixture()
    val entity = f.uiState.survey.entities.first()

    f.viewModel.updateDashboardTableExpanded(true)
    f.viewModel.onEntitySelected(entity.id)
    assertTrue(f.uiState.layout.isDetailsPanelExpanded)
    assertFalse(f.uiState.layout.isDashboardTableExpanded)

    f.viewModel.updateDashboardTableExpanded(true)
    f.viewModel.onSubmissionOpened()
    assertTrue(f.uiState.layout.isDetailsPanelExpanded)
    assertFalse(f.uiState.layout.isDashboardTableExpanded)

    f.viewModel.updateDashboardTableExpanded(true)
    f.viewModel.selectLayer(entity.datasetId)
    assertTrue(f.uiState.layout.isDetailsPanelExpanded)
    assertFalse(f.uiState.layout.isDashboardTableExpanded)

    f.viewModel.updateDashboardTableExpanded(true)
    f.viewModel.onFormOpened()
    assertTrue(f.uiState.layout.isDetailsPanelExpanded)
    assertFalse(f.uiState.layout.isDashboardTableExpanded)

    // Clearing the selection leaves the table open and details docked.
    f.viewModel.updateDashboardTableExpanded(true)
    f.viewModel.onEntitySelected(null)
    assertFalse(f.uiState.layout.isDetailsPanelExpanded)
    assertTrue(f.uiState.layout.isDashboardTableExpanded)
  }

  @Test
  fun selectLayer_opensDetailsAndFollowsTable_showInTableExpandsTableAndDocksDetails() {
    val f = Fixture()
    val datasetId = f.uiState.survey.entities.first().datasetId
    f.viewModel.collapseDetailsPanel()
    f.viewModel.selectEntityDetailsTab(EntityDetailsPane.SUBMISSIONS)

    f.viewModel.selectLayer(datasetId)
    assertEquals(datasetId, f.uiState.layout.selectedLayerDatasetId)
    assertEquals(datasetId, f.uiState.layout.dashboardTableDatasetId)
    assertEquals(EntityDetailsPane.PROPERTIES, f.uiState.layout.entityDetailsPane)
    assertTrue(f.uiState.layout.isDetailsPanelExpanded)

    f.viewModel.showSelectedLayerInTable()
    assertTrue(f.uiState.layout.isDashboardTableExpanded)
    assertFalse(
      f.uiState.layout.isDetailsPanelExpanded,
      "opening the table docks the layer details card",
    )

    f.viewModel.selectLayer(null)
    assertNull(f.uiState.layout.selectedLayerDatasetId)
    assertEquals(datasetId, f.uiState.layout.dashboardTableDatasetId)
  }

  @Test
  fun entityAndSubmissionSelections_clearLayer_andSwitchTableToTheirDataset() {
    val f = Fixture()
    val entity = f.uiState.survey.entities.first()
    val other = f.uiState.survey.entities.first { it.datasetId != entity.datasetId }
    f.viewModel.selectLayer(other.datasetId)
    f.viewModel.collapseDetailsPanel()
    f.viewModel.selectEntityDetailsTab(EntityDetailsPane.SUBMISSIONS)

    f.viewModel.onEntitySelected(entity.id)
    assertNull(f.uiState.layout.selectedLayerDatasetId)
    assertEquals(entity.datasetId, f.uiState.layout.dashboardTableDatasetId)
    assertEquals(EntityDetailsPane.PROPERTIES, f.uiState.layout.entityDetailsPane)
    assertTrue(f.uiState.layout.isDetailsPanelExpanded)

    f.viewModel.onSubmissionOpened(tableDatasetId = other.datasetId)
    assertEquals(EntityDetailsPane.SUBMISSIONS, f.uiState.layout.entityDetailsPane)
    assertEquals(other.datasetId, f.uiState.layout.dashboardTableDatasetId)

    // Clearing the selection keeps the table where it was.
    f.viewModel.onEntitySelected(null)
    assertEquals(other.datasetId, f.uiState.layout.dashboardTableDatasetId)
    f.viewModel.showEntitySubmissions()
    assertEquals(EntityDetailsPane.SUBMISSIONS, f.uiState.layout.entityDetailsPane)
    f.viewModel.showEntityProperties()
    assertEquals(EntityDetailsPane.PROPERTIES, f.uiState.layout.entityDetailsPane)
  }

  @Test
  fun listDatasets_collapseIndividually() {
    val f = Fixture()
    assertEquals(emptySet(), f.uiState.layout.collapsedListDatasetIds)
    f.viewModel.toggleListDatasetCollapsed("plots")
    f.viewModel.toggleListDatasetCollapsed("trees")
    assertEquals(setOf("plots", "trees"), f.uiState.layout.collapsedListDatasetIds)
    f.viewModel.toggleListDatasetCollapsed("plots")
    assertEquals(setOf("trees"), f.uiState.layout.collapsedListDatasetIds)
  }

  @Test
  fun uploads_filterByStatusChipAndEntity_andReportCounts() = runTest {
    val f = Fixture()
    f.viewModel.events.test {
      f.viewModel.showUploads()
      assertEquals(DashboardEvent.UploadsOpened, expectMostRecentItem())
      assertNull(f.uiState.uploads.selectedUploadStatusFilter)
      assertEquals(9, f.uiState.uploads.filteredUploadMutations.size)
      assertEquals(1, f.uiState.uploadCountForFilter(UploadStatusFilter.PENDING))
      assertEquals(2, f.uiState.uploadCountForFilter(UploadStatusFilter.IN_PROGRESS))
      assertEquals(5, f.uiState.uploadCountForFilter(UploadStatusFilter.UPLOADED))
      assertEquals(1, f.uiState.uploadCountForFilter(UploadStatusFilter.FAILED))

      f.viewModel.toggleUploadStatusFilter(UploadStatusFilter.PENDING)
      assertEquals(listOf("mut-outbox-02"), f.uiState.uploads.filteredUploadMutations.map { it.id })
      f.viewModel.toggleUploadStatusFilter(UploadStatusFilter.PENDING)
      assertNull(f.uiState.uploads.selectedUploadStatusFilter)
      assertEquals(
        listOf("mut-outbox-04", "mut-outbox-03", "mut-outbox-02", "mut-outbox-01"),
        f.uiState.uploads.outboxMutations.map { it.id },
      )

      val entityId = f.uiState.survey.mutations.first().entityId
      val expected = f.uiState.survey.mutations.count { it.entityId == entityId }
      f.viewModel.selectUploadStatusFilter(UploadStatusFilter.UPLOADED)
      f.viewModel.openUploadsForEntity(entityId)
      assertEquals(DashboardEvent.UploadsOpened, expectMostRecentItem())
      assertNull(
        f.uiState.uploads.selectedUploadStatusFilter,
        "entity filter clears the status chip",
      )
      assertEquals(entityId, f.uiState.uploadsEntityFilter?.id)
      assertEquals(expected, f.uiState.uploads.filteredUploadMutations.size)
      assertEquals(expected, f.uiState.uploadCountForEntity(entityId))
      assertTrue(
        f.uiState.uploads.pendingUploadEntityIds.contains("00000008-15d0-51f2-84eb-a72dfea5a747")
      )
      assertEquals(2, f.uiState.pendingUploadCountForEntity("00000008-15d0-51f2-84eb-a72dfea5a747"))

      f.viewModel.clearUploadsEntityFilter()
      assertEquals(9, f.uiState.uploads.filteredUploadMutations.size)
      f.viewModel.showUploads(UploadStatusFilter.FAILED)
      assertEquals(UploadStatusFilter.FAILED, f.uiState.uploads.selectedUploadStatusFilter)
      assertEquals("mut-outbox-01", f.uiState.uploads.filteredUploadMutations.single().id)
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun syncMutations_moveOutboxToUploaded_andEmitNotices() = runTest {
    val f = Fixture()
    f.viewModel.events.test {
      f.viewModel.syncMutationNow("mut-outbox-04")
      assertEquals(3, f.uiState.outboxMutationCount)
      assertEquals(6, f.uiState.uploadedMutationCount)
      assertEquals("mut-outbox-04", f.uiState.uploads.uploadedMutations.first().id)
      assertEquals(MutationSyncState.UPLOADED, f.uiState.uploads.uploadedMutations.first().state)
      val notice = assertIs<DashboardEvent.Notice>(expectMostRecentItem())
      assertTrue(notice.message.startsWith("Uploaded mutation "))

      f.viewModel.syncAllOutboxMutations()
      assertEquals(0, f.uiState.outboxMutationCount)
      assertEquals(9, f.uiState.uploadedMutationCount)
      assertTrue(f.uiState.uploads.pendingUploadEntityIds.isEmpty())
      assertTrue(
        assertIs<DashboardEvent.Notice>(expectMostRecentItem()).message.startsWith("Uploaded all ")
      )

      // Nothing left to sync: no notice.
      f.viewModel.syncAllOutboxMutations()
      expectNoEvents()
    }
  }

  @Test
  fun openSurveyOnWeb_switchesActiveSurvey_resetsTable_andIgnoresUnknownIds() = runTest {
    val f = Fixture()
    f.viewModel.events.test {
      val target = f.uiState.survey.surveys.first { it.id != f.uiState.survey.activeSurveyId }
      val datasetId = f.uiState.survey.entities.first().datasetId
      f.viewModel.selectLayer(datasetId)
      f.viewModel.updateDashboardTableExpanded(true)

      f.viewModel.openSurveyOnWeb(target.id)
      assertEquals(target.id, f.uiState.survey.activeSurveyId)
      assertEquals(target.id, runNow { f.surveyRepository.getActiveSurveyId() })
      assertNull(f.uiState.layout.selectedLayerDatasetId)
      assertNull(f.uiState.layout.dashboardTableDatasetId)
      assertFalse(f.uiState.layout.isDashboardTableExpanded)
      assertEquals(DashboardEvent.SurveyActivated(target.id), expectMostRecentItem())

      f.viewModel.openSurveyOnWeb("survey-missing")
      assertEquals(target.id, f.uiState.survey.activeSurveyId)
      expectNoEvents()
    }
  }

  @Test
  fun createSurvey_addsAnOwnedSurveyInTheOrganization_opensIt_andNotifies() = runTest {
    val f = Fixture()
    f.viewModel.events.test {
      val before = f.uiState.survey.surveys.size
      val kfs = assertNotNull(f.uiState.organization(SampleOrganizationsData.KENYA_FOREST_SERVICE))

      val id = f.viewModel.createSurvey("Mangrove Nursery Audit", kfs.id)
      assertEquals(before + 1, f.uiState.survey.surveys.size)
      val created = f.uiState.survey.surveys.last()
      assertEquals(id, created.id)
      assertEquals("Mangrove Nursery Audit", created.title)
      assertEquals(SampleOrganizationsData.SIGNED_IN_EMAIL, created.ownerEmail)
      assertEquals(kfs.id, created.organizationId)
      assertEquals(id, f.uiState.survey.activeSurveyId)
      val draft = runNow { f.surveyEditorRepository.getDraft(id) }
      assertEquals(kfs.id, draft.details.organizationId)
      assertEquals(SampleOrganizationsData.SIGNED_IN_EMAIL, draft.sharing.ownerEmail)
      assertEquals(DashboardEvent.SurveyActivated(id), awaitItem())
      assertEquals(DashboardEvent.Notice("Created survey \"Mangrove Nursery Audit\"."), awaitItem())

      // A second survey with the same title gets its own random ID.
      assertNotEquals(id, f.viewModel.createSurvey("Mangrove Nursery Audit"))
      val personal = f.viewModel.createSurvey("   ")
      assertEquals(
        CreateSurveyUseCase.DEFAULT_TITLE,
        f.uiState.survey.surveys.first { it.id == personal }.title,
      )
      assertNull(f.uiState.survey.surveys.first { it.id == personal }.organizationId)
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun reset_restoresSessionDefaults() {
    val f = Fixture()
    f.viewModel.updateSidePanelWidth(480f)
    f.viewModel.collapseSidePanel()
    f.viewModel.updateDashboardTableExpanded(true)
    f.viewModel.selectLayer(f.uiState.survey.entities.first().datasetId)
    f.viewModel.toggleUploadStatusFilter(UploadStatusFilter.FAILED)
    f.viewModel.toggleListDatasetCollapsed("plots")

    f.viewModel.reset()

    assertEquals(
      DashboardUiState(),
      f.uiState.let {
        it.copy(
          survey = DashboardDataState(exportOptions = it.survey.exportOptions),
          uploads =
            it.uploads.copy(
              allMutationsSorted = emptyList(),
              filteredUploadMutations = emptyList(),
              outboxMutations = emptyList(),
              uploadedMutations = emptyList(),
              pendingUploadEntityIds = emptySet(),
            ),
        )
      },
    )
  }

  @Test
  fun dashboardTable_autoCollapsesSidePanelWhenExpanded_andRestoresItOnClose() {
    val f = Fixture()
    assertTrue(f.uiState.layout.isSidePanelExpanded)

    f.viewModel.updateDashboardTableExpanded(true)
    assertTrue(f.uiState.layout.isDashboardTableExpanded)
    assertFalse(f.uiState.layout.isSidePanelExpanded)

    f.viewModel.updateDashboardTableExpanded(false)
    assertFalse(f.uiState.layout.isDashboardTableExpanded)
    assertTrue(f.uiState.layout.isSidePanelExpanded)

    // When the side panel was already collapsed before opening the table, closing keeps it
    // collapsed.
    f.viewModel.collapseSidePanel()
    assertFalse(f.uiState.layout.isSidePanelExpanded)
    f.viewModel.updateDashboardTableExpanded(true)
    assertFalse(f.uiState.layout.isSidePanelExpanded)
    f.viewModel.updateDashboardTableExpanded(false)
    assertFalse(f.uiState.layout.isSidePanelExpanded)

    // Manual side-panel toggles while the table is open are preserved when the table closes.
    f.viewModel.expandSidePanel()
    f.viewModel.updateDashboardTableExpanded(true)
    assertFalse(f.uiState.layout.isSidePanelExpanded)
    f.viewModel.updateSidePanelExpanded(true)
    assertTrue(f.uiState.layout.isSidePanelExpanded)
    f.viewModel.updateDashboardTableExpanded(false)
    assertTrue(f.uiState.layout.isSidePanelExpanded)
  }

  @Test
  fun exportOptions_scopesProfilePlansOnlyToDatasetsWithMappedFields() {
    val f = Fixture()
    val viewModel =
      DashboardViewModel(
        surveyRepository = f.surveyRepository,
        organizationRepository = OrganizationRepositoryImpl(f.store),
        authRepository = AuthRepositoryImpl(),
        mutationRepository = f.mutationRepository,
        createSurveyUseCase =
          CreateSurveyUseCase(f.surveyRepository, f.surveyEditorRepository, f.transactionRunner),
        syncMutationsUseCase =
          SyncMutationsUseCase(
            f.mutationRepository,
            f.surveyRepository,
            f.transactionRunner,
            ConnectivityRepository(),
          ),
        libraryRepository = LibraryRepositoryImpl(f.store),
        resolveLibraryUseCase = ResolveLibraryUseCase(),
        exportSurveyData = ExportSurveyDataUseCase(),
        surveyEditorRepository = f.surveyEditorRepository,
      )
    val exportOptions = viewModel.uiState.value.survey.exportOptions

    // Coffee parcels link properties to EUDR concepts, so they receive the EUDR GeoJSON profile.
    val parcels = assertNotNull(exportOptions["coffee_parcels"])
    assertTrue(parcels.hasGeometry)
    assertEquals(listOf("eudr_geojson"), parcels.profilePlans.map { it.profile.id })

    // Other map layers in the same survey have no fields mapped to EUDR concepts, so they only
    // offer plain GeoJSON and no extraneous EUDR GeoJSON profile.
    val shadePlots = assertNotNull(exportOptions["shade_monitoring_plots"])
    assertTrue(shadePlots.hasGeometry)
    assertTrue(shadePlots.profilePlans.isEmpty())
    assertNull(viewModel.exportWithProfile("shade_monitoring_plots", "eudr_geojson"))

    val washingStations = assertNotNull(exportOptions["washing_stations"])
    assertTrue(washingStations.hasGeometry)
    assertTrue(washingStations.profilePlans.isEmpty())
    assertNull(viewModel.exportWithProfile("washing_stations", "eudr_geojson"))
  }

  @Test
  fun timeSeriesSheet_collapsesDetails_followsFeatureSelection_andYieldsToTablesOrClose() {
    val f = Fixture()
    val entity = f.uiState.survey.entities.first()
    f.viewModel.onEntitySelected(entity.id)
    f.viewModel.showTimeSeries()
    assertTrue(f.uiState.layout.isTimeSeriesOpen)
    assertTrue(f.uiState.layout.isTimeSeriesExpanded)
    assertFalse(f.uiState.layout.isDashboardTableExpanded)
    assertFalse(f.uiState.layout.isDetailsPanelExpanded)

    // Selecting another map feature keeps the dedicated time series sheet open.
    val other = f.uiState.survey.entities.first { it.id != entity.id }
    f.viewModel.onEntitySelected(other.id)
    assertTrue(f.uiState.layout.isTimeSeriesOpen)

    // "Show in table" closes the time series sheet, opens the data table, and docks details.
    f.viewModel.showDatasetInTable(entity.datasetId)
    assertFalse(f.uiState.layout.isTimeSeriesOpen)
    assertTrue(f.uiState.layout.isDashboardTableExpanded)
    assertFalse(f.uiState.layout.isDetailsPanelExpanded)

    // Closing the time series sheet explicitly hides it.
    f.viewModel.showTimeSeries()
    assertTrue(f.uiState.layout.isTimeSeriesOpen)
    f.viewModel.closeTimeSeries()
    assertFalse(f.uiState.layout.isTimeSeriesOpen)

    // Clearing entity selection also closes the time series sheet.
    f.viewModel.showTimeSeries()
    assertTrue(f.uiState.layout.isTimeSeriesOpen)
    f.viewModel.onEntitySelected(null)
    assertFalse(f.uiState.layout.isTimeSeriesOpen)
  }

  @Test
  fun withoutAnEditorDraft_noExportsAreOffered_orMade() {
    // The fixture has no SurveyEditorRepository, so the active survey has no draft.
    val f = Fixture()
    val datasetId = f.uiState.survey.entities.first().datasetId
    assertTrue(f.uiState.survey.exportOptions.isEmpty())
    assertNull(f.viewModel.exportGeoJson(datasetId))
    assertNull(f.viewModel.exportWithProfile(datasetId, "eudr_geojson"))
  }

  @Test
  fun surveyLibraries_coverPersonalSurveysAndMemberOrganizations_andFallBackForOthers() {
    val f = Fixture()
    val memberIds = f.uiState.signedInUserOrganizations.map { it.id }
    assertEquals(setOf("") + memberIds, f.uiState.survey.surveyLibraries.keys)
    assertEquals(null, f.uiState.surveyLibrary(null).organizationId)

    val unknown = f.uiState.surveyLibrary("org-not-a-member")
    assertEquals("org-not-a-member", unknown.organizationId)
  }

  @Test
  fun detailsPanel_togglesAndFollowsExplicitChanges() {
    val f = Fixture()
    f.viewModel.toggleDetailsPanel()
    assertFalse(f.uiState.layout.isDetailsPanelExpanded)
    f.viewModel.expandDetailsPanel()
    assertTrue(f.uiState.layout.isDetailsPanelExpanded)
    f.viewModel.collapseDetailsPanel()
    assertFalse(f.uiState.layout.isDetailsPanelExpanded)
  }

  @Test
  fun clearLayerSelection_keepsTheTableOnTheLayersDataset() {
    val f = Fixture()
    val datasetId = f.uiState.survey.entities.first().datasetId
    f.viewModel.selectLayer(datasetId)
    f.viewModel.clearLayerSelection()
    assertNull(f.uiState.layout.selectedLayerDatasetId)
    assertEquals(datasetId, f.uiState.layout.dashboardTableDatasetId)
  }

  @Test
  fun uiState_derivedQueries_resolveVisibleLayersRelatedEntitiesAndLocalSubmissions() {
    val f = Fixture()
    val state = f.uiState
    assertEquals(
      state.entityDatasetLayers.filter { it.isVisible },
      state.visibleEntityDatasetLayers,
    )
    val firstLayer = state.entityDatasetLayers.first()
    val withHidden =
      state.copy(
        survey =
          state.survey.copy(
            mapLayers =
              state.survey.mapLayers.map {
                if (it.id == firstLayer.id) it.copy(isVisible = false) else it
              }
          )
      )
    assertTrue(withHidden.visibleEntityDatasetLayers.none { it.id == firstLayer.id })

    val localSubmissionId = state.survey.mutations.firstNotNullOf { it.submissionId }
    val localSubmission =
      SubmissionPreviewItem(
        id = localSubmissionId,
        formId = "form-1",
        formTitle = "Inspection",
        formVersion = "1",
        collectorName = "Collector",
        collectorEmail = "collector@example.org",
        fields = emptyList(),
      )
    assertTrue(state.isSubmissionStoredOnDevice(localSubmission))
    assertFalse(state.isSubmissionStoredOnDevice(localSubmission.copy(id = "sub-remote-only")))

    val entity = state.survey.entities.first()
    assertNull(state.relatedEntityForPropertyValue(entity, "unreferenced-value-xyz"))
  }

  @Test
  fun uploads_areScopedToTheActiveSurvey() {
    val f = Fixture()
    assertEquals(9, f.uiState.uploads.allMutationsSorted.size)
    assertEquals(4, f.uiState.outboxMutationCount)

    val otherSurvey = f.uiState.survey.surveys.first { it.id != f.uiState.survey.activeSurveyId }
    f.viewModel.openSurveyOnWeb(otherSurvey.id)

    assertEquals(otherSurvey.id, f.uiState.survey.activeSurveyId)
    assertTrue(f.uiState.survey.mutations.isEmpty())
    assertTrue(f.uiState.uploads.filteredUploadMutations.isEmpty())
    assertEquals(0, f.uiState.outboxMutationCount)
    assertEquals(0, f.uiState.uploadedMutationCount)
    assertTrue(f.uiState.uploads.pendingUploadEntityIds.isEmpty())
  }
}
