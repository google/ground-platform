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

private val log = Logger.withTag("PdfExport")

/** The JVM target backs unit tests only; PDFs are written to the temp directory. */
internal actual fun platformCanShareFiles(): Boolean = false

internal actual fun platformSavePdf(fileName: String, bytes: ByteArray) {
  val file = File(System.getProperty("java.io.tmpdir"), fileName)
  file.writeBytes(bytes)
  log.d { "Saved PDF to ${file.absolutePath}" }
}

internal actual fun platformPreviewPdf(fileName: String, bytes: ByteArray): Boolean {
  platformSavePdf(fileName, bytes)
  return true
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
