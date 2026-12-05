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
package org.openforis.collectone.app.ui.common

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.util.UUID
import okio.Buffer
import okio.ByteString
import okio.buffer
import okio.source
import org.openforis.collectone.core.forms.media.MediaCapture
import org.openforis.collectone.core.forms.media.MediaCaptureKind

/**
 * The files of media capture on Android: the temporary files cameras and the recorder write to, and
 * reading a captured or picked file into a [PickedMediaFile] with its type, size, and duration,
 * downscaling photos to `orx:max-pixels`.
 */
internal object AndroidMediaFiles {
  /** Subdirectory of the cache directory, shared with camera apps by the app's `FileProvider`. */
  private const val CAPTURE_DIR = "media_capture"

  /** Suffix of the `FileProvider` authority the app's manifest declares. */
  private const val AUTHORITY_SUFFIX = ".mediacapture"

  private const val JPEG_QUALITY = 90
  private const val QUARTER_TURN_DEGREES = 90f

  /** Creates an empty temporary file for a camera or recorder to write to. */
  @Throws(IOException::class)
  fun newCaptureFile(context: Context, extension: String): File {
    val dir = File(context.cacheDir, CAPTURE_DIR)
    if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Can't create $dir")
    return File(dir, "capture_${UUID.randomUUID()}.$extension").apply { createNewFile() }
  }

  /** A `content://` URI of [file] (from [newCaptureFile]) that a camera app can be let write to. */
  fun shareableUri(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, context.packageName + AUTHORITY_SUFFIX, file)

  /** Deletes the temporary files last written before [olderThanMillis]. */
  fun purge(context: Context, olderThanMillis: Long) {
    File(context.cacheDir, CAPTURE_DIR).listFiles().orEmpty().forEach { file ->
      if (file.lastModified() < olderThanMillis) file.delete()
    }
  }

  /**
   * Reads the file at [uri] (a `content://` URI from a picker, or a `file://` URI of a temporary
   * file). A photo whose long edge exceeds [maxPixels] (when positive) is downscaled to fit and
   * re-encoded as JPEG, upright; any other file is returned byte for byte. [knownMimeType] is the
   * type of a file this app captured itself, which needn't be worked out.
   */
  @Throws(IOException::class)
  fun read(
    context: Context,
    uri: Uri,
    maxPixels: Int,
    knownMimeType: String? = null,
  ): PickedMediaFile {
    val resolver = context.contentResolver
    val fileName = displayName(resolver, uri)
    val mimeType = knownMimeType ?: mimeType(resolver, uri, fileName)
    return when (MediaCapture.kindForMediaType(mimeType)) {
      MediaCaptureKind.PHOTO -> readPhoto(resolver, uri, fileName, mimeType, maxPixels)
      MediaCaptureKind.VIDEO,
      MediaCaptureKind.AUDIO -> {
        val metadata = playbackMetadata(context, uri)
        PickedMediaFile(
          fileName = fileName,
          mimeType = mimeType,
          bytes = readBytes(resolver, uri),
          durationMillis = metadata.durationMillis,
          widthPx = metadata.widthPx,
          heightPx = metadata.heightPx,
        )
      }
      MediaCaptureKind.FILE ->
        PickedMediaFile(fileName, mimeType, readBytes(resolver, uri), null, null, null)
    }
  }

  private fun readPhoto(
    resolver: ContentResolver,
    uri: Uri,
    fileName: String,
    mimeType: String,
    maxPixels: Int,
  ): PickedMediaFile {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
      // An image type this device can't decode (SVG, ...): attach it as is, of unknown size.
      return PickedMediaFile(fileName, mimeType, readBytes(resolver, uri), null, null, null)
    }
    val orientation = exifOrientation(resolver, uri)
    val isTurned = orientation in QUARTER_TURNED_ORIENTATIONS
    val widthPx = if (isTurned) bounds.outHeight else bounds.outWidth
    val heightPx = if (isTurned) bounds.outWidth else bounds.outHeight
    val (targetWidthPx, targetHeightPx) = fitWithinMaxPixels(widthPx, heightPx, maxPixels)
    if (targetWidthPx == widthPx && targetHeightPx == heightPx) {
      // Fits: keep the camera's own encoding and metadata.
      return PickedMediaFile(fileName, mimeType, readBytes(resolver, uri), null, widthPx, heightPx)
    }
    val longEdgePx = maxOf(widthPx, heightPx)
    val targetLongEdgePx = maxOf(targetWidthPx, targetHeightPx)
    return downscaleToJpeg(resolver, uri, fileName, orientation, longEdgePx, targetLongEdgePx)
  }

  /**
   * Decodes the photo at [uri], whose long edge is [longEdgePx], and re-encodes it as an upright
   * JPEG whose long edge is [targetLongEdgePx].
   */
  private fun downscaleToJpeg(
    resolver: ContentResolver,
    uri: Uri,
    fileName: String,
    orientation: Int,
    longEdgePx: Int,
    targetLongEdgePx: Int,
  ): PickedMediaFile {
    // Decode at the smallest power-of-two subsampling that still covers the target, then scale
    // down the rest of the way while turning the pixels upright.
    var sampleSize = 1
    while (longEdgePx / (sampleSize * 2) >= targetLongEdgePx) {
      sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val decoded =
      resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        ?: throw IOException("Can't decode $fileName")
    val scale = targetLongEdgePx.toFloat() / maxOf(decoded.width, decoded.height)
    val transform = uprightTransform(orientation).apply { postScale(scale, scale) }
    val scaled = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, transform, true)
    val jpeg = Buffer()
    try {
      if (!scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, jpeg.outputStream())) {
        throw IOException("Can't encode $fileName")
      }
      return PickedMediaFile(
        fileName = fileName.substringBeforeLast('.') + ".jpg",
        mimeType = "image/jpeg",
        bytes = jpeg.readByteString(),
        durationMillis = null,
        widthPx = scaled.width,
        heightPx = scaled.height,
      )
    } finally {
      if (scaled !== decoded) scaled.recycle()
      decoded.recycle()
    }
  }

  private fun exifOrientation(resolver: ContentResolver, uri: Uri): Int =
    try {
      resolver.openInputStream(uri)?.use {
        ExifInterface(it)
          .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
      } ?: ExifInterface.ORIENTATION_NORMAL
    } catch (_: IOException) {
      // No readable EXIF (PNG, WebP without metadata, ...): the pixels are already upright.
      ExifInterface.ORIENTATION_NORMAL
    }

  /** The transform that turns pixels stored with EXIF [orientation] upright. */
  private fun uprightTransform(orientation: Int): Matrix =
    Matrix().apply {
      when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(2 * QUARTER_TURN_DEGREES)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
          postRotate(QUARTER_TURN_DEGREES)
          postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(QUARTER_TURN_DEGREES)
        ExifInterface.ORIENTATION_TRANSVERSE -> {
          postRotate(3 * QUARTER_TURN_DEGREES)
          postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(3 * QUARTER_TURN_DEGREES)
      }
    }

  private val QUARTER_TURNED_ORIENTATIONS =
    setOf(
      ExifInterface.ORIENTATION_TRANSPOSE,
      ExifInterface.ORIENTATION_ROTATE_90,
      ExifInterface.ORIENTATION_TRANSVERSE,
      ExifInterface.ORIENTATION_ROTATE_270,
    )

  private class PlaybackMetadata(val durationMillis: Long?, val widthPx: Int?, val heightPx: Int?)

  /** The duration of an audio or video file and the upright frame size of a video, if readable. */
  private fun playbackMetadata(context: Context, uri: Uri): PlaybackMetadata {
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(context, uri)
      fun number(key: Int) = retriever.extractMetadata(key)?.toLongOrNull()
      val width = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toInt()
      val height = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toInt()
      val rotation = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) ?: 0L
      val isTurned = rotation % HALF_TURN_DEGREES != 0L
      PlaybackMetadata(
        durationMillis = number(MediaMetadataRetriever.METADATA_KEY_DURATION),
        widthPx = (if (isTurned) height else width)?.takeIf { it > 0 },
        heightPx = (if (isTurned) width else height)?.takeIf { it > 0 },
      )
    } catch (_: IllegalArgumentException) {
      UNKNOWN_PLAYBACK
    } catch (_: SecurityException) {
      UNKNOWN_PLAYBACK
    } catch (_: IllegalStateException) {
      UNKNOWN_PLAYBACK
    } finally {
      retriever.release()
    }
  }

  private val UNKNOWN_PLAYBACK = PlaybackMetadata(null, null, null)

  private const val HALF_TURN_DEGREES = 180L

  private fun readBytes(resolver: ContentResolver, uri: Uri): ByteString =
    resolver.openInputStream(uri)?.use { it.source().buffer().readByteString() }
      ?: throw IOException("Can't open $uri")

  private fun displayName(resolver: ContentResolver, uri: Uri): String {
    val queried =
      if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor
          ->
          if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
        }
      } else {
        null
      }
    return queried?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: "file"
  }

  private fun mimeType(resolver: ContentResolver, uri: Uri, fileName: String): String =
    resolver.getType(uri)
      ?: MimeTypeMap.getSingleton()
        .getMimeTypeFromExtension(fileName.substringAfterLast('.', "").lowercase())
      ?: MediaCapture.mimeTypeForFileName(fileName).orEmpty()
}
