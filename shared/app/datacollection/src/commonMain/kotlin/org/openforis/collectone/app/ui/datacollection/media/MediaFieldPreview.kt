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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.openforis.collectone.app.ui.common.LocalSubmissionMediaCache
import org.openforis.collectone.app.ui.common.LocalSubmissionMediaLoader
import org.openforis.collectone.ui.controls.IconButton
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.clickable
import org.openforis.collectone.ui.media.decodeOrientedBitmapPainter

/** Renders a photo thumbnail, with click-to-view in a lightbox. */
@Composable
internal fun MediaFieldPreview(ref: MediaFieldRef, modifier: Modifier = Modifier) {
  val loader = LocalSubmissionMediaLoader.current
  val cache = LocalSubmissionMediaCache.current
  var source by
    remember(ref.cacheKey, loader, cache) { mutableStateOf(cache.getSource(ref.cacheKey)) }
  var painter by
    remember(ref.cacheKey, loader, cache) { mutableStateOf(cache.getPainter(ref.cacheKey)) }
  var showPhotoLightbox by remember(ref.cacheKey) { mutableStateOf(false) }

  LaunchedEffect(ref.cacheKey, loader, cache) {
    val resolved =
      source
        ?: loader.resolve(ref.submissionId, ref.fileName, ref.mimeType, ref.sha256)?.also {
          cache.putSource(ref.cacheKey, it)
          source = it
        }
    if (resolved != null && painter == null) {
      val bytes = resolved.localBytes ?: resolved.downloadUrl?.let { url -> loader.fetchBytes(url) }
      val decoded = bytes?.let(::decodeOrientedBitmapPainter)
      if (decoded != null) {
        cache.putPainter(ref.cacheKey, decoded)
        painter = decoded
      }
    }
  }

  PhotoThumbnailCard(
    ref = ref,
    painter = painter,
    onClick = { if (painter != null) showPhotoLightbox = true },
    modifier = modifier,
  )

  val activePainter = painter
  if (showPhotoLightbox && activePainter != null) {
    PhotoLightboxDialog(
      fileName = ref.fileName,
      painter = activePainter,
      onDismiss = { showPhotoLightbox = false },
    )
  }
}

@Composable
private fun PhotoThumbnailCard(
  ref: MediaFieldRef,
  painter: Painter?,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Surface(
      shape = MaterialTheme.shapes.small,
      color = colors.surfaceContainerHigh,
      border = BorderStroke(1.dp, colors.outlineVariant),
      modifier =
        Modifier.width(THUMBNAIL_WIDTH_DP.dp)
          .height(THUMBNAIL_HEIGHT_DP.dp)
          .clip(MaterialTheme.shapes.small)
          .clickable(onClick = onClick)
          .testTag(MEDIA_PHOTO_THUMBNAIL_TAG),
    ) {
      if (painter != null) {
        Image(
          painter = painter,
          contentDescription = ref.fileName,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      } else {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Outlined.PhotoCamera,
            contentDescription = ref.fileName,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(28.dp),
          )
        }
      }
    }
    MediaCaptionText(fileName = ref.fileName)
  }
}

@Composable
private fun MediaCaptionText(fileName: String) {
  Text(
    text = fileName.substringAfterLast('/'),
    style = MaterialTheme.typography.labelSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
  )
}

@Composable
private fun PhotoLightboxDialog(fileName: String, painter: Painter, onDismiss: () -> Unit) {
  val colors = MaterialTheme.colorScheme
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      color = colors.scrim.copy(alpha = LIGHTBOX_SCRIM_ALPHA),
      contentColor = colors.surface,
      modifier = Modifier.fillMaxSize().testTag(MEDIA_PHOTO_LIGHTBOX_TAG),
    ) {
      Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = fileName.substringAfterLast('/'),
            style = MaterialTheme.typography.titleSmall,
            color = colors.surface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          IconButton(onClick = onDismiss) {
            Icon(
              imageVector = Icons.Outlined.Close,
              contentDescription = "Close",
              tint = colors.surface,
            )
          }
        }
        Box(
          modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp),
          contentAlignment = Alignment.Center,
        ) {
          Image(
            painter = painter,
            contentDescription = fileName,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
          )
        }
      }
    }
  }
}

internal const val MEDIA_PHOTO_THUMBNAIL_TAG = "media-photo-thumbnail"
internal const val MEDIA_PHOTO_LIGHTBOX_TAG = "media-photo-lightbox"

private const val THUMBNAIL_WIDTH_DP = 148
private const val THUMBNAIL_HEIGHT_DP = 104
private const val LIGHTBOX_SCRIM_ALPHA = 0.92f
