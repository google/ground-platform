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
import kotlinx.coroutines.test.runTest
import org.openforis.collectone.app.client.pdf.PdfExportResult
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_pdf_saved
import org.openforis.collectone.app.resources.app_pdf_saved_with_summary
import org.openforis.collectone.app.resources.app_pdf_share_failed
import org.openforis.collectone.app.resources.app_pdf_share_title_map_feature
import org.openforis.collectone.app.ui.text.UiText

class DataCollectionPdfSharingTest {
  @Test
  fun qrCodeDialog_opensAndCloses() {
    val f = DataCollectionFixture()
    f.sharing.openEntityQrCode("00000007-640e-5ed7-9874-4d6b6717f21d")
    assertEquals("00000007-640e-5ed7-9874-4d6b6717f21d", f.sharingUiState.activeQrCodeEntity?.id)
    f.sharing.closeEntityQrCode()
    assertNull(f.sharingUiState.activeQrCodeEntity)
  }

  @Test
  fun shareEntityPdf_opensSheet_andSharingClosesIt() = runTest {
    val f = DataCollectionFixture()
    f.sharing.shareEntityPdf("00000007-640e-5ed7-9874-4d6b6717f21d")
    val sheet = f.sharing.awaitSharedPdfSheet()
    assertEquals("00000007-640e-5ed7-9874-4d6b6717f21d", sheet.targetId)
    assertTrue(sheet.pdfFileName.endsWith(".pdf"))

    f.sharing.previewActivePdf()
    assertEquals(listOf(sheet.pdfFileName), f.pdfExportClient.previewed)

    assertEquals(
      Res.string.app_pdf_share_title_map_feature,
      assertIs<UiText.Resource>(sheet.shareTitle).resource,
    )
    f.sharing.shareActivePdf("Coffee parcel report")
    assertEquals(sheet.pdfFileName to "Coffee parcel report", f.pdfExportClient.shared.single())
    assertNull(f.sharingUiState.activeSharedPdfSheet)
    assertNull(f.sharingUiState.pdfExportMessage)
  }

  @Test
  fun shareActivePdf_reportsSavedFailedAndCancelled() = runTest {
    val f = DataCollectionFixture()
    f.pdfExportClient.nextShareResult = PdfExportResult.FAILED
    f.sharing.shareEntityPdf("00000007-640e-5ed7-9874-4d6b6717f21d")
    val fileName = f.sharing.awaitSharedPdfSheet().pdfFileName
    f.sharing.shareActivePdf(SHARE_TITLE)
    assertNotNull(f.sharingUiState.activeSharedPdfSheet)
    assertEquals(
      UiText.Resource(Res.string.app_pdf_share_failed, listOf(fileName)),
      f.sharingUiState.pdfExportMessage,
    )

    f.pdfExportClient.nextShareResult = PdfExportResult.CANCELLED
    f.sharing.dismissPdfExportMessage()
    f.sharing.shareActivePdf(SHARE_TITLE)
    assertNotNull(f.sharingUiState.activeSharedPdfSheet)
    assertNull(f.sharingUiState.pdfExportMessage)

    f.pdfExportClient.nextShareResult = PdfExportResult.SAVED
    f.sharing.shareActivePdf(SHARE_TITLE)
    assertNull(f.sharingUiState.activeSharedPdfSheet)
    assertEquals(
      UiText.Resource(Res.string.app_pdf_saved, listOf(fileName)),
      f.sharingUiState.pdfExportMessage,
    )
  }

  @Test
  fun saveActivePdf_andDownloads_saveThroughTheClient() = runTest {
    val f = DataCollectionFixture()
    f.sharing.shareSubmissionPdf("00000026-cca2-5594-b83f-02266f40048e")
    val sheet = f.sharing.awaitSharedPdfSheet()
    assertEquals("00000026-cca2-5594-b83f-02266f40048e", sheet.targetId)
    f.sharing.saveActivePdf()
    assertEquals(listOf(sheet.pdfFileName), f.pdfExportClient.saved)
    assertNull(f.sharingUiState.activeSharedPdfSheet)
    val message = assertIs<UiText.Resource>(f.sharingUiState.pdfExportMessage)
    assertEquals(Res.string.app_pdf_saved_with_summary, message.resource)
    assertEquals(sheet.pdfFileName, message.args.first())

    f.sharing.downloadEntityPdf("00000007-640e-5ed7-9874-4d6b6717f21d")
    f.sharing.downloadSubmissionPdf("00000026-cca2-5594-b83f-02266f40048e")
    f.sharing.awaitUiState { f.pdfExportClient.saved.size == 3 }
    assertNull(f.sharingUiState.activeSharedPdfSheet)

    f.sharing.closeSharePdfSheet()
    // Unknown IDs are dropped right away, without generating anything.
    f.sharing.downloadEntityPdf("missing")
    assertEquals(3, f.pdfExportClient.saved.size)
  }

  @Test
  fun canSharePdfFiles_followsTheClient() {
    val f = DataCollectionFixture(pdfExportClient = RecordingPdfExportClient(canShareFiles = false))
    assertFalse(f.sharingUiState.canSharePdfFiles)
  }
}

private const val SHARE_TITLE = "Coffee parcel report"
