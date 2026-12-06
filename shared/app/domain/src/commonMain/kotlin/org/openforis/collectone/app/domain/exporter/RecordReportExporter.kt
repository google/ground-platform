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
package org.openforis.collectone.app.domain.exporter

import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.MeasurementUnitSystem
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem

/** A printable report of a map feature or a submission: a file ready to save, preview, or share. */
class RecordReport(val fileName: String, val bytes: ByteArray, val pageCount: Int)

/** Outcome of handing a [RecordReport] to the platform's share sheet. */
enum class ReportShareOutcome {
  /** The share sheet completed (the user picked an app). */
  SHARED,

  /** The file was saved instead, e.g. because the platform can't share files. */
  SAVED,

  /** The user dismissed the share sheet. */
  CANCELLED,

  /** The platform reported an error. */
  FAILED,
}

/**
 * Builds the printable reports of records and delivers them to the device: the port through which
 * data collection exports records without knowing the file format or the platform. Reports are
 * built on the device, so this works offline.
 */
interface RecordReportExporter {
  /** True when the platform can hand files to other apps through its share sheet. */
  val canShareFiles: Boolean

  /**
   * Report of the map feature or data table record [entity], with every submission it lists,
   * written in the language selected when called.
   *
   * @param relatedLabelFor label of the record a property value references (a foreign key), if any.
   */
  suspend fun entityReport(
    entity: GeospatialEntityItem,
    surveyTitle: String,
    unitSystem: MeasurementUnitSystem,
    relatedLabelFor: (String) -> String? = { null },
  ): RecordReport

  /** Report of [submission], recorded for [entity] if any, in the language selected when called. */
  suspend fun submissionReport(
    submission: SubmissionPreviewItem,
    surveyTitle: String,
    entity: GeospatialEntityItem?,
  ): RecordReport

  /** Saves [report] to the device (a browser download on the web). */
  fun save(report: RecordReport)

  /** Opens [report] in the platform's PDF viewer; false when no viewer could be opened. */
  fun preview(report: RecordReport): Boolean

  /**
   * Opens the share sheet for [report] under [title]; saves it instead where files can't be shared.
   * [onOutcome] may be called asynchronously.
   */
  fun share(report: RecordReport, title: String, onOutcome: (ReportShareOutcome) -> Unit)
}
