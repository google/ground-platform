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
package org.openforis.collectone.v2.app.ui.datacollection

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.openforis.collectone.v2.app.client.pdf.PdfExportResult
import org.openforis.collectone.v2.app.data.datasource.local.store.runNow
import org.openforis.collectone.v2.app.data.repository.LocalStoreTransactionRunner
import org.openforis.collectone.v2.app.data.repository.MutationRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.OrganizationRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.SurveyEditorRepositoryImpl
import org.openforis.collectone.v2.app.domain.model.ImpactEvent
import org.openforis.collectone.v2.app.domain.model.ImpactEventType
import org.openforis.collectone.v2.app.domain.usecase.CreateSurveyUseCase
import org.openforis.collectone.v2.app.domain.usecase.ExportSurveyDataUseCase
import org.openforis.collectone.v2.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.v2.app.domain.usecase.SyncMutationsUseCase
import org.openforis.collectone.v2.app.ui.dashboard.DashboardViewModel

/**
 * Receipt activity of [DataCollectionViewModel]: PDF reports record `RECEIPT_GENERATED` when made
 * and `RECEIPT_SHARED` when shared or saved, queue offline, and upload with the next sync.
 */
class DataCollectionReceiptEventsTest {
  private val DataCollectionFixture.recorded: List<ImpactEvent>
    get() = runNow { impactEventRepository.getEvents() }

  private fun DataCollectionFixture.recorded(type: ImpactEventType) = recorded.filter {
    it.type == type
  }

  private fun DataCollectionFixture.syncMutations() =
    SyncMutationsUseCase(
      mutationRepository = MutationRepositoryImpl(store),
      surveyRepository = surveyRepository,
      transactionRunner = LocalStoreTransactionRunner(store),
      connectivityRepository = connectivity,
      impactEventRepository = impactEventRepository,
    )

  @Test
  fun shareEntityPdf_recordsOneReceiptGenerated_forTheActiveSurveyAndFeature() = runTest {
    val f = DataCollectionFixture()
    val surveyId = f.uiState.survey.activeSurveyId
    val entity = f.uiState.survey.entities.first { it.id == "00000007-640e-5ed7-9874-4d6b6717f21d" }

    f.viewModel.shareEntityPdf(entity.id)
    f.viewModel.awaitSharedPdfSheet()
    // Reading state and previewing the open sheet record nothing more.
    f.uiState.sharing.activeSharedPdfSheet
    f.viewModel.previewActivePdf()

    val event = f.recorded.single()
    assertEquals(ImpactEventType.RECEIPT_GENERATED, event.type)
    assertEquals(surveyId, event.surveyId)
    assertEquals(1, event.featureCount)
    assertEquals(entity.areaHectares, event.areaHa)
    val survey = runNow { f.surveyRepository.getSurveys() }.first { it.id == surveyId }
    assertEquals(survey.organizationId, event.organizationId)
    assertTrue(event.organizationId != null, "The sample survey belongs to an organization")
    assertEquals(
      runNow { SurveyEditorRepositoryImpl(f.store).getDraft(surveyId) }.details.purposeIds,
      event.purposeIds,
    )
    assertTrue(event.purposeIds.isNotEmpty(), "The sample survey has Purpose Packs")
    assertEquals(runNow { f.authRepository.getSession() }.profile.email, event.actorUserId)
    assertNull(event.exportProfileId)
    assertTrue(event.isUploaded, "Recorded online, the event uploads right away")
  }

  @Test
  fun shareActivePdf_recordsReceiptShared_onlyWhenSharedOrSaved() = runTest {
    val f = DataCollectionFixture()
    f.viewModel.shareEntityPdf("00000007-640e-5ed7-9874-4d6b6717f21d")
    f.viewModel.awaitSharedPdfSheet()

    f.pdfExportClient.nextShareResult = PdfExportResult.FAILED
    f.viewModel.shareActivePdf(SHARE_TITLE)
    f.pdfExportClient.nextShareResult = PdfExportResult.CANCELLED
    f.viewModel.shareActivePdf(SHARE_TITLE)
    assertTrue(f.recorded(ImpactEventType.RECEIPT_SHARED).isEmpty())

    f.pdfExportClient.nextShareResult = PdfExportResult.SHARED
    f.viewModel.shareActivePdf(SHARE_TITLE)
    val generated = f.recorded(ImpactEventType.RECEIPT_GENERATED).single()
    val shared = f.recorded(ImpactEventType.RECEIPT_SHARED).single()
    assertEquals(generated.surveyId, shared.surveyId)
    assertEquals(generated.featureCount, shared.featureCount)
    assertEquals(generated.areaHa, shared.areaHa)

    // Saving from the system share sheet counts as sharing too.
    f.viewModel.shareEntityPdf("00000007-640e-5ed7-9874-4d6b6717f21d")
    f.viewModel.awaitSharedPdfSheet()
    f.pdfExportClient.nextShareResult = PdfExportResult.SAVED
    f.viewModel.shareActivePdf(SHARE_TITLE)
    assertEquals(2, f.recorded(ImpactEventType.RECEIPT_SHARED).size)
  }

  @Test
  fun saveActivePdf_recordsReceiptShared_forTheSubmissionsFeature() = runTest {
    val f = DataCollectionFixture()
    val submission =
      f.uiState.allSubmissions.first { it.id == "00000026-cca2-5594-b83f-02266f40048e" }
    val entity = f.uiState.survey.entities.first { it.id == submission.entityId }

    f.viewModel.shareSubmissionPdf(submission.id)
    f.viewModel.awaitSharedPdfSheet()
    f.viewModel.saveActivePdf()

    assertEquals(
      listOf(ImpactEventType.RECEIPT_GENERATED, ImpactEventType.RECEIPT_SHARED),
      f.recorded.map { it.type },
    )
    f.recorded.forEach { event ->
      assertEquals(1, event.featureCount)
      assertEquals(entity.areaHectares, event.areaHa)
    }
  }

  @Test
  fun downloads_recordReceiptGeneratedAndShared_andUnknownRecordsNothing() = runTest {
    val f = DataCollectionFixture()
    f.viewModel.downloadEntityPdf("00000007-640e-5ed7-9874-4d6b6717f21d")
    f.viewModel.downloadSubmissionPdf("00000026-cca2-5594-b83f-02266f40048e")
    f.viewModel.downloadEntityPdf("missing")
    f.viewModel.shareSubmissionPdf("missing")
    f.viewModel.awaitUiState { f.pdfExportClient.saved.size == 2 }

    assertEquals(2, f.recorded(ImpactEventType.RECEIPT_GENERATED).size)
    assertEquals(2, f.recorded(ImpactEventType.RECEIPT_SHARED).size)
  }

  @Test
  fun closingTheSheet_forgetsTheReceipt() = runTest {
    val f = DataCollectionFixture()
    f.viewModel.shareEntityPdf("00000007-640e-5ed7-9874-4d6b6717f21d")
    f.viewModel.awaitSharedPdfSheet()
    f.viewModel.closeSharePdfSheet()
    f.viewModel.saveActivePdf()
    f.viewModel.shareActivePdf(SHARE_TITLE)

    assertEquals(listOf(ImpactEventType.RECEIPT_GENERATED), f.recorded.map { it.type })
  }

  @Test
  fun offlineReceipts_queue_andUploadWithTheNextSync() = runTest {
    val f = DataCollectionFixture()
    val surveyId = f.uiState.survey.activeSurveyId
    f.connectivity.setOnline(false)

    f.viewModel.downloadEntityPdf("00000007-640e-5ed7-9874-4d6b6717f21d")
    f.viewModel.awaitPdfExportMessage()
    assertEquals(2, f.recorded.size)
    assertTrue(f.recorded.none { it.isUploaded }, "Recorded offline, events wait on the device")

    // Syncing while still offline keeps them queued.
    val sync = f.syncMutations()
    assertEquals(
      SyncMutationsUseCase.OFFLINE_UPLOAD_NOTICE,
      runNow { sync.syncAllOutboxMutations(surveyId) },
    )
    assertTrue(f.recorded.none { it.isUploaded })

    f.connectivity.setOnline(true)
    runNow { sync.syncAllOutboxMutations(surveyId) }
    assertTrue(f.recorded.all { it.isUploaded })
    assertEquals(0, runNow { f.impactEventRepository.markAllUploaded() })
  }

  @Test
  fun offlineReceipts_uploadEvenWhenTheOutboxIsEmpty() = runTest {
    val f = DataCollectionFixture()
    f.connectivity.setOnline(false)
    f.viewModel.shareEntityPdf("00000007-640e-5ed7-9874-4d6b6717f21d")
    f.viewModel.awaitSharedPdfSheet()
    f.connectivity.setOnline(true)

    // A survey with no mutations: only the queued activity record uploads.
    val notice = runNow { f.syncMutations().syncAllOutboxMutations("survey-without-mutations") }
    assertEquals("Uploaded 1 activity record(s) to Collect One Cloud", notice)
    assertTrue(f.recorded.single().isUploaded)

    // Nothing left to upload.
    assertNull(runNow { f.syncMutations().syncAllOutboxMutations("survey-without-mutations") })
  }

  @Test
  fun dashboard_countsActivityRecordsWaitingToSync() = runTest {
    val f = DataCollectionFixture()
    val mutationRepository = MutationRepositoryImpl(f.store)
    val transactionRunner = LocalStoreTransactionRunner(f.store)
    val dashboard =
      DashboardViewModel(
        surveyRepository = f.surveyRepository,
        organizationRepository = OrganizationRepositoryImpl(f.store),
        authRepository = f.authRepository,
        mutationRepository = mutationRepository,
        createSurveyUseCase =
          CreateSurveyUseCase(
            f.surveyRepository,
            SurveyEditorRepositoryImpl(f.store),
            transactionRunner,
          ),
        syncMutationsUseCase = f.syncMutations(),
        resolveLibraryUseCase = ResolveLibraryUseCase(),
        impactEventRepository = f.impactEventRepository,
        exportSurveyData = ExportSurveyDataUseCase(),
      )
    assertEquals(0, dashboard.uiState.value.uploads.pendingActivityRecordCount)

    f.connectivity.setOnline(false)
    f.viewModel.downloadEntityPdf("00000007-640e-5ed7-9874-4d6b6717f21d")
    f.viewModel.awaitPdfExportMessage()
    assertEquals(2, dashboard.uiState.value.uploads.pendingActivityRecordCount)

    f.connectivity.setOnline(true)
    dashboard.syncAllOutboxMutations()
    assertEquals(0, dashboard.uiState.value.uploads.pendingActivityRecordCount)
    assertFalse(f.recorded.any { !it.isUploaded })
  }
}

private const val SHARE_TITLE = "Coffee parcel report"
