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
package org.openforis.collectone.web.ui.organization.feedback

import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.openforis.collectone.app.domain.model.FeedbackCategory
import org.openforis.collectone.app.domain.model.FeedbackPriority
import org.openforis.collectone.app.domain.model.FeedbackReportItem

internal const val GITHUB_ISSUES_NEW_URL = "https://github.com/google/ground-platform/issues/new"
internal val GITHUB_FEEDBACK_LABELS = listOf("collect-one", "user feedback")

private const val MAX_TITLE_SUMMARY_LENGTH = 80
private const val REDACTED_PLACEHOLDER = "[redacted]"
private const val MILLIS_PER_DAY = 86_400_000L

private val EMAIL_REGEX = Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}""")
private val GCS_URI_REGEX = Regex("""gs://\S+""", RegexOption.IGNORE_CASE)

/**
 * Builds a pre-filled GitHub New Issue URL for an accepted [report].
 *
 * Strictly omits screenshots, reporter email, reporter username, reviewer email, and any other
 * potential PII (also redacting email addresses or reporter identifiers if they appear inside the
 * free-text description or admin notes).
 */
internal fun buildGitHubFeedbackIssueUrl(
  report: FeedbackReportItem,
  priority: FeedbackPriority? = report.priority,
  adminNotes: String = report.adminNotes,
): String {
  val sanitizedDescription =
    sanitizeFeedbackTextForGitHub(
      text = report.description,
      reporterEmail = report.reporterEmail,
      reporterName = report.reporterName,
      reviewedByEmail = report.reviewedByEmail,
      screenshotUrl = report.screenshotDownloadUrl,
    )
  val sanitizedNotes =
    sanitizeFeedbackTextForGitHub(
      text = adminNotes,
      reporterEmail = report.reporterEmail,
      reporterName = report.reporterName,
      reviewedByEmail = report.reviewedByEmail,
      screenshotUrl = report.screenshotDownloadUrl,
    )
  val title = buildGitHubIssueTitle(report.category, priority, sanitizedDescription)
  val body = buildGitHubIssueBody(report, priority, sanitizedDescription, sanitizedNotes)
  val labels = GITHUB_FEEDBACK_LABELS.joinToString(",")
  return buildString {
    append(GITHUB_ISSUES_NEW_URL)
    append("?title=")
    append(percentEncodeQueryComponent(title))
    append("&body=")
    append(percentEncodeQueryComponent(body))
    append("&labels=")
    append(percentEncodeQueryComponent(labels))
  }
}

internal fun buildGitHubIssueTitle(
  category: FeedbackCategory,
  priority: FeedbackPriority?,
  sanitizedDescription: String,
): String {
  val categoryTag =
    when (category) {
      FeedbackCategory.BUG -> "Bug"
      FeedbackCategory.IMPROVEMENT -> "Improvement"
    }
  val priorityPrefix = priority?.let { "[${it.name}]" }.orEmpty()
  val firstLine =
    sanitizedDescription
      .lineSequence()
      .map { it.trim() }
      .firstOrNull { it.isNotEmpty() }
      .orEmpty()
      .let { line ->
        if (line.length <= MAX_TITLE_SUMMARY_LENGTH) line
        else line.take(MAX_TITLE_SUMMARY_LENGTH - 1).trimEnd() + "…"
      }
  return "$priorityPrefix[$categoryTag] $firstLine".trim()
}

internal fun buildGitHubIssueBody(
  report: FeedbackReportItem,
  priority: FeedbackPriority?,
  sanitizedDescription: String,
  sanitizedNotes: String,
): String = buildString {
  appendLine("## User Feedback")
  appendLine()
  appendLine(sanitizedDescription.trim())
  appendLine()
  appendLine("## Details")
  appendLine(
    "- **Category**: " +
      when (report.category) {
        FeedbackCategory.BUG -> "Bug"
        FeedbackCategory.IMPROVEMENT -> "Improvement"
      }
  )
  if (priority != null) {
    appendLine("- **Priority**: ${priority.name}")
  }
  if (report.uiElementId.isNotBlank()) {
    appendLine("- **UI Element**: `${report.uiElementId.trim()}`")
  }
  if (report.submittedAtEpochMillis > 0L) {
    appendLine("- **Submitted**: ${formatUtcDate(report.submittedAtEpochMillis)}")
  }
  report.diagnostics.platform?.let {
    appendLine("- **Platform**: ${it.displayName}")
  }
  if (report.diagnostics.appVersion.isNotBlank()) {
    appendLine("- **App Version**: ${report.diagnostics.appVersion.trim()}")
  }
  if (report.diagnostics.buildNumber.isNotBlank()) {
    appendLine("- **Build**: ${report.diagnostics.buildNumber.trim()}")
  }
  if (report.diagnostics.osVersion.isNotBlank()) {
    appendLine("- **OS**: ${report.diagnostics.osVersion.trim()}")
  }
  if (report.diagnostics.deviceName.isNotBlank()) {
    appendLine("- **Device**: ${report.diagnostics.deviceName.trim()}")
  }
  if (sanitizedNotes.isNotBlank()) {
    appendLine()
    appendLine("## Triage Notes")
    appendLine()
    appendLine(sanitizedNotes.trim())
  }
}
  .trimEnd()

/**
 * Redacts email addresses, screenshot URIs, and known reporter/reviewer identifiers from [text].
 */
internal fun sanitizeFeedbackTextForGitHub(
  text: String,
  reporterEmail: String = "",
  reporterName: String = "",
  reviewedByEmail: String = "",
  screenshotUrl: String = "",
): String {
  var result = text.trim()
  if (result.isEmpty()) return ""
  result = EMAIL_REGEX.replace(result, REDACTED_PLACEHOLDER)
  result = GCS_URI_REGEX.replace(result, REDACTED_PLACEHOLDER)
  val sensitiveValues =
    listOf(reporterEmail.trim(), reviewedByEmail.trim(), screenshotUrl.trim()) +
      listOfNotNull(reporterName.trim().takeIf { it.length >= 3 })
  for (value in sensitiveValues.filter { it.isNotEmpty() }.distinct()) {
    result = result.replace(value, REDACTED_PLACEHOLDER, ignoreCase = true)
  }
  return result
}

internal fun formatUtcDate(epochMillis: Long): String {
  val dt = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(TimeZone.UTC)
  return "${dt.year.toString().padStart(4, '0')}-" +
    "${(dt.month.ordinal + 1).toString().padStart(2, '0')}-" +
    dt.day.toString().padStart(2, '0')
}

internal fun formatUtcDateTime(epochMillis: Long): String {
  val dt = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(TimeZone.UTC)
  val date = formatUtcDate(epochMillis)
  val hour = dt.hour.toString().padStart(2, '0')
  val minute = dt.minute.toString().padStart(2, '0')
  return "$date $hour:$minute UTC"
}

internal fun isoDateToStartOfDayUtcMillis(iso: String): Long? =
  parseIsoLocalDate(iso)?.atStartOfDayIn(TimeZone.UTC)?.toEpochMilliseconds()

internal fun isoDateToEndOfDayUtcMillis(iso: String): Long? =
  isoDateToStartOfDayUtcMillis(iso)?.let { it + MILLIS_PER_DAY - 1L }

internal fun utcMillisToIsoDate(utcMillis: Long): String = formatUtcDate(utcMillis)

private fun parseIsoLocalDate(iso: String): LocalDate? {
  val trimmed = iso.trim()
  if (trimmed.isEmpty()) return null
  return runCatching { LocalDate.parse(trimmed) }.getOrNull()
}

internal fun percentEncodeQueryComponent(value: String): String {
  val bytes = value.encodeToByteArray()
  val sb = StringBuilder(bytes.size)
  for (b in bytes) {
    val c = b.toInt() and 0xFF
    val unreserved =
      (c in 'A'.code..'Z'.code) ||
        (c in 'a'.code..'z'.code) ||
        (c in '0'.code..'9'.code) ||
        c == '-'.code ||
        c == '_'.code ||
        c == '.'.code ||
        c == '~'.code
    if (unreserved) {
      sb.append(c.toChar())
    } else {
      sb.append('%')
      sb.append(HEX_DIGITS[(c ushr 4) and 0x0F])
      sb.append(HEX_DIGITS[c and 0x0F])
    }
  }
  return sb.toString()
}

private const val HEX_DIGITS = "0123456789ABCDEF"
