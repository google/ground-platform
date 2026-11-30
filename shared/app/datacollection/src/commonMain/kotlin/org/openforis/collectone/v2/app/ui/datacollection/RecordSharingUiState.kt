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

import org.openforis.collectone.v2.app.domain.exporter.RecordReport
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.ImpactCoverage
import org.openforis.collectone.v2.app.resources.Res
import org.openforis.collectone.v2.app.resources.domain_pdf_summary
import org.openforis.collectone.v2.app.ui.text.UiText
import org.openforis.collectone.v2.app.ui.text.toUiText

/**
 * The GeoID QR code and PDF export dialogs of records, observed from [RecordSharingViewModel] as an
 * immutable snapshot.
 */
data class RecordSharingUiState(
  /** Map feature whose GeoID QR code dialog is open, or `null`. */
  val activeQrCodeEntityId: String? = null,
  /**
   * The map feature [activeQrCodeEntityId] names, or `null` when no dialog is open or the active
   * survey has no such feature.
   */
  val activeQrCodeEntity: GeospatialEntityItem? = null,
  /** The open Share PDF sheet, or `null`. */
  val activeSharedPdfSheet: SharedPdfSheetState? = null,
  /** Short confirmation or error after a PDF action (e.g. `"Saved …pdf"`), or `null`. */
  val pdfExportMessage: UiText? = null,
  /** True when the platform can hand files to other apps via the system share sheet. */
  val canSharePdfFiles: Boolean = false,
)

/**
 * File size of the report for display, e.g. `"14 KB"`, written like the PDF layout's own
 * `GeneratedPdf.sizeLabel`.
 */
internal val RecordReport.sizeLabel: String
  get() =
    when {
      bytes.size < 1024 -> "${bytes.size} B"
      bytes.size < 1024 * 1024 -> "${(bytes.size + 512) / 1024} KB"
      else -> "${((bytes.size * 10L) / (1024 * 1024)) / 10.0} MB"
    }

/** Short summary of the report for display, e.g. `"2 pages • 14 KB"`. */
internal val RecordReport.summaryText: UiText
  get() = Res.plurals.domain_pdf_summary.toUiText(pageCount, pageCount, sizeLabel)

/** The survey and map feature coverage a generated PDF report is a receipt for. */
internal data class PdfReceipt(val surveyId: String, val coverage: ImpactCoverage)

/**
 * What [RecordSharingViewModel] holds between intents: the open GeoID QR code dialog, the Share PDF
 * sheet with its generated report, and the export message. None of it outlives the process.
 */
internal data class RecordSharingSession(
  /** Map feature whose GeoID QR code dialog is open, or `null`. */
  val activeQrCodeEntityId: String? = null,
  val activeSharedPdfSheet: SharedPdfSheetState? = null,
  /** The PDF generated for [activeSharedPdfSheet] (`null` when the sheet is closed). */
  val activePdf: RecordReport? = null,
  /** What [activePdf] is a receipt for, to record when it's shared or saved. */
  val activeReceipt: PdfReceipt? = null,
  val pdfExportMessage: UiText? = null,
)

/**
 * The screen state of record sharing, built from the active survey's map features [entities] and
 * the [session]. [canSharePdfFiles] is passed through unchanged.
 */
internal fun buildRecordSharingUiState(
  entities: List<GeospatialEntityItem>,
  session: RecordSharingSession,
  canSharePdfFiles: Boolean,
): RecordSharingUiState =
  RecordSharingUiState(
    activeQrCodeEntityId = session.activeQrCodeEntityId,
    activeQrCodeEntity =
      session.activeQrCodeEntityId?.let { id -> entities.firstOrNull { it.id == id } },
    activeSharedPdfSheet = session.activeSharedPdfSheet,
    pdfExportMessage = session.pdfExportMessage,
    canSharePdfFiles = canSharePdfFiles,
  )
