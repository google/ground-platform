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

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.forms.media.MediaAttachment
import org.openforis.collectone.v2.core.forms.media.MediaCaptureKind
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.resources.Res
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_attached_with_duration
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_audio_attached
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_captured_photo_description
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_file_attached
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_photo_attached
import org.openforis.collectone.v2.core.forms.ui.resources.forms_media_video_attached

@OptIn(ExperimentalResourceApi::class)
@Composable
internal fun MediaAttachmentPreview(attachment: MediaAttachment) {
  val colors = MaterialTheme.colorScheme
  val bitmap: ImageBitmap? =
    remember(attachment) {
      if (attachment.kind != MediaCaptureKind.PHOTO) {
        null
      } else {
        runCatching { attachment.toByteArray().decodeToImageBitmap() }.getOrNull()
      }
    }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (bitmap != null) {
      Image(
        bitmap = bitmap,
        contentDescription =
          stringResource(Res.string.forms_media_captured_photo_description, attachment.fileName),
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxWidth().height(200.dp).clip(MaterialTheme.shapes.medium),
      )
    } else {
      Surface(
        shape = MaterialTheme.shapes.medium,
        color = colors.secondaryContainer,
        contentColor = colors.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = mediaKindIcon(attachment.kind),
            contentDescription = null,
            tint = colors.onSecondaryContainer,
            modifier = Modifier.size(28.dp),
          )
          val attachedLabel =
            stringResource(
              when (attachment.kind) {
                MediaCaptureKind.PHOTO -> Res.string.forms_media_photo_attached
                MediaCaptureKind.VIDEO -> Res.string.forms_media_video_attached
                MediaCaptureKind.AUDIO -> Res.string.forms_media_audio_attached
                MediaCaptureKind.FILE -> Res.string.forms_media_file_attached
              }
            )
          Text(
            text =
              attachment.durationMillis?.let {
                stringResource(
                  Res.string.forms_media_attached_with_duration,
                  attachedLabel,
                  formatMediaDuration(it),
                )
              } ?: attachedLabel,
            style =
              MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
                color = colors.onSecondaryContainer,
              ),
          )
        }
      }
    }
    Text(
      text = describeAttachment(attachment),
      style = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant),
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
