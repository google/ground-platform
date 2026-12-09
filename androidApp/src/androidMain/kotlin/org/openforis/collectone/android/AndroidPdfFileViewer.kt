/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.android

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import co.touchlab.kermit.Logger
import java.io.File
import org.openforis.collectone.app.client.pdf.AndroidPdfViewer

/**
 * [AndroidPdfViewer] that opens a PDF report in the device's PDF viewer: it hands the viewer a
 * read-only `content://` URI of the file through the app's reports `FileProvider`.
 */
class AndroidPdfFileViewer(context: Context) : AndroidPdfViewer {
  private val appContext = context.applicationContext

  override fun reportsDirectory(): File =
    File(appContext.cacheDir, AndroidPdfViewer.REPORTS_DIRECTORY_NAME).apply { mkdirs() }

  override fun open(file: File): Boolean {
    val uri =
      FileProvider.getUriForFile(appContext, appContext.packageName + AUTHORITY_SUFFIX, file)
    val intent =
      Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, PDF_MIME_TYPE)
        // Started from the application context, outside any activity's task.
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        .apply { clipData = ClipData.newRawUri(file.name, uri) }
    return try {
      appContext.startActivity(intent)
      true
    } catch (e: ActivityNotFoundException) {
      log.w(e) { "No app on this device can open a PDF" }
      false
    }
  }

  private companion object {
    /** Suffix of the `FileProvider` authority the app's manifest declares for reports. */
    const val AUTHORITY_SUFFIX = ".reports"
    const val PDF_MIME_TYPE = "application/pdf"
    val log = Logger.withTag("PdfViewer")
  }
}
