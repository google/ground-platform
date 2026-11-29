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
package org.openforis.collectone.v2.app.client.pdf

import kotlin.time.Clock
import org.openforis.collectone.v2.app.domain.exporter.RecordReport
import org.openforis.collectone.v2.app.domain.exporter.RecordReportExporter
import org.openforis.collectone.v2.app.domain.exporter.ReportShareOutcome
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.MeasurementUnitSystem
import org.openforis.collectone.v2.app.domain.model.SubmissionPreviewItem

/**
 * The [RecordReportExporter] that writes reports as PDF files ([RecordPdfReports]), stamped with
 * [clock]'s time, and delivers them through the platform's [client].
 */
class RecordPdfReportExporter(
  private val client: PdfExportClient,
  private val clock: Clock = Clock.System,
) : RecordReportExporter {
  override val canShareFiles: Boolean
    get() = client.canShareFiles

  override suspend fun entityReport(
    entity: GeospatialEntityItem,
    surveyTitle: String,
    unitSystem: MeasurementUnitSystem,
    relatedLabelFor: (String) -> String?,
  ): RecordReport =
    RecordPdfReports.entityReport(
        entity = entity,
        surveyTitle = surveyTitle,
        geometry = entity.geometry,
        unitSystem = unitSystem,
        generatedAt = clock.now(),
        relatedLabelFor = relatedLabelFor,
      )
      .toRecordReport()

  override suspend fun submissionReport(
    submission: SubmissionPreviewItem,
    surveyTitle: String,
    entity: GeospatialEntityItem?,
  ): RecordReport =
    RecordPdfReports.submissionReport(
        submission = submission,
        surveyTitle = surveyTitle,
        entity = entity,
        generatedAt = clock.now(),
      )
      .toRecordReport()

  override fun save(report: RecordReport) = client.save(report.fileName, report.bytes)

  override fun preview(report: RecordReport) = client.preview(report.fileName, report.bytes)

  override fun share(
    report: RecordReport,
    title: String,
    onOutcome: (ReportShareOutcome) -> Unit,
  ) = client.share(report.fileName, title, report.bytes) { onOutcome(it.toShareOutcome()) }
}

private fun GeneratedPdf.toRecordReport(): RecordReport =
  RecordReport(fileName = fileName, bytes = bytes, pageCount = pageCount)

private fun PdfExportResult.toShareOutcome(): ReportShareOutcome =
  when (this) {
    PdfExportResult.SHARED -> ReportShareOutcome.SHARED
    PdfExportResult.SAVED -> ReportShareOutcome.SAVED
    PdfExportResult.CANCELLED -> ReportShareOutcome.CANCELLED
    PdfExportResult.FAILED -> ReportShareOutcome.FAILED
  }
