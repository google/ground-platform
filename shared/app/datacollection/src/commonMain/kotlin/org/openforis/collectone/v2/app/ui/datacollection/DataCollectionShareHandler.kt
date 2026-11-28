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

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.update

/** Sharing records: QR codes and PDF reports. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DataCollectionShareHandler(private val core: DataCollectionState) :
  RecordShareActions {
  private val pdfExports
    get() = core.pdfExports

  private val session
    get() = core.session

  // --- QR code & PDF export ---

  override fun openEntityQrCode(entityId: String) {
    session.update { it.copy(activeQrCodeEntityId = entityId) }
  }

  override fun closeEntityQrCode() {
    session.update { it.copy(activeQrCodeEntityId = null) }
  }

  override fun shareEntityPdf(entityId: String) = pdfExports.shareEntityPdf(entityId)

  override fun shareSubmissionPdf(submissionId: String) =
    pdfExports.shareSubmissionPdf(submissionId)

  override fun downloadEntityPdf(entityId: String) =
    downloadEntityPdf(entityId, ignoreOffline = false)

  /**
   * Like [downloadEntityPdf], but with [ignoreOffline] (the web console) the report lists every
   * submission and the receipt is recorded as if online.
   */
  fun downloadEntityPdf(entityId: String, ignoreOffline: Boolean) =
    pdfExports.downloadEntityPdf(entityId, ignoreOffline)

  override fun downloadSubmissionPdf(submissionId: String) =
    downloadSubmissionPdf(submissionId, ignoreOffline = false)

  /** Like [downloadSubmissionPdf], recording the receipt as if online with [ignoreOffline]. */
  fun downloadSubmissionPdf(submissionId: String, ignoreOffline: Boolean) =
    pdfExports.downloadSubmissionPdf(submissionId, ignoreOffline)

  override fun shareActivePdf(title: String) = pdfExports.shareActivePdf(title)

  override fun saveActivePdf() = pdfExports.saveActivePdf()

  override fun previewActivePdf() = pdfExports.previewActivePdf()

  override fun closeSharePdfSheet() = pdfExports.closeSharePdfSheet()

  override fun dismissPdfExportMessage() = pdfExports.dismissPdfExportMessage()
}
