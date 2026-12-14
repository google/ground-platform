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
package org.openforis.collectone.ui.media

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlin.math.roundToLong
import org.jetbrains.compose.resources.StringResource
import org.openforis.collectone.core.forms.media.MediaAttachment
import org.openforis.collectone.core.forms.media.MediaCaptureSpec
import org.openforis.collectone.ui.FormUiText
import org.openforis.collectone.ui.resources.Res
import org.openforis.collectone.ui.resources.forms_media_front_camera
import org.openforis.collectone.ui.resources.forms_media_live_unavailable_photo
import org.openforis.collectone.ui.resources.forms_media_max_pixels
import org.openforis.collectone.ui.resources.forms_media_unavailable_photo

/**
 * Error shown on a photo question when the host can't provide a photo, so collectors learn why
 * there is no action rather than seeing an empty card. [captureOnly] is whether the question is
 * restricted to live capture (the ODK `new` appearance).
 */
internal fun captureUnavailableMessage(captureOnly: Boolean): StringResource =
  if (captureOnly) {
    Res.string.forms_media_live_unavailable_photo
  } else {
    Res.string.forms_media_unavailable_photo
  }

/**
 * A question's capture constraints, shown joined with ` · ` on one line (e.g. `Max 1024 px · Front
 * camera`). The capture-only restriction isn't among them: it has its own chip in the header.
 */
internal fun describeMediaConstraints(spec: MediaCaptureSpec): List<FormUiText> = buildList {
  spec.maxPixels?.let { add(FormUiText.Resource(Res.string.forms_media_max_pixels, it)) }
  if (spec.preferFrontCamera) add(FormUiText.Resource(Res.string.forms_media_front_camera))
}

/** One-line summary of an attachment, e.g. `leaf_1.jpg · 1.2 MB · 1600×1200`. */
internal fun describeAttachment(attachment: MediaAttachment): String = buildList {
  add(attachment.fileName)
  add(formatByteSize(attachment.sizeBytes))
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
