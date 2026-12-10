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
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.openforis.collectone.app.client.pdf.PdfExportResult
import org.openforis.collectone.app.client.pdf.RecordPdfReports
import org.openforis.collectone.app.client.pdf.pdfLiteral
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.domain.model.ImpactEventType
import org.openforis.collectone.app.domain.model.updatedAtLabel
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_pdf_saved
import org.openforis.collectone.app.resources.app_pdf_saved_with_summary
import org.openforis.collectone.app.resources.app_pdf_share_failed
import org.openforis.collectone.app.ui.text.UiText

/**
 * Unit tests for [RecordSharingViewModel]'s PDF exports: offline entity report filtering,
 * serialized export ordering, Share PDF sheet lifecycle (`shareActivePdf`, `saveActivePdf`,
 * `previewActivePdf`, `closeSharePdfSheet`, `reset`), and receipt event recording.
 *
 * JVM-only: reports load their text with Compose resources' `getString`, which on Android reads
 * `android.content.res.Resources`, a stub that throws in Android unit tests.
 */
class RecordSharingViewModelTest {
  private val noSubmissions = pdfLiteral("No submissions recorded yet.")

  @Test
  fun offlineEntityReport_leavesOutOthersSubmissions_unlessOfflineIsIgnored() = runTest {
    val f = DataCollectionFixture()
    // The fake auth client's profile is the collector, even while signed out.
    val collector = f.authClient.currentProfile().email
    val entity =
      f.uiState.survey.entities.first { e ->
        e.submissions.isNotEmpty() &&
          e.submissions.none { it.collectorEmail.equals(collector, ignoreCase = true) }
      }

    val online = assertNotNull(f.sharing.generateEntityPdf(entity.id)).bytes.decodeToString()
    f.connectivity.setOnline(false)
    val offline = assertNotNull(f.sharing.generateEntityPdf(entity.id)).bytes.decodeToString()
    val ignoringOffline =
      assertNotNull(f.sharing.generateEntityPdf(entity.id, ignoreOffline = true))
        .bytes
        .decodeToString()

    assertFalse(online.contains(noSubmissions))
    assertTrue(offline.contains(noSubmissions))
    assertFalse(ignoringOffline.contains(noSubmissions))
  }

  @Test
  fun shareSheetOfASubmissionWithoutItsCollectorsIdentity_saysTheIdentityIsHidden() = runTest {
    val f = DataCollectionFixture()
    val hidden =
      f.uiState.allSubmissions
        .first()
        .copy(id = "hidden-collector", entityId = "", collectorName = "", collectorEmail = "")
    f.surveyRepository.setStandaloneSubmissions(listOf(hidden))
    // The ViewModel observes the records, so it sees the new submission a moment later.
    withContext(Dispatchers.Default) {
      withTimeout(10.seconds) {
        while (f.sharing.generateSubmissionPdf(hidden.id) == null) delay(10.milliseconds)
      }
    }

    f.sharing.shareSubmissionPdf(hidden.id)

    val sheet = f.sharing.awaitSharedPdfSheet()
    assertEquals("Participant (identity hidden) • ${hidden.updatedAtLabel}", sheet.subtitle)
  }

  @Test
  fun downloads_finishInTheOrderTheyWereAskedFor() = runTest {
    val f = DataCollectionFixture()
    val entity = f.uiState.survey.entities.first { it.submissions.isNotEmpty() }
    val submission = f.uiState.allSubmissions.first()

    f.sharing.downloadEntityPdf(entity.id)
    f.sharing.downloadSubmissionPdf(submission.id)
    f.sharing.downloadEntityPdf(entity.id, ignoreOffline = true)
    f.sharing.awaitUiState { f.pdfExportClient.saved.size == 3 }

    assertEquals(
      listOf(
        RecordPdfReports.entityFileName(entity),
        RecordPdfReports.submissionFileName(submission),
        RecordPdfReports.entityFileName(entity),
      ),
      f.pdfExportClient.saved,
    )
  }

  @Test
  fun unknownTargets_andClosedSheetActions_areNoOps() = runTest {
    val f = DataCollectionFixture()

    f.sharing.shareEntityPdf("missing")
    f.sharing.shareSubmissionPdf("missing")
    f.sharing.downloadEntityPdf("missing")
    f.sharing.downloadSubmissionPdf("missing")
    f.sharing.shareActivePdf("Nothing open")
    f.sharing.saveActivePdf()
    f.sharing.previewActivePdf()

    assertNull(f.sharing.generateEntityPdf("missing"))
    assertNull(f.sharing.generateSubmissionPdf("missing"))
    assertNull(f.sharingUiState.activeSharedPdfSheet)
    assertTrue(f.pdfExportClient.saved.isEmpty())
    assertTrue(f.pdfExportClient.shared.isEmpty())
    assertTrue(f.pdfExportClient.previewed.isEmpty())
  }

  @Test
  fun shareSheet_handlesPreviewFailedCancelledSavedSharedAndReceipts() = runTest {
    val f = DataCollectionFixture()
    val entity = f.uiState.survey.entities.first { it.submissions.isNotEmpty() }
    val submission = entity.submissions.first()

    f.sharing.shareEntityPdf(entity.id)
    val entitySheet = f.sharing.awaitSharedPdfSheet()
    assertEquals(entity.id, entitySheet.targetId)

    f.sharing.previewActivePdf()
    assertEquals(listOf(entitySheet.pdfFileName), f.pdfExportClient.previewed)

    // FAILED sets an error message and keeps the sheet open.
    f.pdfExportClient.nextShareResult = PdfExportResult.FAILED
    f.sharing.shareActivePdf("Parcel report")
    assertNotNull(f.sharingUiState.activeSharedPdfSheet)
    assertEquals(
      UiText.Resource(Res.string.app_pdf_share_failed, listOf(entitySheet.pdfFileName)),
      f.sharingUiState.pdfExportMessage,
    )

    // CANCELLED keeps the sheet open without an error message once dismissed.
    f.sharing.dismissPdfExportMessage()
    f.pdfExportClient.nextShareResult = PdfExportResult.CANCELLED
    f.sharing.shareActivePdf("Parcel report")
    assertNotNull(f.sharingUiState.activeSharedPdfSheet)
    assertNull(f.sharingUiState.pdfExportMessage)

    // SAVED records RECEIPT_SHARED, closes the sheet, and shows a saved notice.
    f.pdfExportClient.nextShareResult = PdfExportResult.SAVED
    f.sharing.shareActivePdf("Parcel report")
    assertNull(f.sharingUiState.activeSharedPdfSheet)
    assertEquals(
      UiText.Resource(Res.string.app_pdf_saved, listOf(entitySheet.pdfFileName)),
      f.sharingUiState.pdfExportMessage,
    )

    // Submission sheet: saveActivePdf saves bytes, closes sheet, and records receipt events.
    f.sharing.shareSubmissionPdf(submission.id)
    val subSheet = f.sharing.awaitSharedPdfSheet()
    assertEquals(submission.id, subSheet.targetId)
    f.sharing.saveActivePdf()
    assertNull(f.sharingUiState.activeSharedPdfSheet)
    assertEquals(
      Res.string.app_pdf_saved_with_summary,
      assertIs<UiText.Resource>(f.sharingUiState.pdfExportMessage).resource,
    )

    // SHARED closes the sheet silently without setting pdfExportMessage.
    f.sharing.dismissPdfExportMessage()
    f.pdfExportClient.nextShareResult = PdfExportResult.SHARED
    f.sharing.shareEntityPdf(entity.id)
    f.sharing.awaitSharedPdfSheet()
    f.sharing.shareActivePdf("Parcel report")
    assertNull(f.sharingUiState.activeSharedPdfSheet)
    assertNull(f.sharingUiState.pdfExportMessage)

    val events = runNow { f.impactEventRepository.getEvents() }
    assertEquals(3, events.count { it.type == ImpactEventType.RECEIPT_GENERATED })
    assertEquals(3, events.count { it.type == ImpactEventType.RECEIPT_SHARED })
  }

  @Test
  fun reset_andCloseSharePdfSheet_dropOpenPdfAndMessage() = runTest {
    val f = DataCollectionFixture()
    val entity = f.uiState.survey.entities.first()
    f.sharing.shareEntityPdf(entity.id)
    f.sharing.awaitSharedPdfSheet()
    f.sharing.closeSharePdfSheet()
    assertNull(f.sharingUiState.activeSharedPdfSheet)

    f.sharing.shareEntityPdf(entity.id)
    f.sharing.awaitSharedPdfSheet()
    f.sharing.downloadEntityPdf(entity.id)
    f.sharing.awaitPdfExportMessage()

    f.sharing.reset()

    assertNull(f.sharingUiState.activeSharedPdfSheet)
    assertNull(f.sharingUiState.pdfExportMessage)
    // The sheet's PDF went with it: nothing is left to share or save.
    f.sharing.saveActivePdf()
    assertEquals(1, f.pdfExportClient.saved.size)
  }

  @Test
  fun viewPdf_opensTheReportInTheViewer_withoutTheShareSheet() = runTest {
    val f = DataCollectionFixture()
    val entity = f.uiState.survey.entities.first { it.submissions.isNotEmpty() }
    val submission = entity.submissions.first()

    f.sharing.viewEntityPdf(entity.id)
    f.sharing.viewSubmissionPdf(submission.id)
    awaitPreviewed(f.pdfExportClient, count = 2)

    assertEquals(
      listOf(
        RecordPdfReports.entityFileName(entity),
        RecordPdfReports.submissionFileName(submission),
      ),
      f.pdfExportClient.previewed,
    )
    assertNull(f.sharingUiState.activeSharedPdfSheet)
    assertNull(f.sharingUiState.pdfExportMessage)
    assertTrue(f.pdfExportClient.saved.isEmpty())
  }

  @Test
  fun viewPdf_saysSoWhenTheDeviceHasNoPdfViewer() = runTest {
    val f = DataCollectionFixture()
    val entity = f.uiState.survey.entities.first { it.submissions.isNotEmpty() }
    f.pdfExportClient.nextPreviewOpens = false

    f.sharing.viewEntityPdf(entity.id)

    assertNotNull(f.sharing.awaitPdfExportMessage())
    assertEquals(1, f.pdfExportClient.previewed.size)
  }

  /**
   * Waits, in real time, until [client] was asked to open [count] PDFs. Viewing a PDF changes no UI
   * state to wait on.
   */
  private suspend fun awaitPreviewed(client: RecordingPdfExportClient, count: Int) =
    withContext(Dispatchers.Default) {
      withTimeout(10.seconds) { while (client.previewed.size < count) delay(10.milliseconds) }
    }

  @Test
  fun viewPdf_ofAnUnknownRecord_doesNothing() = runTest {
    val f = DataCollectionFixture()

    f.sharing.viewEntityPdf("missing")
    f.sharing.viewSubmissionPdf("missing")

    assertTrue(f.pdfExportClient.previewed.isEmpty())
  }
}
