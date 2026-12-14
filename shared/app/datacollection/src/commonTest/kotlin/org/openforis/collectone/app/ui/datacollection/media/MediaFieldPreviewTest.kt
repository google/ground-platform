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
package org.openforis.collectone.app.ui.datacollection.media

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.openforis.collectone.app.domain.model.SubmissionFieldEntry
import org.openforis.collectone.app.domain.model.SubmissionMediaEntry
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem

class MediaFieldPreviewTest {

  private fun sampleSubmission(
    id: String = "sub-1",
    fields: List<SubmissionFieldEntry> = emptyList(),
    media: List<SubmissionMediaEntry> = emptyList(),
  ): SubmissionPreviewItem =
    SubmissionPreviewItem(
      id = id,
      formId = "form-1",
      formTitle = "Survey Form",
      formVersion = "v1",
      collectorName = "Collector",
      collectorEmail = "collector@example.org",
      fields = fields,
      mediaAttachments = media,
    )

  @Test
  fun resolveSubmissionMediaField_matchesRecordedMetadata() {
    val sub =
      sampleSubmission(
        media =
          listOf(
            SubmissionMediaEntry(
              fileName = "leaf_100.jpg",
              mimeType = "image/jpeg",
              sha256 = "a".repeat(64),
            ),
            SubmissionMediaEntry(
              fileName = "walk_200.mp4",
              mimeType = "video/mp4",
              sha256 = "b".repeat(64),
            ),
            SubmissionMediaEntry(
              fileName = "note_300.m4a",
              mimeType = "audio/mp4",
              sha256 = "c".repeat(64),
            ),
          )
      )

    val photo = assertNotNull(resolveSubmissionMediaField(sub, "leaf_100.jpg"))
    assertEquals("image/jpeg", photo.mimeType)
    assertEquals("a".repeat(64), photo.sha256)

    // Only photos are previewed; other attachments show as their file name.
    assertNull(resolveSubmissionMediaField(sub, "walk_200.mp4"))
    assertNull(resolveSubmissionMediaField(sub, "note_300.m4a"))

    assertNull(resolveSubmissionMediaField(sub, "Coffee Arabica"))
    assertNull(resolveSubmissionMediaField(sub, "42.5"))
  }

  @Test
  fun resolveSubmissionMediaField_answersOfRemovedQuestionTypes_showAsText() {
    // Submissions made while file, rank and range questions existed keep those answers.
    val sub =
      sampleSubmission(
        fields =
          listOf(
            SubmissionFieldEntry("report", "Report", "report_100.pdf"),
            SubmissionFieldEntry("priorities", "Priorities", "soil water"),
            SubmissionFieldEntry("cover", "Canopy cover", "75"),
          ),
        media =
          listOf(
            SubmissionMediaEntry(
              fileName = "report_100.pdf",
              mimeType = "application/pdf",
              sha256 = "e".repeat(64),
            )
          ),
      )

    for (field in sub.fields) {
      assertNull(resolveSubmissionMediaField(sub, field.answerValue), field.questionName)
    }
    // A file whose attachment metadata is gone is still only its name.
    assertNull(resolveSubmissionMediaField(sampleSubmission(), "report_100.pdf"))
  }

  @Test
  fun resolveEntityMediaProperty_findsAttachmentFromSubmissionsAndIgnoresPlainText() {
    val sub =
      sampleSubmission(
        id = "sub-42",
        fields = listOf(SubmissionFieldEntry("photo", "Photo", "plot_photo_1.jpg")),
        media =
          listOf(
            SubmissionMediaEntry(
              fileName = "plot_photo_1.jpg",
              mimeType = "image/jpeg",
              sha256 = "d".repeat(64),
            )
          ),
      )

    val resolved = assertNotNull(resolveEntityMediaProperty("plot_photo_1.jpg", listOf(sub)))
    assertEquals("sub-42", resolved.submissionId)
    assertEquals("d".repeat(64), resolved.sha256)

    val urlPhoto =
      assertNotNull(resolveEntityMediaProperty("https://example.org/img/tree.png", emptyList()))
    assertEquals("image/png", urlPhoto.mimeType)

    assertNull(resolveEntityMediaProperty("Verified in field", listOf(sub)))
    assertNull(resolveEntityMediaProperty("", listOf(sub)))
  }
}
