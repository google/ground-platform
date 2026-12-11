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
import org.openforis.collectone.core.forms.media.MediaCaptureKind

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
              durationMillis = 5_000L,
            ),
            SubmissionMediaEntry(
              fileName = "note_300.m4a",
              mimeType = "audio/mp4",
              sha256 = "c".repeat(64),
              durationMillis = 12_000L,
            ),
          )
      )

    val photo = assertNotNull(resolveSubmissionMediaField(sub, "leaf_100.jpg"))
    assertEquals(MediaCaptureKind.PHOTO, photo.kind)
    assertEquals("a".repeat(64), photo.sha256)

    val video = assertNotNull(resolveSubmissionMediaField(sub, "walk_200.mp4"))
    assertEquals(MediaCaptureKind.VIDEO, video.kind)
    assertEquals(5_000L, video.durationMillis)

    val audio = assertNotNull(resolveSubmissionMediaField(sub, "note_300.m4a"))
    assertEquals(MediaCaptureKind.AUDIO, audio.kind)
    assertEquals(12_000L, audio.durationMillis)

    assertNull(resolveSubmissionMediaField(sub, "Coffee Arabica"))
    assertNull(resolveSubmissionMediaField(sub, "42.5"))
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
    assertEquals(MediaCaptureKind.PHOTO, resolved.kind)
    assertEquals("d".repeat(64), resolved.sha256)

    val urlPhoto =
      assertNotNull(resolveEntityMediaProperty("https://example.org/img/tree.png", emptyList()))
    assertEquals(MediaCaptureKind.PHOTO, urlPhoto.kind)

    assertNull(resolveEntityMediaProperty("Verified in field", listOf(sub)))
    assertNull(resolveEntityMediaProperty("", listOf(sub)))
  }
}
