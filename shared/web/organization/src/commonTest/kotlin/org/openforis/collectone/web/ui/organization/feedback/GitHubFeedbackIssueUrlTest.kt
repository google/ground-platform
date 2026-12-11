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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.DeviceDiagnostics
import org.openforis.collectone.app.domain.model.FeedbackCategory
import org.openforis.collectone.app.domain.model.FeedbackPlatform
import org.openforis.collectone.app.domain.model.FeedbackPriority
import org.openforis.collectone.app.domain.model.FeedbackReportItem
import org.openforis.collectone.app.domain.model.FeedbackReviewStatus

class GitHubFeedbackIssueUrlTest {

  private val sampleReport =
    FeedbackReportItem(
      feedbackId = "00000000-0000-0000-0000-000000000001",
      category = FeedbackCategory.BUG,
      description =
        "Map layer toggle fails when offline. Contact jane.doe@example.org or Jane Doe for details.",
      uiElementId = "web.dashboard.layers_button",
      diagnostics =
        DeviceDiagnostics(
          deviceName = "Linux x86_64",
          osVersion = "Chrome 130",
          appVersion = "1.4.0",
          platform = FeedbackPlatform.WEB,
          buildNumber = "a1b2c3d",
        ),
      submittedAtEpochMillis = 1_765_411_200_000L, // 2025-12-11T00:00:00Z
      anonymous = false,
      reporterName = "Jane Doe",
      reporterEmail = "jane.doe@example.org",
      screenshotDownloadUrl =
        "https://storage.googleapis.com/bucket/feedback/secret-shot.png?sig=1",
      reviewStatus = FeedbackReviewStatus.ACCEPTED,
      priority = FeedbackPriority.P1,
      adminNotes = "Reproduced by admin@example.org using gs://bucket/feedback/abc123",
      reviewedByEmail = "admin@example.org",
    )

  @Test
  fun buildGitHubFeedbackIssueUrl_setsLabelsAndPriorityAndExcludesAllPii() {
    val url = buildGitHubFeedbackIssueUrl(sampleReport)

    assertTrue(url.startsWith("$GITHUB_ISSUES_NEW_URL?"), "Expected GitHub new issue URL: $url")
    assertTrue(
      url.contains("labels=${percentEncodeQueryComponent("collect-one,user feedback")}"),
      "Expected collect-one and user feedback labels in URL: $url",
    )
    assertTrue(
      url.contains(percentEncodeQueryComponent("[P1][Bug]")),
      "Expected priority and category tag in title: $url",
    )
    assertTrue(
      url.contains(percentEncodeQueryComponent("web.dashboard.layers_button")),
      "Expected UI element ID in body: $url",
    )
    assertTrue(
      url.contains(percentEncodeQueryComponent("2025-12-11")),
      "Expected submission date in body: $url",
    )
    assertTrue(
      url.contains(percentEncodeQueryComponent("- **Platform**: Web")),
      "Expected platform in body: $url",
    )
    assertTrue(
      url.contains(percentEncodeQueryComponent("- **App Version**: 1.4.0")),
      "Expected app version in body: $url",
    )
    assertTrue(
      url.contains(percentEncodeQueryComponent("- **Build**: a1b2c3d")),
      "Expected build number in body: $url",
    )

    // Strictly no PII or screenshot URL anywhere in the generated URL.
    assertFalse(url.contains("jane.doe", ignoreCase = true))
    assertFalse(url.contains("Jane%20Doe", ignoreCase = true))
    assertFalse(url.contains("admin%40example.org", ignoreCase = true))
    assertFalse(url.contains("secret-shot", ignoreCase = true))
    assertFalse(url.contains("storage.googleapis.com", ignoreCase = true))
    assertFalse(url.contains("gs%3A%2F%2F", ignoreCase = true))
  }

  @Test
  fun filterReportsByDate_filtersInclusivelyByIsoDayBounds() {
    val dec1 = sampleReport.copy(feedbackId = "dec-1", submittedAtEpochMillis = 1_764_547_200_000L)
    val dec5 = sampleReport.copy(feedbackId = "dec-5", submittedAtEpochMillis = 1_764_936_000_000L)
    val dec11 =
      sampleReport.copy(feedbackId = "dec-11", submittedAtEpochMillis = 1_765_411_200_000L)
    val all = listOf(dec11, dec5, dec1)

    assertEquals(
      listOf("dec-11", "dec-5", "dec-1"),
      filterReportsByDate(all, "", "").map { it.feedbackId },
    )
    assertEquals(
      listOf("dec-5"),
      filterReportsByDate(all, "2025-12-02", "2025-12-10").map { it.feedbackId },
    )
    assertEquals(
      listOf("dec-11", "dec-5"),
      filterReportsByDate(all, "2025-12-05", "").map { it.feedbackId },
    )
    assertEquals(listOf("dec-1"), filterReportsByDate(all, "", "2025-12-01").map { it.feedbackId })
  }
}
