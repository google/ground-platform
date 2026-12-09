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

import co.touchlab.kermit.Logger
import java.io.File
import java.io.IOException

private val log = Logger.withTag("PdfExport")

/**
 * Opens a PDF file in the device's PDF viewer. The Android app installs its implementation at
 * startup ([installed]), since handing a file to another app needs the app's `FileProvider`.
 */
fun interface AndroidPdfViewer {
  /** Opens [file] (inside [reportsDirectory]) in a PDF viewer; false when the device has none. */
  fun open(file: File): Boolean

  /** Directory backing the app's reports `FileProvider` `<cache-path>`. */
  fun reportsDirectory(): File = Companion.reportsDirectory()

  companion object {
    /** The viewer in use, or `null` before the app installed one. */
    @Volatile var installed: AndroidPdfViewer? = null

    /** Name of the cache subdirectory that holds the PDFs handed to viewers. */
    const val REPORTS_DIRECTORY_NAME = "pdf_reports"

    /** The directory of the PDFs handed to viewers, which the app's `FileProvider` shares. */
    fun reportsDirectory(): File =
      File(System.getProperty("java.io.tmpdir"), REPORTS_DIRECTORY_NAME).apply { mkdirs() }
  }
}

/** Writes exported PDFs to the Android application cache/temp directory. */
internal actual fun platformCanShareFiles(): Boolean = false

internal actual fun platformSavePdf(fileName: String, bytes: ByteArray) {
  val file = File(System.getProperty("java.io.tmpdir"), fileName)
  file.writeBytes(bytes)
  log.d { "Saved PDF to ${file.absolutePath}" }
}

internal actual fun platformPreviewPdf(fileName: String, bytes: ByteArray): Boolean {
  val viewer = AndroidPdfViewer.installed
  if (viewer == null) {
    log.w { "No PDF viewer installed; cannot open $fileName" }
    return false
  }
  return try {
    val file = File(viewer.reportsDirectory(), fileName)
    file.writeBytes(bytes)
    viewer.open(file)
  } catch (e: IOException) {
    log.e(e) { "Couldn't write $fileName" }
    false
  }
}

internal actual fun platformSharePdf(
  fileName: String,
  title: String,
  bytes: ByteArray,
  onResult: (PdfExportResult) -> Unit,
) {
  platformSavePdf(fileName, bytes)
  onResult(PdfExportResult.SAVED)
}
