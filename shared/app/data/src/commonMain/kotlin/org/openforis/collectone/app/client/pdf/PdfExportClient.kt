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
package org.openforis.collectone.app.client.pdf

/** Outcome of handing a generated PDF to the platform. */
enum class PdfExportResult {
  /** The system share sheet completed (the user picked an app). */
  SHARED,

  /** The user dismissed the share sheet. */
  CANCELLED,

  /** The file was saved (downloaded) instead, e.g. because the platform can't share files. */
  SAVED,

  /** The platform reported an error. */
  FAILED,
}

/**
 * Delivers PDFs generated in `commonMain` ([org.openforis.collectone.app.client.pdf]) to the
 * platform: the system share sheet, a download, or the platform's viewer.
 *
 * This is **presentation / UI infrastructure** in the sense of
 * `docs/technical/client/architecture.md` ("Presentation / UI Infrastructure (For Foreground UI
 * Utilities)"): it produces no domain data, so it bypasses the data layer and is called straight
 * from `RecordSharingViewModel`, like the share sheet or an external-navigation intent. Generation
 * itself is shared; only delivery differs per platform (see [PlatformPdfExportClient]).
 */
interface PdfExportClient {
  /** True when the platform can hand files to other apps via the system share sheet. */
  val canShareFiles: Boolean

  /** Saves [bytes] as [fileName] (a browser download on the web). */
  fun save(fileName: String, bytes: ByteArray)

  /**
   * Opens [bytes] in the platform's PDF viewer: the device's PDF app on Android, Quick Look on iOS,
   * or a new tab on the web (which downloads the file instead when the browser blocks the tab).
   * Returns false when no viewer could be opened.
   */
  fun preview(fileName: String, bytes: ByteArray): Boolean

  /**
   * Opens the system share sheet for [bytes] named [fileName]; falls back to [save] where file
   * sharing isn't supported. [onResult] may be called asynchronously.
   */
  fun share(fileName: String, title: String, bytes: ByteArray, onResult: (PdfExportResult) -> Unit)
}

/**
 * The platform's [PdfExportClient]:
 * - **Web**: saves through a download link, previews in a new browser tab, and shares through the
 *   Web Share API (`navigator.share` with files), which opens the OS share sheet on Android, iOS,
 *   and other supporting browsers (`pdf-export-bridge.js`).
 * - **Android**: previews in the device's PDF viewer, through the [AndroidPdfViewer] the app
 *   installs; saving and sharing currently write to the cache directory.
 * - **iOS**: previews in Quick Look (`QLPreviewController`); saving writes to the temporary
 *   directory.
 * - **JVM** (unit tests): writes to the temp directory.
 */
class PlatformPdfExportClient : PdfExportClient {
  override val canShareFiles: Boolean
    get() = platformCanShareFiles()

  override fun save(fileName: String, bytes: ByteArray) = platformSavePdf(fileName, bytes)

  override fun preview(fileName: String, bytes: ByteArray): Boolean =
    platformPreviewPdf(fileName, bytes)

  override fun share(
    fileName: String,
    title: String,
    bytes: ByteArray,
    onResult: (PdfExportResult) -> Unit,
  ) = platformSharePdf(fileName, title, bytes, onResult)
}

internal expect fun platformCanShareFiles(): Boolean

internal expect fun platformSavePdf(fileName: String, bytes: ByteArray)

internal expect fun platformPreviewPdf(fileName: String, bytes: ByteArray): Boolean

internal expect fun platformSharePdf(
  fileName: String,
  title: String,
  bytes: ByteArray,
  onResult: (PdfExportResult) -> Unit,
)
