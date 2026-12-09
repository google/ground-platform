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
package org.openforis.collectone.app.ui.dashboard

import app.cash.turbine.test
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.app.domain.model.UploadStatusFilter
import org.openforis.collectone.app.domain.usecase.CreateSurveyUseCase
import org.openforis.collectone.app.ui.navigation.EntityDetailsPane

/** The dashboard's surveys, panels, tables and selection, on [DashboardFixture]. */
class DashboardViewModelTest {
  @Test
  fun initialState_hasDefaultLayout_andSeededData() {
    val f = DashboardFixture()
    assertTrue(f.uiState.layout.isSidePanelExpanded)
    assertEquals(DashboardUiState.DEFAULT_SIDE_PANEL_WIDTH_DP, f.uiState.layout.sidePanelWidthDp)
    assertTrue(f.uiState.layout.isDetailsPanelExpanded)
    assertFalse(f.uiState.layout.isDashboardTableExpanded)
    assertNull(f.uiState.layout.dashboardTableDatasetId)
    assertNull(f.uiState.layout.selectedLayerDatasetId)
    assertEquals(EntityDetailsPane.PROPERTIES, f.uiState.layout.entityDetailsPane)
    assertTrue(f.surveysState.surveys.isNotEmpty())
    assertTrue(f.surveysState.hasOpenableActiveSurvey)
    assertTrue(f.uiState.survey.entities.isNotEmpty())
    assertTrue(f.uiState.entityDatasetLayers.isNotEmpty())
    assertEquals(SampleOrganizationsData.SIGNED_IN_EMAIL, f.surveysState.signedInUserEmail)
    assertTrue(f.surveysState.signedInUserOrganizations.isNotEmpty())
    assertEquals(9, f.uploadsState.allMutationsSorted.size)
    assertEquals(4, f.uploadsState.outboxMutationCount)
    assertEquals(5, f.uploadsState.uploadedMutationCount)
  }

  @Test
  fun sidePanelWidth_isClamped_ignoresNonFinite_andKeptWhileCollapsed() {
    val f = DashboardFixture()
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
    val f = DashboardFixture()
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
    val f = DashboardFixture()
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
    val f = DashboardFixture()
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
    val f = DashboardFixture()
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
    val f = DashboardFixture()
    assertEquals(emptySet(), f.uiState.layout.collapsedListDatasetIds)
    f.viewModel.toggleListDatasetCollapsed("plots")
    f.viewModel.toggleListDatasetCollapsed("trees")
    assertEquals(setOf("plots", "trees"), f.uiState.layout.collapsedListDatasetIds)
    f.viewModel.toggleListDatasetCollapsed("plots")
    assertEquals(setOf("trees"), f.uiState.layout.collapsedListDatasetIds)
  }

  @Test
  fun openSurveyOnWeb_switchesActiveSurvey_resetsTable_andIgnoresUnknownIds() = runTest {
    val f = DashboardFixture()
    f.surveys.events.test {
      val target = f.surveysState.surveys.first { it.id != f.surveysState.activeSurveyId }
      val datasetId = f.uiState.survey.entities.first().datasetId
      f.viewModel.selectLayer(datasetId)
      f.viewModel.updateDashboardTableExpanded(true)

      f.surveys.openSurveyOnWeb(target.id)
      f.viewModel.onSurveyOpened()
      assertEquals(target.id, f.surveysState.activeSurveyId)
      assertEquals(target.id, runNow { f.surveyRepository.getActiveSurveyId() })
      assertNull(f.uiState.layout.selectedLayerDatasetId)
      assertNull(f.uiState.layout.dashboardTableDatasetId)
      assertFalse(f.uiState.layout.isDashboardTableExpanded)
      assertEquals(DashboardEvent.SurveyActivated(target.id), expectMostRecentItem())

      f.surveys.openSurveyOnWeb("survey-missing")
      assertEquals(target.id, f.surveysState.activeSurveyId)
      expectNoEvents()
    }
  }

  @Test
  fun createSurvey_addsAnOwnedSurveyInTheOrganization_opensIt_andNotifies() = runTest {
    val f = DashboardFixture()
    f.surveys.events.test {
      val before = f.surveysState.surveys.size
      val kfs =
        assertNotNull(f.surveysState.organization(SampleOrganizationsData.KENYA_FOREST_SERVICE))

      val id = f.surveys.createSurvey("Mangrove Nursery Audit", kfs.id)
      assertEquals(before + 1, f.surveysState.surveys.size)
      val created = f.surveysState.surveys.last()
      assertEquals(id, created.id)
      assertEquals("Mangrove Nursery Audit", created.title)
      assertEquals(SampleOrganizationsData.SIGNED_IN_EMAIL, created.ownerEmail)
      assertEquals(kfs.id, created.organizationId)
      assertEquals(id, f.surveysState.activeSurveyId)
      val draft = runNow { f.surveyEditorRepository.getDraft(id) }
      assertEquals(kfs.id, draft.details.organizationId)
      assertEquals(SampleOrganizationsData.SIGNED_IN_EMAIL, draft.sharing.ownerEmail)
      assertEquals(DashboardEvent.SurveyActivated(id), awaitItem())
      assertEquals(DashboardEvent.Notice("Created survey \"Mangrove Nursery Audit\"."), awaitItem())

      // A second survey with the same title gets its own random ID.
      assertNotEquals(id, f.surveys.createSurvey("Mangrove Nursery Audit"))
      val personal = f.surveys.createSurvey("   ")
      assertEquals(
        CreateSurveyUseCase.DEFAULT_TITLE,
        f.surveysState.surveys.first { it.id == personal }.title,
      )
      assertNull(f.surveysState.surveys.first { it.id == personal }.organizationId)
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun reset_restoresSessionDefaults() {
    val f = DashboardFixture()
    f.viewModel.updateSidePanelWidth(480f)
    f.viewModel.collapseSidePanel()
    f.viewModel.updateDashboardTableExpanded(true)
    f.viewModel.selectLayer(f.uiState.survey.entities.first().datasetId)
    f.uploads.toggleUploadStatusFilter(UploadStatusFilter.FAILED)
    f.viewModel.toggleListDatasetCollapsed("plots")

    f.viewModel.reset()
    f.uploads.reset()

    assertEquals(DashboardUiState(), f.uiState.copy(survey = DashboardDataState()))
    assertEquals(
      UploadsUiState(),
      f.uploadsState.copy(
        mutations = emptyList(),
        allMutationsSorted = emptyList(),
        filteredUploadMutations = emptyList(),
        outboxMutations = emptyList(),
        uploadedMutations = emptyList(),
        pendingUploadEntityIds = emptySet(),
        entitiesById = emptyMap(),
        mapLayersById = emptyMap(),
      ),
    )
  }

  @Test
  fun dashboardTable_autoCollapsesSidePanelWhenExpanded_andRestoresItOnClose() {
    val f = DashboardFixture()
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
  fun timeSeriesSheet_collapsesDetails_followsFeatureSelection_andYieldsToTablesOrClose() {
    val f = DashboardFixture()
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
  fun surveyLibraries_coverPersonalSurveysAndMemberOrganizations_andFallBackForOthers() {
    val f = DashboardFixture()
    val memberIds = f.surveysState.signedInUserOrganizations.map { it.id }
    assertEquals(setOf("") + memberIds, f.surveysState.surveyLibraries.keys)
    assertEquals(null, f.surveysState.surveyLibrary(null).organizationId)

    val unknown = f.surveysState.surveyLibrary("org-not-a-member")
    assertEquals("org-not-a-member", unknown.organizationId)
  }

  @Test
  fun detailsPanel_togglesAndFollowsExplicitChanges() {
    val f = DashboardFixture()
    f.viewModel.toggleDetailsPanel()
    assertFalse(f.uiState.layout.isDetailsPanelExpanded)
    f.viewModel.expandDetailsPanel()
    assertTrue(f.uiState.layout.isDetailsPanelExpanded)
    f.viewModel.collapseDetailsPanel()
    assertFalse(f.uiState.layout.isDetailsPanelExpanded)
  }

  @Test
  fun clearLayerSelection_keepsTheTableOnTheLayersDataset() {
    val f = DashboardFixture()
    val datasetId = f.uiState.survey.entities.first().datasetId
    f.viewModel.selectLayer(datasetId)
    f.viewModel.clearLayerSelection()
    assertNull(f.uiState.layout.selectedLayerDatasetId)
    assertEquals(datasetId, f.uiState.layout.dashboardTableDatasetId)
  }

  @Test
  fun uiState_derivedQueries_resolveVisibleLayersRelatedEntitiesAndLocalSubmissions() {
    val f = DashboardFixture()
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

    val localSubmissionId = f.uploadsState.mutations.firstNotNullOf { it.submissionId }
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
    assertTrue(f.uploadsState.isSubmissionStoredOnDevice(localSubmission))
    assertFalse(
      f.uploadsState.isSubmissionStoredOnDevice(localSubmission.copy(id = "sub-remote-only"))
    )

    val entity = state.survey.entities.first()
    assertNull(state.relatedEntityForPropertyValue(entity, "unreferenced-value-xyz"))
  }
}
