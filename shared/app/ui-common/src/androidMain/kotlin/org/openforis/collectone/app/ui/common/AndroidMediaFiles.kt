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
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.openforis.collectone.core.forms.media.FileMediaContent
import org.openforis.collectone.core.forms.media.MediaCapture
import org.openforis.collectone.core.forms.media.MediaCaptureKind

/**
 * The files of media capture on Android: the capture files that cameras and the recorder write to
 * and that picked files are copied into, each of which becomes the content of an attachment
 * ([FileMediaContent]) without passing through memory, and the type, size, and duration of what was
 * captured. Photos larger than `orx:max-pixels` are downscaled on the way.
 *
 * Capture files are in the app's private files directory rather than its cache, which the system
 * may empty while a form is open. A capture file belongs to its attachment, which deletes it when
 * it is discarded or hands it to the device's attachment store when its form is submitted; files
 * left behind by a process that died are deleted by [purge] when the next one starts.
 */
internal object AndroidMediaFiles {
  /** Subdirectory of the files directory, shared with camera apps by the app's `FileProvider`. */
  private const val CAPTURE_DIR = "media_capture"

  /** Suffix of the `FileProvider` authority the app's manifest declares. */
  private const val AUTHORITY_SUFFIX = ".mediacapture"

  private const val JPEG_QUALITY = 90
  private const val QUARTER_TURN_DEGREES = 90f

  /** Creates an empty capture file. */
  @Throws(IOException::class)
  fun newCaptureFile(context: Context, extension: String): File {
    val dir = File(context.filesDir, CAPTURE_DIR)
    if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Can't create $dir")
    return File(dir, "capture_${UUID.randomUUID()}.$extension").apply { createNewFile() }
  }

  /** A `content://` URI of [file] (from [newCaptureFile]) that a camera app can be let write to. */
  fun shareableUri(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, context.packageName + AUTHORITY_SUFFIX, file)

  /**
   * Deletes every capture file. Only for a process that has just started, when no form is open and
   * so no attachment can still be using one.
   */
  fun purge(context: Context) {
    File(context.filesDir, CAPTURE_DIR).listFiles().orEmpty().forEach { it.delete() }
  }

  /**
   * Turns the media at [uri] (a `content://` URI from a picker, or the `file://` URI of
   * [capturedInto]) into a [PickedMediaFile] whose content is a capture file.
   *
   * [capturedInto] is the capture file this app captured the media into, if it did: it becomes the
   * content as it is, and picked media is copied into a new capture file instead. Either way, a
   * photo whose long edge exceeds [maxPixels] (when positive) is replaced by a downscaled, upright
   * JPEG, and [capturedInto] is then deleted. [knownMimeType] is the type of media this app
   * captured itself, which needn't be worked out.
   *
   * If this throws, it leaves no new file behind, and [capturedInto] is the caller's to delete.
   */
  @Throws(IOException::class)
  fun import(
    context: Context,
    uri: Uri,
    maxPixels: Int,
    knownMimeType: String? = null,
    capturedInto: File? = null,
  ): PickedMediaFile {
    val resolver = context.contentResolver
    val fileName = displayName(resolver, uri)
    val mimeType = knownMimeType ?: mimeType(resolver, uri, fileName)
    val kind = MediaCapture.kindForMediaType(mimeType)
    val picture = if (kind == MediaCaptureKind.PHOTO) pictureAt(resolver, uri) else null
    val downscaled = picture?.let { downscaledCopy(context, uri, fileName, it, maxPixels) }
    if (downscaled != null) {
      capturedInto?.delete()
      return downscaled
    }
    val file = capturedInto ?: copyToCaptureFile(context, uri, fileName, mimeType)
    val playback =
      if (kind == MediaCaptureKind.VIDEO || kind == MediaCaptureKind.AUDIO) {
        playbackMetadata(context, Uri.fromFile(file))
      } else {
        UNKNOWN_PLAYBACK
      }
    return PickedMediaFile(
      fileName = fileName,
      mimeType = mimeType,
      content = contentOf(file),
      durationMillis = playback.durationMillis,
      widthPx = picture?.widthPx ?: playback.widthPx,
      heightPx = picture?.heightPx ?: playback.heightPx,
    )
  }

  private fun contentOf(captureFile: File): FileMediaContent =
    FileMediaContent(FileSystem.SYSTEM, captureFile.toOkioPath(), ownsFile = true)

  /** Copies the media at [uri] into a new capture file, without loading it into memory. */
  private fun copyToCaptureFile(
    context: Context,
    uri: Uri,
    fileName: String,
    mimeType: String,
  ): File {
    val extension =
      fileName.substringAfterLast('.', "").lowercase().ifEmpty {
        MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "bin"
      }
    val file = newCaptureFile(context, extension)
    try {
      val input =
        context.contentResolver.openInputStream(uri) ?: throw IOException("Can't open $uri")
      input.use { source -> file.outputStream().use { source.copyTo(it) } }
      return file
    } catch (e: IOException) {
      file.delete()
      throw e
    }
  }

  /**
   * Decodes the photo at [uri], whose long edge is [longEdgePx], at the smallest power-of-two
   * subsampling that still covers [targetLongEdgePx]; the caller scales it down the rest of the
   * way.
   */
  private fun decodeSubsampled(
    resolver: ContentResolver,
    uri: Uri,
    longEdgePx: Int,
    targetLongEdgePx: Int,
  ): Bitmap {
    var sampleSize = 1
    while (longEdgePx / (sampleSize * 2) >= targetLongEdgePx) {
      sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
      ?: throw IOException("Can't decode $uri")
  }

  /** The upright size of a photo and the EXIF orientation its pixels are stored with. */
  private class Picture(val widthPx: Int, val heightPx: Int, val orientation: Int)

  /** The photo at [uri], or null if it's of an image type this device can't decode (SVG, ...). */
  private fun pictureAt(resolver: ContentResolver, uri: Uri): Picture? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val orientation = exifOrientation(resolver, uri)
    val isTurned = orientation in QUARTER_TURNED_ORIENTATIONS
    return Picture(
      widthPx = if (isTurned) bounds.outHeight else bounds.outWidth,
      heightPx = if (isTurned) bounds.outWidth else bounds.outHeight,
      orientation = orientation,
    )
  }

  /**
   * [picture] (the photo at [uri]) as an upright JPEG in a new capture file, downscaled so that its
   * long edge fits [maxPixels]; or null if it already fits (or [maxPixels] sets no limit), in which
   * case the photo keeps the camera's own encoding and metadata.
   */
  private fun downscaledCopy(
    context: Context,
    uri: Uri,
    fileName: String,
    picture: Picture,
    maxPixels: Int,
  ): PickedMediaFile? {
    val (targetWidthPx, targetHeightPx) =
      fitWithinMaxPixels(picture.widthPx, picture.heightPx, maxPixels)
    if (targetWidthPx == picture.widthPx && targetHeightPx == picture.heightPx) return null
    val longEdgePx = maxOf(picture.widthPx, picture.heightPx)
    val targetLongEdgePx = maxOf(targetWidthPx, targetHeightPx)

    val decoded = decodeSubsampled(context.contentResolver, uri, longEdgePx, targetLongEdgePx)
    val scale = targetLongEdgePx.toFloat() / maxOf(decoded.width, decoded.height)
    val transform = uprightTransform(picture.orientation).apply { postScale(scale, scale) }
    val scaled = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, transform, true)
    val file = newCaptureFile(context, "jpg")
    try {
      val isEncoded =
        file.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
      if (!isEncoded) throw IOException("Can't encode $fileName")
      return PickedMediaFile(
        fileName = fileName.substringBeforeLast('.') + ".jpg",
        mimeType = "image/jpeg",
        content = contentOf(file),
        durationMillis = null,
        widthPx = scaled.width,
        heightPx = scaled.height,
      )
    } catch (e: IOException) {
      file.delete()
      throw e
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
