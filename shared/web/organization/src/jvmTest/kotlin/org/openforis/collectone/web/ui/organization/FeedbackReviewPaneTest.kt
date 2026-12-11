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
package org.openforis.collectone.web.ui.organization

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import org.openforis.collectone.app.domain.model.DeviceDiagnostics
import org.openforis.collectone.app.domain.model.FeedbackCategory
import org.openforis.collectone.app.domain.model.FeedbackDraft
import org.openforis.collectone.app.domain.model.FeedbackPlatform
import org.openforis.collectone.app.domain.model.FeedbackPriority
import org.openforis.collectone.app.domain.model.FeedbackReportItem
import org.openforis.collectone.app.domain.model.FeedbackReviewStatus
import org.openforis.collectone.app.domain.model.FeedbackReviewUpdate
import org.openforis.collectone.app.domain.repository.FeedbackRepository
import org.openforis.collectone.web.ui.organization.feedback.FeedbackReviewPane
import org.openforis.collectone.web.ui.organization.feedback.GITHUB_ISSUES_NEW_URL
import org.openforis.collectone.web.ui.organization.feedback.percentEncodeQueryComponent

@OptIn(ExperimentalTestApi::class)
class FeedbackReviewPaneTest {

  private class FakeFeedbackRepository(initial: List<FeedbackReportItem>) : FeedbackRepository {
    val reports = initial.toMutableList()
    val savedUpdates = mutableListOf<Pair<String, FeedbackReviewUpdate>>()

    override suspend fun submit(draft: FeedbackDraft): String = "new-id"

    override suspend fun listReports(
      submittedAfterEpochMillis: Long?,
      submittedBeforeEpochMillis: Long?,
    ): Result<List<FeedbackReportItem>> = Result.success(reports.toList())

    override suspend fun updateReview(
      feedbackId: String,
      update: FeedbackReviewUpdate,
    ): Result<FeedbackReportItem> {
      savedUpdates += feedbackId to update
      val index = reports.indexOfFirst { it.feedbackId == feedbackId }
      val updated =
        reports[index].copy(
          reviewStatus = update.reviewStatus,
          priority = update.priority,
          adminNotes = update.adminNotes,
        )
      reports[index] = updated
      return Result.success(updated)
    }
  }

  private val fixedClock =
    object : Clock {
      override fun now(): Instant = Instant.fromEpochMilliseconds(1_765_411_200_000L) // 2025-12-11
    }

  private val recentReport =
    FeedbackReportItem(
      feedbackId = "fb-recent",
      category = FeedbackCategory.BUG,
      description = "Survey export button does not respond",
      uiElementId = "web.dashboard.export_button",
      diagnostics =
        DeviceDiagnostics(
          deviceName = "Linux",
          osVersion = "Chrome 130",
          appVersion = "1.4.0",
          platform = FeedbackPlatform.WEB,
          buildNumber = "a1b2c3d",
        ),
      submittedAtEpochMillis = 1_765_324_800_000L, // 2025-12-10
      reporterName = "Sam Reporter",
      reporterEmail = "sam@example.org",
      screenshotDownloadUrl = "https://storage.example/secret-screenshot.png",
    )

  private val oldReport =
    FeedbackReportItem(
      feedbackId = "fb-old",
      category = FeedbackCategory.IMPROVEMENT,
      description = "Add keyboard shortcut for zoom",
      uiElementId = "web.map.zoom_in",
      diagnostics = DeviceDiagnostics("macOS", "Safari", "1.3.0"),
      submittedAtEpochMillis = 1_762_000_000_000L, // > 30 days earlier
      anonymous = true,
    )

  @Test
  fun reviewFlow_filtersByDate_savesTriage_andExportsSanitizedGitHubIssue() = runComposeUiTest {
    val repo = FakeFeedbackRepository(listOf(recentReport, oldReport))
    val openedUrls = mutableListOf<String>()

    setContent {
      MaterialTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          FeedbackReviewPane(
            feedbackRepository = repo,
            onOpenUri = { openedUrls += it },
            clock = fixedClock,
          )
        }
      }
    }

    // Both reports are shown initially, including platform and app version with build.
    onNodeWithText("Survey export button does not respond").assertIsDisplayed()
    onNodeWithText("Platform: Web", substring = true).assertIsDisplayed()
    onNodeWithText("App: 1.4.0 (a1b2c3d)", substring = true).assertIsDisplayed()
    onNodeWithText("Add keyboard shortcut for zoom").assertIsDisplayed()

    // Filter to Last 7 days hides the old report.
    onNodeWithText("Last 7 days").performClick()
    onNodeWithText("Survey export button does not respond").assertIsDisplayed()
    onNodeWithText("Add keyboard shortcut for zoom").assertDoesNotExist()

    // Accept the report, set priority P1, add notes, and save.
    onNodeWithText("Accepted").performClick()
    onNodeWithText("P1").performClick()
    onNodeWithText("Admin notes").performTextInput("Confirmed on Chrome")
    onNodeWithText("Save review").performClick()

    assertEquals(1, repo.savedUpdates.size)
    val (savedId, update) = repo.savedUpdates.single()
    assertEquals("fb-recent", savedId)
    assertEquals(FeedbackReviewStatus.ACCEPTED, update.reviewStatus)
    assertEquals(FeedbackPriority.P1, update.priority)
    assertEquals("Confirmed on Chrome", update.adminNotes)

    // Export to GitHub issue omits screenshot, email, and username and adds labels.
    onNodeWithText("Export to GitHub issue").performClick()
    assertEquals(1, openedUrls.size)
    val url = openedUrls.single()
    assertTrue(url.startsWith("$GITHUB_ISSUES_NEW_URL?"))
    assertTrue(url.contains(percentEncodeQueryComponent("collect-one,user feedback")))
    assertTrue(url.contains(percentEncodeQueryComponent("[P1][Bug]")))
    assertFalse(url.contains("sam@example.org", ignoreCase = true))
    assertFalse(url.contains("Sam", ignoreCase = true))
    assertFalse(url.contains("secret-screenshot", ignoreCase = true))
  }
}
