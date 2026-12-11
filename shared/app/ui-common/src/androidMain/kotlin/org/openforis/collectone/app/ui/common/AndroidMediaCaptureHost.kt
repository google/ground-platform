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

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.openforis.collectone.core.forms.media.MediaCapture
import org.openforis.collectone.core.forms.media.MediaCaptureKind

/**
 * Captures and picks media on Android for [openPlatformMediaPicker]: photos and video with the
 * system camera app, audio with the in-app recorder ([AndroidAudioRecorder]), and existing files
 * with the system photo picker or document picker.
 *
 * The app's activity [attach]es itself in `onCreate` (activity result launchers can only be
 * registered then) and [detach]es in `onDestroy`. The capture in progress is kept here rather than
 * in the activity, so its result is still delivered when the activity is recreated while the camera
 * is open, as happens when the camera app rotates the screen, and an audio recording carries on
 * through a rotation. It doesn't survive the process: a capture is lost if the system kills the app
 * while the camera is in front.
 *
 * Everything here runs on the main thread, except reading and downscaling the result.
 */
object AndroidMediaCaptureHost {
  private class Attached(
    val activity: ComponentActivity,
    val camera: ActivityResultLauncher<CameraRequest>,
    val visualMedia: ActivityResultLauncher<PickVisualMediaRequest>,
    val document: ActivityResultLauncher<Array<String>>,
    val permission: ActivityResultLauncher<String>,
  )

  /** The one capture or pick in progress. */
  private class Pending(
    val kind: MediaCaptureKind,
    val useFrontCamera: Boolean,
    val maxPixels: Int,
    val onResult: (PlatformPickResult) -> Unit,
  ) {
    /** The capture file the camera or recorder writes to, deleted unless it holds the result. */
    var outputFile: File? = null
    var permission: MediaCapturePermission? = null
    var showedRationaleBeforeAsking = false
    var askedAtMillis = 0L
  }

  private val scope = MainScope()
  private var attached: Attached? = null
  private var appContext: Context? = null
  private var pending: Pending? = null
  private var hasPurgedCaptureFiles = false

  /** Whether an activity is attached, i.e. whether media can be captured and picked. */
  val isAttached: Boolean
    get() = attached != null

  /** Active activity or application context for launching media playback intents. */
  internal val currentContext: Context?
    get() = attached?.activity ?: appContext

  /** Registers [activity] as the one that opens cameras and pickers. Call from `onCreate`. */
  fun attach(activity: ComponentActivity) {
    val context = activity.applicationContext
    appContext = context
    MediaCaptureUi.isHostRecreating = false
    attached =
      Attached(
        activity = activity,
        camera = activity.registerForActivityResult(CameraCapture()) { onCameraResult(it) },
        visualMedia = activity.registerForActivityResult(PickVisualMedia()) { onPicked(it) },
        document =
          activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) {
            onPicked(it)
          },
        permission =
          activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            onPermissionResult(it)
          },
      )
    if (!hasPurgedCaptureFiles) {
      // Once per process, before any form can open: the capture files a previous process left
      // behind. Later attachments (the activity recreated) must leave the open form's files alone.
      hasPurgedCaptureFiles = true
      AndroidMediaFiles.purge(context)
    }
  }

  /** Unregisters [activity]. Call from `onDestroy`, before the activity's content is disposed. */
  fun detach(activity: ComponentActivity) {
    if (attached?.activity !== activity) return
    attached = null
    // A rotation recreates the activity: the recorder and the rationale carry on in the next one.
    MediaCaptureUi.isHostRecreating = activity.isChangingConfigurations
  }

  /** Implements [openPlatformMediaPicker]. */
  internal fun open(
    accept: String,
    capture: String,
    maxPixels: Int,
    onResult: (PlatformPickResult) -> Unit,
  ) {
    val host = attached
    val kind = MediaCapture.kindForMediaType(accept)
    val request = Pending(kind, useFrontCamera = capture == "user", maxPixels, onResult)
    val refusal = if (host == null) noActivity() else refusalOf(host, kind, capture)
    when {
      host == null || refusal != null -> onResult(refusal ?: noActivity())
      capture.isEmpty() -> {
        pending = request
        pickExistingFile(host, accept)
      }
      else -> {
        val permission = permissionFor(kind)
        request.permission = permission
        pending = request
        ensurePermission(host, request, permission)
      }
    }
  }

  /** Why a request can't even start, or `null` if it can. */
  private fun refusalOf(
    host: Attached,
    kind: MediaCaptureKind,
    capture: String,
  ): PlatformPickResult.Failed? {
    val isCameraCapture =
      capture.isNotEmpty() && (kind == MediaCaptureKind.PHOTO || kind == MediaCaptureKind.VIDEO)
    val hasCamera = host.activity.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
    return when {
      pending != null -> PlatformPickResult.Failed("Another capture is already in progress.")
      capture.isNotEmpty() && kind == MediaCaptureKind.FILE ->
        PlatformPickResult.Failed("Generic files can't be captured live.")
      isCameraCapture && !hasCamera ->
        MediaCaptureFailures.unavailable("This device has no camera.")
      else -> null
    }
  }

  private fun permissionFor(kind: MediaCaptureKind): MediaCapturePermission =
    if (kind == MediaCaptureKind.AUDIO) {
      MediaCapturePermission.MICROPHONE
    } else {
      MediaCapturePermission.CAMERA
    }

  private fun noActivity() =
    MediaCaptureFailures.unavailable("No activity is attached to capture media.")

  private fun ensurePermission(
    host: Attached,
    request: Pending,
    permission: MediaCapturePermission,
  ) {
    val name = permission.manifestName
    val isGranted = host.activity.checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED
    when {
      isGranted -> startCapture()
      host.activity.shouldShowRequestPermissionRationale(name) -> {
        request.showedRationaleBeforeAsking = true
        MediaCaptureUi.overlay =
          MediaCaptureOverlay.PermissionRationale(
            permission = permission,
            onContinue = {
              MediaCaptureUi.overlay = null
              requestPermission(permission)
            },
            onDismiss = {
              MediaCaptureUi.overlay = null
              finish(MediaCaptureFailures.denied(permission))
            },
          )
      }
      else -> requestPermission(permission)
    }
  }

  private fun requestPermission(permission: MediaCapturePermission) {
    val request = pending ?: return
    // The activity may have been recreated while the rationale was showing.
    val host = attached
    if (host == null) {
      finish(noActivity())
      return
    }
    request.askedAtMillis = SystemClock.elapsedRealtime()
    host.permission.launch(permission.manifestName)
  }

  private fun onPermissionResult(isGranted: Boolean) {
    val request = pending ?: return
    val permission = request.permission ?: return
    if (isGranted) {
      startCapture()
      return
    }
    val isBlocked =
      isPermissionBlocked(
        showRationaleBefore = request.showedRationaleBeforeAsking,
        showRationaleAfter =
          attached?.activity?.shouldShowRequestPermissionRationale(permission.manifestName)
            ?: false,
        promptMillis = SystemClock.elapsedRealtime() - request.askedAtMillis,
      )
    finish(
      if (isBlocked) {
        MediaCaptureFailures.blocked(permission)
      } else {
        MediaCaptureFailures.denied(permission)
      }
    )
  }

  /** Opens the camera or the recorder for the pending request, whose permission is granted. */
  private fun startCapture() {
    val request = pending ?: return
    val host = attached
    val context = appContext
    if (host == null || context == null) {
      finish(noActivity())
      return
    }
    when (request.kind) {
      MediaCaptureKind.PHOTO,
      MediaCaptureKind.VIDEO -> {
        val isVideo = request.kind == MediaCaptureKind.VIDEO
        try {
          val file = AndroidMediaFiles.newCaptureFile(context, if (isVideo) "mp4" else "jpg")
          request.outputFile = file
          val output = AndroidMediaFiles.shareableUri(context, file)
          host.camera.launch(CameraRequest(output, isVideo, request.useFrontCamera))
        } catch (e: IOException) {
          finish(MediaCaptureFailures.unreadable("Couldn't create the capture file: ${e.message}"))
        } catch (_: ActivityNotFoundException) {
          finish(MediaCaptureFailures.unavailable("This device has no camera app."))
        }
      }
      MediaCaptureKind.AUDIO ->
        try {
          val file = AndroidMediaFiles.newCaptureFile(context, "m4a")
          request.outputFile = file
          MediaCaptureUi.overlay =
            MediaCaptureOverlay.AudioRecording(AndroidAudioRecorder(context, file)) { result ->
              MediaCaptureUi.overlay = null
              finish(result)
            }
        } catch (e: IOException) {
          finish(MediaCaptureFailures.unreadable("Couldn't create the capture file: ${e.message}"))
        }
      MediaCaptureKind.FILE -> finish(PlatformPickResult.Failed("Generic files can't be captured."))
    }
  }

  private fun onCameraResult(isCaptured: Boolean) {
    val request = pending ?: return
    val file = request.outputFile
    if (!isCaptured || file == null || file.length() == 0L) {
      finish(PlatformPickResult.Cancelled)
      return
    }
    val mimeType = if (request.kind == MediaCaptureKind.VIDEO) "video/mp4" else "image/jpeg"
    read { context ->
      AndroidMediaFiles.import(context, Uri.fromFile(file), request.maxPixels, mimeType, file)
    }
  }

  /** Opens the photo picker when only images or video are accepted, else the document picker. */
  private fun pickExistingFile(host: Attached, accept: String) {
    val types = acceptedMediaTypes(accept)
    try {
      val visualMedia = visualMediaTypeFor(types)
      if (visualMedia != null) {
        host.visualMedia.launch(PickVisualMediaRequest(visualMedia))
      } else {
        host.document.launch(types.toTypedArray())
      }
    } catch (_: ActivityNotFoundException) {
      finish(MediaCaptureFailures.unavailable("This device has no file picker."))
    }
  }

  private fun visualMediaTypeFor(types: List<String>): PickVisualMedia.VisualMediaType? {
    val hasImages = types.any { it.startsWith("image/") }
    val hasVideo = types.any { it.startsWith("video/") }
    return when {
      !types.all { it.startsWith("image/") || it.startsWith("video/") } -> null
      types.size == 1 && '*' !in types.single() -> PickVisualMedia.SingleMimeType(types.single())
      hasImages && hasVideo -> PickVisualMedia.ImageAndVideo
      hasVideo -> PickVisualMedia.VideoOnly
      else -> PickVisualMedia.ImageOnly
    }
  }

  private fun onPicked(uri: Uri?) {
    val request = pending ?: return
    if (uri == null) {
      finish(PlatformPickResult.Cancelled)
      return
    }
    read { context -> AndroidMediaFiles.import(context, uri, request.maxPixels) }
  }

  /** Reads the captured or picked file off the main thread, then finishes the pending request. */
  private fun read(readFile: (Context) -> PickedMediaFile) {
    val context = appContext ?: return
    scope.launch {
      val result =
        withContext(Dispatchers.IO) {
          try {
            PlatformPickResult.Picked(readFile(context))
          } catch (e: IOException) {
            MediaCaptureFailures.unreadable("Couldn't read the media: ${e.message}")
          } catch (e: SecurityException) {
            MediaCaptureFailures.unreadable("Not allowed to read the media: ${e.message}")
          } catch (_: OutOfMemoryError) {
            MediaCaptureFailures.unreadable("The media is too large to attach.")
          }
        }
      finish(result)
    }
  }

  /**
   * Ends the pending request with [result]. Its capture file is deleted unless the capture
   * succeeded: the file is then the result's content, or was already replaced by a downscaled copy.
   */
  private fun finish(result: PlatformPickResult) {
    val request = pending ?: return
    pending = null
    if (result !is PlatformPickResult.Picked) request.outputFile?.delete()
    request.onResult(result)
  }

  private val MediaCapturePermission.manifestName: String
    get() =
      when (this) {
        MediaCapturePermission.CAMERA -> Manifest.permission.CAMERA
        MediaCapturePermission.MICROPHONE -> Manifest.permission.RECORD_AUDIO
      }
}

/** What to capture with the system camera app, and into which (shareable) file. */
internal data class CameraRequest(
  val output: Uri,
  val isVideo: Boolean,
  val useFrontCamera: Boolean,
)

/**
 * Takes a photo or records a video with the system camera app, like the framework's `TakePicture`
 * and `CaptureVideo` contracts, and also asks for the front or rear camera. Returns whether the
 * camera wrote the output file.
 *
 * Android has no documented way to choose the camera of another app, so the camera is asked for
 * with the extras that the common camera apps honor; a camera app that ignores them opens on its
 * own default, and the user can still switch.
 */
internal class CameraCapture : ActivityResultContract<CameraRequest, Boolean>() {
  override fun createIntent(context: Context, input: CameraRequest): Intent {
    val action =
      if (input.isVideo) MediaStore.ACTION_VIDEO_CAPTURE else MediaStore.ACTION_IMAGE_CAPTURE
    return Intent(action).apply {
      putExtra(MediaStore.EXTRA_OUTPUT, input.output)
      // Lets the camera app write to the output file, which is private to this app.
      clipData = ClipData.newRawUri("", input.output)
      addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
      putExtra("android.intent.extras.CAMERA_FACING", if (input.useFrontCamera) 1 else 0)
      putExtra("android.intent.extra.USE_FRONT_CAMERA", input.useFrontCamera)
      if (input.useFrontCamera) {
        putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
      } else {
        putExtra("android.intent.extras.LENS_FACING_BACK", 1)
      }
    }
  }

  override fun parseResult(resultCode: Int, intent: Intent?): Boolean =
    resultCode == Activity.RESULT_OK
}
