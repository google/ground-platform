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
@file:OptIn(ExperimentalForeignApi::class)

package org.openforis.collectone.app.ui.common

import kotlinx.cinterop.ExperimentalForeignApi
import org.openforis.collectone.core.forms.media.MediaCapture
import org.openforis.collectone.core.forms.media.MediaCaptureKind
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionRecordPermissionGranted
import platform.AVFAudio.AVAudioSessionRecordPermissionUndetermined
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.requestAccessForMediaType
import platform.Foundation.NSURL
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIImage
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerCameraCaptureMode
import platform.UIKit.UIImagePickerControllerCameraDevice
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerMediaURL
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UniformTypeIdentifiers.UTType
import platform.UniformTypeIdentifiers.UTTypeAudio
import platform.UniformTypeIdentifiers.UTTypeImage
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.UniformTypeIdentifiers.UTTypeMovie
import platform.darwin.DISPATCH_QUEUE_PRIORITY_DEFAULT
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_global_queue
import platform.darwin.dispatch_get_main_queue

/**
 * Captures and picks media on iOS for [openPlatformMediaPicker]: photos and video with the system
 * camera (`UIImagePickerController`), audio with the in-app recorder ([IosAudioRecorder]), and
 * existing files with the photo picker (`PHPickerViewController`, which needs no photo library
 * permission) or the document picker.
 *
 * Pickers are presented over the top-most view controller. Everything here runs on the main thread,
 * except reading and downscaling the result.
 */
internal object IosMediaCapture {
  /** The one capture or pick in progress. */
  private var pending: ((PlatformPickResult) -> Unit)? = null

  /** The delegate of the picker on screen, kept here because UIKit holds delegates weakly. */
  private var activeDelegate: NSObject? = null
  private var hasPurgedCaptureFiles = false

  /** Implements [openPlatformMediaPicker]. */
  fun open(
    accept: String,
    capture: String,
    maxPixels: Int,
    onResult: (PlatformPickResult) -> Unit,
  ) {
    if (pending != null) {
      onResult(PlatformPickResult.Failed("Another capture is already in progress."))
      return
    }
    if (!hasPurgedCaptureFiles) {
      // Once per process, before its first capture: what a previous process left behind.
      hasPurgedCaptureFiles = true
      IosMediaFiles.purge()
    }
    val kind = MediaCapture.kindForMediaType(accept)
    pending = onResult
    when {
      capture.isEmpty() -> pickExistingFile(accept, maxPixels)
      kind == MediaCaptureKind.PHOTO || kind == MediaCaptureKind.VIDEO ->
        withCameraPermission { openCamera(kind, useFrontCamera = capture == "user", maxPixels) }
      kind == MediaCaptureKind.AUDIO -> withMicrophonePermission { recordAudio() }
      else -> finish(PlatformPickResult.Failed("Generic files can't be captured live."))
    }
  }

  /** Ends the pending request with [result]. Call on the main thread. */
  fun finish(result: PlatformPickResult) {
    val onResult = pending ?: return
    pending = null
    activeDelegate = null
    onResult(result)
  }

  /** Reads [read]'s file off the main thread, then ends the pending request with it. */
  fun finishWithFile(read: () -> PickedMediaFile?) {
    dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u)) {
      val file = read()
      onMain {
        finish(file?.let { PlatformPickResult.Picked(it) } ?: MediaCaptureFailures.unreadable())
      }
    }
  }

  fun onMain(block: () -> Unit) {
    dispatch_async(dispatch_get_main_queue()) { block() }
  }

  // iOS asks for a permission once; after a refusal only the Settings app can grant it, so there
  // is no rationale step as on Android.
  private fun withCameraPermission(capture: () -> Unit) {
    when (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)) {
      AVAuthorizationStatusAuthorized -> capture()
      AVAuthorizationStatusNotDetermined ->
        AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { isGranted ->
          onMain {
            if (isGranted) {
              capture()
            } else {
              finish(MediaCaptureFailures.denied(MediaCapturePermission.CAMERA))
            }
          }
        }
      else -> finish(MediaCaptureFailures.blocked(MediaCapturePermission.CAMERA))
    }
  }

  private fun withMicrophonePermission(capture: () -> Unit) {
    val session = AVAudioSession.sharedInstance()
    when (session.recordPermission) {
      AVAudioSessionRecordPermissionGranted -> capture()
      AVAudioSessionRecordPermissionUndetermined ->
        session.requestRecordPermission { isGranted ->
          onMain {
            if (isGranted) {
              capture()
            } else {
              finish(MediaCaptureFailures.denied(MediaCapturePermission.MICROPHONE))
            }
          }
        }
      else -> finish(MediaCaptureFailures.blocked(MediaCapturePermission.MICROPHONE))
    }
  }

  private fun openCamera(kind: MediaCaptureKind, useFrontCamera: Boolean, maxPixels: Int) {
    val camera = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
    if (!UIImagePickerController.isSourceTypeAvailable(camera)) {
      finish(MediaCaptureFailures.unavailable("This device has no camera."))
      return
    }
    val isVideo = kind == MediaCaptureKind.VIDEO
    val picker = UIImagePickerController()
    picker.sourceType = camera
    picker.mediaTypes = listOf(if (isVideo) MOVIE_TYPE else IMAGE_TYPE)
    if (isVideo) {
      picker.cameraCaptureMode =
        UIImagePickerControllerCameraCaptureMode.UIImagePickerControllerCameraCaptureModeVideo
    }
    val device =
      if (useFrontCamera) {
        UIImagePickerControllerCameraDevice.UIImagePickerControllerCameraDeviceFront
      } else {
        UIImagePickerControllerCameraDevice.UIImagePickerControllerCameraDeviceRear
      }
    if (UIImagePickerController.isCameraDeviceAvailable(device)) picker.cameraDevice = device
    val delegate = CameraDelegate(maxPixels)
    picker.delegate = delegate
    present(picker, delegate)
  }

  private fun recordAudio() {
    MediaCaptureUi.overlay =
      MediaCaptureOverlay.AudioRecording(IosAudioRecorder(IosMediaFiles.newCaptureUrl("m4a"))) {
        result ->
        MediaCaptureUi.overlay = null
        finish(result)
      }
  }

  /** Opens the photo picker when only images or video are accepted, else the document picker. */
  private fun pickExistingFile(accept: String, maxPixels: Int) {
    val types = acceptedMediaTypes(accept)
    val hasImages = types.any { it.startsWith("image/") }
    val hasVideo = types.any { it.startsWith("video/") }
    if (types.all { it.startsWith("image/") || it.startsWith("video/") }) {
      val configuration = PHPickerConfiguration()
      configuration.selectionLimit = 1
      configuration.filter =
        when {
          hasImages && hasVideo ->
            PHPickerFilter.anyFilterMatchingSubfilters(
              listOf(PHPickerFilter.imagesFilter, PHPickerFilter.videosFilter)
            )
          hasVideo -> PHPickerFilter.videosFilter
          else -> PHPickerFilter.imagesFilter
        }
      val delegate = PhotoPickerDelegate(maxPixels)
      val picker = PHPickerViewController(configuration = configuration)
      picker.delegate = delegate
      present(picker, delegate)
    } else {
      val contentTypes = types.mapNotNull { contentTypeFor(it) }.ifEmpty { listOf(UTTypeItem) }
      val delegate = DocumentPickerDelegate(maxPixels)
      // As a copy: the app reads the file from its own sandbox and deletes it afterwards.
      val picker =
        UIDocumentPickerViewController(forOpeningContentTypes = contentTypes, asCopy = true)
      picker.delegate = delegate
      present(picker, delegate)
    }
  }

  private fun contentTypeFor(mediaType: String): UTType? =
    when (mediaType) {
      "*/*" -> UTTypeItem
      "image/*" -> UTTypeImage
      "video/*" -> UTTypeMovie
      "audio/*" -> UTTypeAudio
      else -> UTType.typeWithMIMEType(mediaType)
    }

  private fun present(picker: UIViewController, delegate: NSObject) {
    val presenter = topViewController()
    if (presenter == null) {
      finish(MediaCaptureFailures.unavailable("No view controller to present the picker from."))
      return
    }
    activeDelegate = delegate
    presenter.presentViewController(picker, animated = true, completion = null)
  }

  internal fun topViewController(): UIViewController? {
    val application = UIApplication.sharedApplication
    val window = application.keyWindow ?: application.windows.firstOrNull() as? UIWindow
    var top = window?.rootViewController
    while (true) {
      top = top?.presentedViewController ?: break
    }
    return top
  }

  const val IMAGE_TYPE = "public.image"
  const val MOVIE_TYPE = "public.movie"
}

/** Receives the photo or video the system camera captured. */
private class CameraDelegate(private val maxPixels: Int) :
  NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {
  override fun imagePickerController(
    picker: UIImagePickerController,
    didFinishPickingMediaWithInfo: Map<Any?, *>,
  ) {
    val image = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage
    val movie = didFinishPickingMediaWithInfo[UIImagePickerControllerMediaURL] as? NSURL
    picker.dismissViewControllerAnimated(true, completion = null)
    when {
      image != null ->
        IosMediaCapture.finishWithFile { IosMediaFiles.encodeJpeg(image, maxPixels, "photo.jpg") }
      movie != null ->
        IosMediaCapture.finishWithFile {
          // The camera recorded into the app's temporary directory.
          IosMediaFiles.import(movie, maxPixels, isOurs = true)
        }
      else -> IosMediaCapture.finish(MediaCaptureFailures.unreadable())
    }
  }

  override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
    picker.dismissViewControllerAnimated(true, completion = null)
    IosMediaCapture.finish(PlatformPickResult.Cancelled)
  }
}

/** Receives the photo or video picked from the photo library. */
private class PhotoPickerDelegate(private val maxPixels: Int) :
  NSObject(), PHPickerViewControllerDelegateProtocol {
  override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
    picker.dismissViewControllerAnimated(true, completion = null)
    val provider = (didFinishPicking.firstOrNull() as? PHPickerResult)?.itemProvider
    if (provider == null) {
      IosMediaCapture.finish(PlatformPickResult.Cancelled)
      return
    }
    val type =
      if (provider.hasItemConformingToTypeIdentifier(IosMediaCapture.MOVIE_TYPE)) {
        IosMediaCapture.MOVIE_TYPE
      } else {
        IosMediaCapture.IMAGE_TYPE
      }
    provider.loadFileRepresentationForTypeIdentifier(type) { url, _ ->
      // Called on a background queue; the file exists only until this returns.
      val file = url?.let { IosMediaFiles.import(it, maxPixels, isOurs = false) }
      IosMediaCapture.onMain {
        IosMediaCapture.finish(
          file?.let { PlatformPickResult.Picked(it) } ?: MediaCaptureFailures.unreadable()
        )
      }
    }
  }
}

/** Receives the file picked from the Files app. */
private class DocumentPickerDelegate(private val maxPixels: Int) :
  NSObject(), UIDocumentPickerDelegateProtocol {
  override fun documentPicker(
    controller: UIDocumentPickerViewController,
    didPickDocumentsAtURLs: List<*>,
  ) {
    val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL
    if (url == null) {
      IosMediaCapture.finish(PlatformPickResult.Cancelled)
      return
    }
    // The picker made this copy for the app.
    IosMediaCapture.finishWithFile { IosMediaFiles.import(url, maxPixels, isOurs = true) }
  }

  override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
    IosMediaCapture.finish(PlatformPickResult.Cancelled)
  }
}
