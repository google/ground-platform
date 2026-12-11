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

import org.openforis.collectone.app.domain.model.SubmissionMediaEntry
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.core.forms.media.MediaCapture
import org.openforis.collectone.core.forms.media.MediaCaptureKind

/** Reference to a photo, video, or audio answer shown in history or a feature sheet. */
internal data class MediaFieldRef(
  val submissionId: String,
  val fileName: String,
  val mimeType: String,
  val sha256: String,
  val kind: MediaCaptureKind,
  val durationMillis: Long? = null,
) {
  val cacheKey: String
    get() = "$submissionId:$sha256:$fileName"
}

/**
 * Resolves [answerValue] of [submission] to a [MediaFieldRef] if it names a photo, video, or audio
 * attachment (matching [SubmissionPreviewItem.mediaAttachments] first, then falling back to the
 * file extension). Returns `null` for non-media answers.
 */
internal fun resolveSubmissionMediaField(
  submission: SubmissionPreviewItem,
  answerValue: String,
): MediaFieldRef? {
  val trimmed = answerValue.trim()
  if (trimmed.isEmpty()) return null
  val matched = submission.mediaAttachments.firstOrNull { it.fileName == trimmed }
  if (matched != null) return matched.toFieldRef(submission.id)
  return inferMediaFieldRef(submissionId = submission.id, rawValue = trimmed)
}

/**
 * Resolves an entity property [value] to a [MediaFieldRef] by searching [submissions] (newest
 * first) for a matching attachment, then falling back to a media filename/URL extension.
 */
internal fun resolveEntityMediaProperty(
  value: String,
  submissions: List<SubmissionPreviewItem>,
): MediaFieldRef? {
  val trimmed = value.trim()
  if (trimmed.isEmpty()) return null
  for (submission in submissions) {
    val matched = submission.mediaAttachments.firstOrNull { it.fileName == trimmed }
    if (matched != null) return matched.toFieldRef(submission.id)
  }
  val owningSubmissionId =
    submissions
      .firstOrNull { sub -> sub.fields.any { it.answerValue.trim() == trimmed } }
      ?.id
      .orEmpty()
  return inferMediaFieldRef(submissionId = owningSubmissionId, rawValue = trimmed)
}

private fun SubmissionMediaEntry.toFieldRef(submissionId: String): MediaFieldRef? {
  val effectiveMime = mimeType.ifBlank { MediaCapture.mimeTypeForFileName(fileName).orEmpty() }
  val kind = MediaCapture.kindForMediaType(effectiveMime)
  if (kind == MediaCaptureKind.FILE) return null
  return MediaFieldRef(
    submissionId = submissionId,
    fileName = fileName,
    mimeType = effectiveMime,
    sha256 = sha256,
    kind = kind,
    durationMillis = durationMillis,
  )
}

private fun inferMediaFieldRef(submissionId: String, rawValue: String): MediaFieldRef? {
  // Ignore multi-word text values; media filenames and URLs contain no whitespace.
  if (rawValue.any { it.isWhitespace() }) return null
  val pathPart = rawValue.substringBefore('?').substringBefore('#')
  val mime = MediaCapture.mimeTypeForFileName(pathPart) ?: return null
  val kind = MediaCapture.kindForMediaType(mime)
  if (kind == MediaCaptureKind.FILE) return null
  return MediaFieldRef(
    submissionId = submissionId,
    fileName = rawValue,
    mimeType = mime,
    sha256 = "",
    kind = kind,
  )
}
