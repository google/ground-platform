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
package org.openforis.collectone.app.domain.model

/** Classification chosen by the user in the in-app feedback bottom sheet. */
enum class FeedbackCategory {
  BUG,
  IMPROVEMENT,
}

/** Device and build diagnostics shown in the feedback bottom sheet and sent with the report. */
data class DeviceDiagnostics(
  val deviceName: String,
  val osVersion: String,
  val appVersion: String,
)

/** Compressed screenshot captured immediately before opening the feedback bottom sheet. */
data class CapturedScreenshot(
  val bytes: ByteArray,
  val mimeType: String = "image/jpeg",
  val widthPx: Int? = null,
  val heightPx: Int? = null,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is CapturedScreenshot) return false
    return mimeType == other.mimeType &&
      widthPx == other.widthPx &&
      heightPx == other.heightPx &&
      bytes.contentEquals(other.bytes)
  }

  override fun hashCode(): Int {
    var result = bytes.contentHashCode()
    result = 31 * result + mimeType.hashCode()
    result = 31 * result + (widthPx ?: 0)
    result = 31 * result + (heightPx ?: 0)
    return result
  }
}

/** User-authored feedback ready to be queued into the offline mutation outbox. */
data class FeedbackDraft(
  val category: FeedbackCategory,
  val description: String,
  val uiElementId: String,
  val diagnostics: DeviceDiagnostics,
  val screenshot: CapturedScreenshot? = null,
  val anonymous: Boolean = false,
)
