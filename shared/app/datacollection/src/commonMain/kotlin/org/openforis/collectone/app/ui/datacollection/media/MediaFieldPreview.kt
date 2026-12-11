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
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Videocam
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.openforis.collectone.app.domain.repository.ResolvedMediaSource
import org.openforis.collectone.app.ui.common.LocalSubmissionMediaCache
import org.openforis.collectone.app.ui.common.LocalSubmissionMediaLoader
import org.openforis.collectone.app.ui.common.extractVideoThumbnailBytes
import org.openforis.collectone.app.ui.common.playPlatformMedia
import org.openforis.collectone.core.forms.media.MediaCaptureKind
import org.openforis.collectone.ui.controls.IconButton
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.clickable
import org.openforis.collectone.ui.media.decodeOrientedBitmapPainter

/**
 * Renders a photo thumbnail, video thumbnail with play overlay, or audio card, with click-to-view
 * (lightbox for photos) or click-to-play (platform media player for video/audio).
 */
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
      val decoded = loadPreviewPainter(ref.kind, resolved, loader)
      if (decoded != null) {
        cache.putPainter(ref.cacheKey, decoded)
        painter = decoded
      }
    }
  }

  when (ref.kind) {
    MediaCaptureKind.PHOTO ->
      PhotoThumbnailCard(
        ref = ref,
        painter = painter,
        onClick = { if (painter != null) showPhotoLightbox = true },
        modifier = modifier,
      )
    MediaCaptureKind.VIDEO ->
      VideoThumbnailCard(
        ref = ref,
        painter = painter,
        onClick = { source?.let(::playPlatformMedia) },
        modifier = modifier,
      )
    MediaCaptureKind.AUDIO ->
      AudioPlaceholderCard(
        ref = ref,
        onClick = { source?.let(::playPlatformMedia) },
        modifier = modifier,
      )
    MediaCaptureKind.FILE -> Unit
  }

  val activePainter = painter
  if (showPhotoLightbox && activePainter != null) {
    PhotoLightboxDialog(
      fileName = ref.fileName,
      painter = activePainter,
      onDismiss = { showPhotoLightbox = false },
    )
  }
}

private suspend fun loadPreviewPainter(
  kind: MediaCaptureKind,
  source: ResolvedMediaSource,
  loader: org.openforis.collectone.app.domain.repository.SubmissionMediaLoader,
): Painter? =
  when (kind) {
    MediaCaptureKind.PHOTO -> {
      val bytes = source.localBytes ?: source.downloadUrl?.let { url -> loader.fetchBytes(url) }
      bytes?.let(::decodeOrientedBitmapPainter)
    }
    MediaCaptureKind.VIDEO -> extractVideoThumbnailBytes(source)?.let(::decodeOrientedBitmapPainter)
    MediaCaptureKind.AUDIO,
    MediaCaptureKind.FILE -> null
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
private fun VideoThumbnailCard(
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
          .testTag(MEDIA_VIDEO_THUMBNAIL_TAG),
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        if (painter != null) {
          Image(
            painter = painter,
            contentDescription = ref.fileName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
          Box(
            modifier =
              Modifier.fillMaxSize().background(colors.scrim.copy(alpha = VIDEO_SCRIM_ALPHA))
          )
        } else {
          Icon(
            imageVector = Icons.Outlined.Videocam,
            contentDescription = null,
            tint = colors.onSurfaceVariant.copy(alpha = PLACEHOLDER_ICON_ALPHA),
            modifier = Modifier.align(Alignment.TopStart).padding(8.dp).size(18.dp),
          )
        }
        Surface(
          shape = CircleShape,
          color = colors.scrim.copy(alpha = PLAY_BADGE_SCRIM_ALPHA),
          contentColor = colors.surface,
          modifier = Modifier.align(Alignment.Center).size(36.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Outlined.PlayArrow,
              contentDescription = ref.fileName,
              modifier = Modifier.size(22.dp),
            )
          }
        }
        ref.durationMillis?.let { duration ->
          Surface(
            shape = MaterialTheme.shapes.extraSmall,
            color = colors.scrim.copy(alpha = PLAY_BADGE_SCRIM_ALPHA),
            contentColor = colors.surface,
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
          ) {
            Text(
              text = formatCompactDuration(duration),
              style = MaterialTheme.typography.labelSmall,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            )
          }
        }
      }
    }
    MediaCaptionText(fileName = ref.fileName)
  }
}

@Composable
private fun AudioPlaceholderCard(
  ref: MediaFieldRef,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  Surface(
    shape = MaterialTheme.shapes.small,
    color = colors.secondaryContainer,
    contentColor = colors.onSecondaryContainer,
    modifier =
      modifier
        .fillMaxWidth()
        .clip(MaterialTheme.shapes.small)
        .clickable(onClick = onClick)
        .testTag(MEDIA_AUDIO_PLACEHOLDER_TAG),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.Audiotrack,
        contentDescription = null,
        tint = colors.onSecondaryContainer,
        modifier = Modifier.size(20.dp),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
          text = ref.fileName.substringAfterLast('/'),
          style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
          color = colors.onSecondaryContainer,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        ref.durationMillis?.let { duration ->
          Text(
            text = formatCompactDuration(duration),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSecondaryContainer.copy(alpha = AUDIO_SUBTITLE_ALPHA),
          )
        }
      }
      Icon(
        imageVector = Icons.Outlined.PlayArrow,
        contentDescription = ref.fileName,
        tint = colors.onSecondaryContainer,
        modifier = Modifier.size(20.dp),
      )
    }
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

private fun formatCompactDuration(millis: Long): String {
  val totalSeconds = (millis / MILLIS_PER_SECOND).coerceAtLeast(0L)
  val minutes = totalSeconds / SECONDS_PER_MINUTE
  val seconds = totalSeconds % SECONDS_PER_MINUTE
  val secPadded = seconds.toString().padStart(2, '0')
  return "$minutes:$secPadded"
}

internal const val MEDIA_PHOTO_THUMBNAIL_TAG = "media-photo-thumbnail"
internal const val MEDIA_VIDEO_THUMBNAIL_TAG = "media-video-thumbnail"
internal const val MEDIA_AUDIO_PLACEHOLDER_TAG = "media-audio-placeholder"
internal const val MEDIA_PHOTO_LIGHTBOX_TAG = "media-photo-lightbox"

private const val THUMBNAIL_WIDTH_DP = 148
private const val THUMBNAIL_HEIGHT_DP = 104
private const val VIDEO_SCRIM_ALPHA = 0.24f
private const val PLACEHOLDER_ICON_ALPHA = 0.55f
private const val PLAY_BADGE_SCRIM_ALPHA = 0.65f
private const val AUDIO_SUBTITLE_ALPHA = 0.8f
private const val LIGHTBOX_SCRIM_ALPHA = 0.92f
private const val MILLIS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60L
