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

/** Client platform from which a user feedback report was submitted. */
enum class FeedbackPlatform(val displayName: String) {
  WEB("Web"),
  MOBILE_WEB("Mobile web"),
  IOS("iOS"),
  ANDROID("Android"),
}

/**
 * Resolves the build identifier attached to feedback diagnostics:
 * - For [AppEnvironment.DEV] and [AppEnvironment.STAGING] builds, prefers the git [commitHash]
 *   (falling back to [buildNumber] if no commit hash is embedded).
 * - For [AppEnvironment.PROD] builds, prefers [buildNumber] (falling back to [commitHash] if
 *   blank).
 */
fun resolveFeedbackBuildIdentifier(
  environment: AppEnvironment,
  buildNumber: String = AppBuildConfig.APP_BUILD_NUMBER,
  commitHash: String = AppBuildConfig.APP_COMMIT_HASH,
): String {
  val trimmedBuild = buildNumber.trim()
  val trimmedCommit = commitHash.trim()
  return if (environment.isNonProduction) {
    trimmedCommit.ifEmpty { trimmedBuild }
  } else {
    trimmedBuild.ifEmpty { trimmedCommit }
  }
}

/** Device and build diagnostics shown in the feedback bottom sheet and sent with the report. */
data class DeviceDiagnostics(
  val deviceName: String,
  val osVersion: String,
  val appVersion: String,
  val platform: FeedbackPlatform? = null,
  val buildNumber: String = "",
) {
  /** Formats [appVersion] with [buildNumber] appended in parentheses when both are non-blank. */
  fun formattedAppVersion(): String {
    val version = appVersion.trim()
    val build = buildNumber.trim()
    return when {
      version.isNotEmpty() && build.isNotEmpty() -> "$version ($build)"
      version.isNotEmpty() -> version
      build.isNotEmpty() -> build
      else -> ""
    }
  }
}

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

/** Triage decision recorded by a platform administrator while reviewing user feedback. */
enum class FeedbackReviewStatus {
  PENDING,
  ACCEPTED,
  REJECTED,
}

/** Priority assigned by a platform administrator to an accepted feedback report. */
enum class FeedbackPriority {
  P0,
  P1,
  P2,
}

/** Persisted user feedback report returned to platform administrators for review. */
data class FeedbackReportItem(
  val feedbackId: String,
  val category: FeedbackCategory,
  val description: String,
  val uiElementId: String,
  val diagnostics: DeviceDiagnostics,
  val submittedAtEpochMillis: Long,
  val anonymous: Boolean = false,
  val reporterName: String = "",
  val reporterEmail: String = "",
  val screenshotDownloadUrl: String = "",
  val reviewStatus: FeedbackReviewStatus = FeedbackReviewStatus.PENDING,
  val priority: FeedbackPriority? = null,
  val adminNotes: String = "",
  val reviewedByEmail: String = "",
  val reviewedAtEpochMillis: Long? = null,
)

/** Admin triage update for an existing [FeedbackReportItem]. */
data class FeedbackReviewUpdate(
  val reviewStatus: FeedbackReviewStatus,
  val priority: FeedbackPriority? = null,
  val adminNotes: String = "",
)
