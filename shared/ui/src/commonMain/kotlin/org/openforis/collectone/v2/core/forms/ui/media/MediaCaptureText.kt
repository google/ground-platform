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
package org.openforis.collectone.v2.core.forms.ui.media

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlin.math.roundToLong
import org.jetbrains.compose.resources.StringResource
import org.openforis.collectone.v2.core.forms.media.MediaAttachment
import org.openforis.collectone.v2.core.forms.media.MediaCaptureKind
import org.openforis.collectone.v2.core.forms.media.MediaCaptureSpec
import org.openforis.collectone.v2.core.forms.ui.FormUiText
import org.openforis.collectone.v2.core.forms.ui.resources.Res
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_capture_only
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_capture_or_upload
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_choose_file
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_front_camera
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_kind_audio
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_kind_file
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_kind_photo
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_kind_video
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_live_unavailable_audio
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_live_unavailable_file
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_live_unavailable_photo
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_live_unavailable_video
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_max_pixels
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_record_again
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_record_audio
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_record_video
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_replace_file
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_retake_photo
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_take_photo
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_unavailable_audio
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_unavailable_file
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_unavailable_photo
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_unavailable_video

internal fun mediaKindTitle(kind: MediaCaptureKind): StringResource =
  when (kind) {
    MediaCaptureKind.PHOTO -> Res.string.forms_media_kind_photo
    MediaCaptureKind.VIDEO -> Res.string.forms_media_kind_video
    MediaCaptureKind.AUDIO -> Res.string.forms_media_kind_audio
    MediaCaptureKind.FILE -> Res.string.forms_media_kind_file
  }

internal fun captureActionLabel(kind: MediaCaptureKind): StringResource =
  when (kind) {
    MediaCaptureKind.PHOTO -> Res.string.forms_media_take_photo
    MediaCaptureKind.VIDEO -> Res.string.forms_media_record_video
    MediaCaptureKind.AUDIO -> Res.string.forms_media_record_audio
    MediaCaptureKind.FILE -> Res.string.forms_media_choose_file
  }

internal fun retakeActionLabel(kind: MediaCaptureKind): StringResource =
  when (kind) {
    MediaCaptureKind.PHOTO -> Res.string.forms_media_retake_photo
    MediaCaptureKind.VIDEO -> Res.string.forms_media_record_again
    MediaCaptureKind.AUDIO -> Res.string.forms_media_record_again
    MediaCaptureKind.FILE -> Res.string.forms_media_replace_file
  }

/** Badge label for a media question's source mode (ODK `new` appearance ⇒ capture only). */
internal fun mediaSourceModeLabel(captureOnly: Boolean): StringResource =
  if (captureOnly) Res.string.forms_media_capture_only else Res.string.forms_media_capture_or_upload

/**
 * Error shown on a capture-only question when the host can't capture live media, so collectors
 * learn why there is no action rather than seeing an empty card.
 */
internal fun captureUnavailableMessage(
  kind: MediaCaptureKind,
  captureOnly: Boolean,
): StringResource =
  if (captureOnly) {
    when (kind) {
      MediaCaptureKind.PHOTO -> Res.string.forms_media_live_unavailable_photo
      MediaCaptureKind.VIDEO -> Res.string.forms_media_live_unavailable_video
      MediaCaptureKind.AUDIO -> Res.string.forms_media_live_unavailable_audio
      MediaCaptureKind.FILE -> Res.string.forms_media_live_unavailable_file
    }
  } else {
    when (kind) {
      MediaCaptureKind.PHOTO -> Res.string.forms_media_unavailable_photo
      MediaCaptureKind.VIDEO -> Res.string.forms_media_unavailable_video
      MediaCaptureKind.AUDIO -> Res.string.forms_media_unavailable_audio
      MediaCaptureKind.FILE -> Res.string.forms_media_unavailable_file
    }
  }

/**
 * A question's capture constraints, shown joined with ` · ` on one line (e.g. `Max 1024 px ·
 * Capture only`).
 */
internal fun describeMediaConstraints(spec: MediaCaptureSpec): List<FormUiText> = buildList {
  spec.maxPixels?.let { add(FormUiText.Resource(Res.string.forms_media_max_pixels, it)) }
  if (spec.requireNewCapture) add(FormUiText.Resource(Res.string.forms_media_capture_only))
  if (spec.preferFrontCamera) add(FormUiText.Resource(Res.string.forms_media_front_camera))
}

/** One-line summary of an attachment, e.g. `leaf_1.jpg · 1.2 MB · 1600×1200`. */
internal fun describeAttachment(attachment: MediaAttachment): String = buildList {
  add(attachment.fileName)
  add(formatByteSize(attachment.sizeBytes))
  attachment.durationMillis?.let { add(formatMediaDuration(it)) }
  val w = attachment.widthPx
  val h = attachment.heightPx
  if (w != null && h != null) add("$w×$h")
}
  .joinToString(" · ")

/** Formats a byte count as `B`, `KB`, or `MB` with one decimal place. */
internal fun formatByteSize(bytes: Long): String {
  fun oneDecimal(value: Double): String {
    val tenths = (value * 10).roundToLong()
    return "${tenths / 10}.${tenths % 10}"
  }
  return when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024L * 1024 -> "${oneDecimal(bytes / 1024.0)} KB"
    else -> "${oneDecimal(bytes / (1024.0 * 1024.0))} MB"
  }
}

/** Formats a duration as `m:ss` (or `h:mm:ss` past an hour). */
internal fun formatMediaDuration(millis: Long): String {
  val totalSeconds = (millis.coerceAtLeast(0) + 500) / 1000
  val hours = totalSeconds / 3600
  val minutes = (totalSeconds % 3600) / 60
  val seconds = (totalSeconds % 60).toString().padStart(2, '0')
  return if (hours > 0) "$hours:${minutes.toString().padStart(2, '0')}:$seconds"
  else "$minutes:$seconds"
}
