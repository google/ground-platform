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
package org.openforis.collectone.app.ui.datacollection

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.openforis.collectone.app.client.pdf.PdfExportResult
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.repository.LocalStoreTransactionRunner
import org.openforis.collectone.app.data.repository.MutationRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyEditorRepositoryImpl
import org.openforis.collectone.app.domain.model.ImpactEvent
import org.openforis.collectone.app.domain.model.ImpactEventType
import org.openforis.collectone.app.domain.usecase.SyncMutationsUseCase
import org.openforis.collectone.app.testing.FakeOutboxSyncRepository
import org.openforis.collectone.app.ui.dashboard.UploadsViewModel

/**
 * Receipt activity of [RecordSharingViewModel]: PDF reports record `RECEIPT_GENERATED` when made
 * and `RECEIPT_SHARED` when shared or saved, queue offline, and upload with the next sync.
 */
class RecordSharingReceiptEventsTest {
  private val DataCollectionFixture.recorded: List<ImpactEvent>
    get() = runNow { impactEventRepository.getEvents() }

  private fun DataCollectionFixture.recorded(type: ImpactEventType) = recorded.filter {
    it.type == type
  }

  private fun DataCollectionFixture.syncMutations(): SyncMutationsUseCase {
    val mutationRepository = MutationRepositoryImpl(store)
    return SyncMutationsUseCase(
      mutationRepository = mutationRepository,
      connectivityRepository = connectivity,
      impactEventRepository = impactEventRepository,
      outboxSyncRepository =
        FakeOutboxSyncRepository(
          mutationRepository = mutationRepository,
          surveyRepository = surveyRepository,
          transactionRunner = LocalStoreTransactionRunner(store),
          impactEventRepository = impactEventRepository,
        ),
    )
  }

  @Test
  fun shareEntityPdf_recordsOneReceiptGenerated_forTheActiveSurveyAndFeature() = runTest {
    val f = DataCollectionFixture()
    val surveyId = f.uiState.survey.activeSurveyId
    val entity = f.uiState.survey.entities.first { it.id == "00000007-640e-5ed7-9874-4d6b6717f21d" }

    f.sharing.shareEntityPdf(entity.id)
    f.sharing.awaitSharedPdfSheet()
    // Reading state and previewing the open sheet record nothing more.
    f.sharingUiState.activeSharedPdfSheet
    f.sharing.previewActivePdf()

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
    f.sharing.shareEntityPdf("00000007-640e-5ed7-9874-4d6b6717f21d")
    f.sharing.awaitSharedPdfSheet()

    f.pdfExportClient.nextShareResult = PdfExportResult.FAILED
    f.sharing.shareActivePdf(SHARE_TITLE)
    f.pdfExportClient.nextShareResult = PdfExportResult.CANCELLED
    f.sharing.shareActivePdf(SHARE_TITLE)
    assertTrue(f.recorded(ImpactEventType.RECEIPT_SHARED).isEmpty())

    f.pdfExportClient.nextShareResult = PdfExportResult.SHARED
    f.sharing.shareActivePdf(SHARE_TITLE)
    val generated = f.recorded(ImpactEventType.RECEIPT_GENERATED).single()
    val shared = f.recorded(ImpactEventType.RECEIPT_SHARED).single()
    assertEquals(generated.surveyId, shared.surveyId)
    assertEquals(generated.featureCount, shared.featureCount)
    assertEquals(generated.areaHa, shared.areaHa)

    // Saving from the system share sheet counts as sharing too.
    f.sharing.shareEntityPdf("00000007-640e-5ed7-9874-4d6b6717f21d")
    f.sharing.awaitSharedPdfSheet()
    f.pdfExportClient.nextShareResult = PdfExportResult.SAVED
    f.sharing.shareActivePdf(SHARE_TITLE)
    assertEquals(2, f.recorded(ImpactEventType.RECEIPT_SHARED).size)
  }

  @Test
  fun saveActivePdf_recordsReceiptShared_forTheSubmissionsFeature() = runTest {
    val f = DataCollectionFixture()
    val submission =
      f.uiState.allSubmissions.first { it.id == "00000026-cca2-5594-b83f-02266f40048e" }
    val entity = f.uiState.survey.entities.first { it.id == submission.entityId }

    f.sharing.shareSubmissionPdf(submission.id)
    f.sharing.awaitSharedPdfSheet()
    f.sharing.saveActivePdf()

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
    f.sharing.downloadEntityPdf("00000007-640e-5ed7-9874-4d6b6717f21d")
    f.sharing.downloadSubmissionPdf("00000026-cca2-5594-b83f-02266f40048e")
    f.sharing.downloadEntityPdf("missing")
    f.sharing.shareSubmissionPdf("missing")
    f.sharing.awaitUiState { f.pdfExportClient.saved.size == 2 }

    assertEquals(2, f.recorded(ImpactEventType.RECEIPT_GENERATED).size)
    assertEquals(2, f.recorded(ImpactEventType.RECEIPT_SHARED).size)
  }

  @Test
  fun closingTheSheet_forgetsTheReceipt() = runTest {
    val f = DataCollectionFixture()
    f.sharing.shareEntityPdf("00000007-640e-5ed7-9874-4d6b6717f21d")
    f.sharing.awaitSharedPdfSheet()
    f.sharing.closeSharePdfSheet()
    f.sharing.saveActivePdf()
    f.sharing.shareActivePdf(SHARE_TITLE)

    assertEquals(listOf(ImpactEventType.RECEIPT_GENERATED), f.recorded.map { it.type })
  }

  @Test
  fun offlineReceipts_queue_andUploadWithTheNextSync() = runTest {
    val f = DataCollectionFixture()
    val surveyId = f.uiState.survey.activeSurveyId
    f.connectivity.setOnline(false)

    f.sharing.downloadEntityPdf("00000007-640e-5ed7-9874-4d6b6717f21d")
    f.sharing.awaitPdfExportMessage()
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
    f.sharing.shareEntityPdf("00000007-640e-5ed7-9874-4d6b6717f21d")
    f.sharing.awaitSharedPdfSheet()
    f.connectivity.setOnline(true)

    // A survey with no mutations: only the queued activity record uploads.
    val notice = runNow { f.syncMutations().syncAllOutboxMutations("survey-without-mutations") }
    assertEquals("Uploaded all pending changes to Collect One Cloud", notice)
    assertTrue(f.recorded.single().isUploaded)

    // Nothing left to upload.
    assertNull(runNow { f.syncMutations().syncAllOutboxMutations("survey-without-mutations") })
  }

  @Test
  fun dashboard_countsActivityRecordsWaitingToSync() = runTest {
    val f = DataCollectionFixture()
    val mutationRepository = MutationRepositoryImpl(f.store)
    val uploads =
      UploadsViewModel(
        surveyRepository = f.surveyRepository,
        mutationRepository = mutationRepository,
        syncMutationsUseCase = f.syncMutations(),
        impactEventRepository = f.impactEventRepository,
      )
    assertEquals(0, uploads.uiState.value.pendingActivityRecordCount)

    f.connectivity.setOnline(false)
    f.sharing.downloadEntityPdf("00000007-640e-5ed7-9874-4d6b6717f21d")
    f.sharing.awaitPdfExportMessage()
    assertEquals(2, uploads.uiState.value.pendingActivityRecordCount)

    f.connectivity.setOnline(true)
    uploads.syncAllOutboxMutations()
    assertEquals(0, uploads.uiState.value.pendingActivityRecordCount)
    assertFalse(f.recorded.any { !it.isUploaded })
  }
}

private const val SHARE_TITLE = "Coffee parcel report"
