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
package org.openforis.collectone.app.ui.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import okio.ByteString.Companion.encodeUtf8
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_media_camera_blocked
import org.openforis.collectone.app.resources.app_media_capture_unavailable
import org.openforis.collectone.core.forms.media.InMemoryMediaContent
import org.openforis.collectone.core.forms.media.MediaCapture
import org.openforis.collectone.core.forms.media.MediaCaptureKind
import org.openforis.collectone.core.forms.media.MediaCaptureSpec
import org.openforis.collectone.core.forms.ui.FormUiText
import org.openforis.collectone.core.forms.ui.MediaCaptureRequest
import org.openforis.collectone.core.forms.ui.MediaCaptureResult
import org.openforis.collectone.core.forms.ui.MediaCaptureSource
import org.openforis.collectone.core.forms.ui.SimulatedMediaCaptureHandler

class MediaCaptureTest {

  @Test
  fun browserPickResult_mapsBridgeCallbackArguments() {
    assertEquals(PlatformPickResult.Cancelled, browserPickResult("", "", "", -1.0, -1.0, -1.0, ""))
    assertEquals(
      PlatformPickResult.Failed("Could not read a.jpg"),
      browserPickResult("", "", "", -1.0, -1.0, -1.0, "Could not read a.jpg"),
    )
    val picked =
      assertIs<PlatformPickResult.Picked>(
        browserPickResult("clip.webm", "video/webm", "aGk=", 4200.0, 1280.0, 720.0, "")
      )
    assertEquals(4200L, picked.file.durationMillis)
    assertEquals(1280, picked.file.widthPx)
    val audio =
      assertIs<PlatformPickResult.Picked>(
        browserPickResult("a.m4a", "audio/mp4", "aGk=", 900.0, -1.0, -1.0, "")
      )
    assertNull(audio.file.widthPx)
  }

  @Test
  fun browserPickResult_decodesTheBase64Content() {
    val picked =
      assertIs<PlatformPickResult.Picked>(
        browserPickResult("leaf.jpg", "image/jpeg", "aGk=", -1.0, 640.0, 480.0, "")
      )
    assertEquals("hi".encodeUtf8(), picked.file.content.readByteString())
    assertEquals(
      PlatformPickResult.Failed("Couldn't read leaf.jpg."),
      browserPickResult("leaf.jpg", "image/jpeg", "%%% not base64 %%%", -1.0, 640.0, 480.0, ""),
    )
  }

  @Test
  fun handler_withoutAPlatformBridge_answersWithItsFallback() {
    val handler =
      PlatformMediaCaptureHandler(
        fallback = SimulatedMediaCaptureHandler(),
        pickerAvailable = false,
        liveAvailable = false,
      )
    assertTrue(handler.supports(MediaCaptureKind.AUDIO, MediaCaptureSource.CAPTURE))
    var result: MediaCaptureResult? = null
    handler.launch(
      MediaCaptureRequest(
        fieldPath = "/data/farmer_interview_audio",
        spec = MediaCaptureSpec(kind = MediaCaptureKind.AUDIO, acceptedMediaType = "audio/*"),
        source = MediaCaptureSource.CAPTURE,
        suggestedFileName = "farmer_interview_audio_1.m4a",
      )
    ) {
      result = it
    }
    val captured = assertIs<MediaCaptureResult.Captured>(result)
    assertEquals("audio/mp4", captured.attachment.mimeType)
  }

  @Test
  fun handler_withoutAPlatformBridgeOrFallback_failsRatherThanSimulating() {
    // The Android and iOS apps: placeholder bytes must never be attached to a real record.
    val handler =
      PlatformMediaCaptureHandler(fallback = null, pickerAvailable = false, liveAvailable = false)
    for (kind in MediaCaptureKind.entries) {
      assertFalse(handler.supports(kind, MediaCaptureSource.CAPTURE))
      assertFalse(handler.supports(kind, MediaCaptureSource.EXISTING_FILE))
    }
    var result: MediaCaptureResult? = null
    handler.launch(photoRequest()) { result = it }
    val failed = assertIs<MediaCaptureResult.Failed>(result)
    assertEquals(
      FormUiText.Resource(Res.string.app_media_capture_unavailable),
      failed.localizedMessage,
    )
  }

  @Test
  fun handler_onAndroidAndIos_capturesAndPicksThroughTheNativeBridge() {
    // What the Android and iOS actuals report: a picker bridge that also captures, no overlay.
    val native = FakePickers(PlatformPickResult.Cancelled, prefersFileInput = true, live = false)
    for (kind in listOf(MediaCaptureKind.PHOTO, MediaCaptureKind.VIDEO, MediaCaptureKind.AUDIO)) {
      assertTrue(native.handler.supports(kind, MediaCaptureSource.CAPTURE))
      assertTrue(native.handler.supports(kind, MediaCaptureSource.EXISTING_FILE))
    }
    assertFalse(native.handler.supports(MediaCaptureKind.FILE, MediaCaptureSource.CAPTURE))
    assertTrue(native.handler.supports(MediaCaptureKind.FILE, MediaCaptureSource.EXISTING_FILE))

    native.launch(photoRequest(maxPixels = 1024))
    native.launch(photoRequest(preferFrontCamera = true))
    native.launch(photoRequest(source = MediaCaptureSource.EXISTING_FILE))
    assertEquals(
      listOf(
        "picker image/* capture=environment maxPixels=1024",
        "picker image/* capture=user maxPixels=0",
        "picker image/* capture= maxPixels=0",
      ),
      native.opened,
    )
  }

  @Test
  fun localizedFailureOfTheBridge_reachesTheQuestion() {
    val blocked = MediaCaptureFailures.blocked(MediaCapturePermission.CAMERA)

    val failed = assertIs<MediaCaptureResult.Failed>(FakePickers(blocked).launch(photoRequest()))

    assertEquals(blocked.message, failed.message)
    assertEquals(FormUiText.Resource(Res.string.app_media_camera_blocked), failed.localizedMessage)
  }

  @Test
  fun permissionFailures_differByPermissionAndByWhetherTheAppMayAskAgain() {
    val failures =
      MediaCapturePermission.entries.flatMap {
        listOf(MediaCaptureFailures.denied(it), MediaCaptureFailures.blocked(it))
      }
    assertEquals(failures.size, failures.map { it.localizedMessage }.toSet().size)
    assertTrue(failures.none { it.localizedMessage == null })
  }

  @Test
  fun isPermissionBlocked_tellsAFinalDenialFromADeclinedOrDismissedRequest() {
    // Declined for the first time: the system now recommends a rationale.
    assertFalse(isPermissionBlocked(false, showRationaleAfter = true, promptMillis = 3_000))
    // Declined again after the rationale: the app may ask once more.
    assertFalse(isPermissionBlocked(true, showRationaleAfter = true, promptMillis = 3_000))
    // The first request was dismissed without an answer.
    assertFalse(isPermissionBlocked(false, showRationaleAfter = false, promptMillis = 3_000))
    // Declined for good ("Don't ask again", or the second denial on Android 11+).
    assertTrue(isPermissionBlocked(true, showRationaleAfter = false, promptMillis = 3_000))
    // Already blocked: the system answered without showing its dialog.
    assertTrue(isPermissionBlocked(false, showRationaleAfter = false, promptMillis = 20))
  }

  @Test
  fun fitWithinMaxPixels_downscalesTheLongEdgeAndKeepsProportions() {
    assertEquals(1024 to 768, fitWithinMaxPixels(4000, 3000, maxPixels = 1024))
    assertEquals(768 to 1024, fitWithinMaxPixels(3000, 4000, maxPixels = 1024))
    assertEquals(1024 to 1024, fitWithinMaxPixels(2048, 2048, maxPixels = 1024))
    // Rounded to the nearest pixel, and never to nothing.
    assertEquals(1000 to 667, fitWithinMaxPixels(3000, 2000, maxPixels = 1000))
    assertEquals(100 to 1, fitWithinMaxPixels(10_000, 10, maxPixels = 100))
  }

  @Test
  fun fitWithinMaxPixels_neverUpscalesAndIgnoresNoLimit() {
    assertEquals(800 to 600, fitWithinMaxPixels(800, 600, maxPixels = 1024))
    assertEquals(1024 to 600, fitWithinMaxPixels(1024, 600, maxPixels = 1024))
    assertEquals(4000 to 3000, fitWithinMaxPixels(4000, 3000, maxPixels = 0))
  }

  @Test
  fun acceptedMediaTypes_splitsAnAcceptList() {
    assertEquals(listOf("image/*"), acceptedMediaTypes("image/*"))
    assertEquals(listOf("image/png", "image/jpeg"), acceptedMediaTypes(" image/PNG , image/jpeg,"))
    assertEquals(listOf("*/*"), acceptedMediaTypes("  "))
  }

  @Test
  fun formatRecordingTime_showsMinutesAndSeconds() {
    assertEquals("0:00", formatRecordingTime(0))
    assertEquals("0:09", formatRecordingTime(9_999))
    assertEquals("1:05", formatRecordingTime(65_000))
    assertEquals("61:00", formatRecordingTime(3_660_000))
  }

  @Test
  fun chooseCapturePath_neverDegradesCaptureToFilePicker() {
    val capture = MediaCaptureSource.CAPTURE
    val existing = MediaCaptureSource.EXISTING_FILE
    val photo = MediaCaptureKind.PHOTO

    // Mobile browser: HTML Media Capture opens the native camera.
    assertEquals(
      CapturePath.FILE_INPUT_CAPTURE,
      chooseCapturePath(capture, photo, prefersFileInput = true, liveAvailable = true, true),
    )
    // Desktop browser with getUserMedia: in-page live overlay.
    assertEquals(
      CapturePath.LIVE_CAPTURE,
      chooseCapturePath(capture, photo, prefersFileInput = false, liveAvailable = true, true),
    )
    // Desktop browser without getUserMedia: fail rather than open a file picker.
    assertEquals(
      CapturePath.UNAVAILABLE,
      chooseCapturePath(capture, photo, prefersFileInput = false, liveAvailable = false, true),
    )
    // Mobile UA but no picker bridge at all: live capture if possible.
    assertEquals(
      CapturePath.LIVE_CAPTURE,
      chooseCapturePath(capture, photo, prefersFileInput = true, liveAvailable = true, false),
    )
    // Generic files are never captured live.
    assertEquals(
      CapturePath.UNAVAILABLE,
      chooseCapturePath(capture, MediaCaptureKind.FILE, false, liveAvailable = true, true),
    )
    // Existing files always go through the picker when one exists.
    for (kind in MediaCaptureKind.entries) {
      assertEquals(
        CapturePath.FILE_PICKER,
        chooseCapturePath(existing, kind, prefersFileInput = false, liveAvailable = false, true),
      )
      assertEquals(
        CapturePath.UNAVAILABLE,
        chooseCapturePath(existing, kind, prefersFileInput = true, liveAvailable = true, false),
      )
    }
  }

  @Test
  fun handler_supportsReflectsCapturePaths() {
    val desktopNoCamera =
      PlatformMediaCaptureHandler(
        pickerAvailable = true,
        liveAvailable = false,
        prefersFileInput = false,
      )
    assertFalse(desktopNoCamera.supports(MediaCaptureKind.PHOTO, MediaCaptureSource.CAPTURE))
    assertTrue(desktopNoCamera.supports(MediaCaptureKind.PHOTO, MediaCaptureSource.EXISTING_FILE))

    val desktopWithCamera =
      PlatformMediaCaptureHandler(
        pickerAvailable = true,
        liveAvailable = true,
        prefersFileInput = false,
      )
    assertTrue(desktopWithCamera.supports(MediaCaptureKind.VIDEO, MediaCaptureSource.CAPTURE))
    assertFalse(desktopWithCamera.supports(MediaCaptureKind.FILE, MediaCaptureSource.CAPTURE))
    assertTrue(desktopWithCamera.supports(MediaCaptureKind.FILE, MediaCaptureSource.EXISTING_FILE))

    val mobile =
      PlatformMediaCaptureHandler(
        pickerAvailable = true,
        liveAvailable = false,
        prefersFileInput = true,
      )
    assertTrue(mobile.supports(MediaCaptureKind.AUDIO, MediaCaptureSource.CAPTURE))
  }

  @Test
  fun handler_failsCaptureOnlyRequestWhenBrowserCannotCapture() {
    val handler =
      PlatformMediaCaptureHandler(
        pickerAvailable = true,
        liveAvailable = false,
        prefersFileInput = false,
      )
    var result: MediaCaptureResult? = null
    handler.launch(
      MediaCaptureRequest(
        fieldPath = "/data/leaf_voucher_photo",
        spec =
          MediaCaptureSpec(
            kind = MediaCaptureKind.PHOTO,
            acceptedMediaType = "image/*",
            requireNewCapture = true,
          ),
        source = MediaCaptureSource.CAPTURE,
        suggestedFileName = "leaf_voucher_photo_1.jpg",
      )
    ) {
      result = it
    }
    val failed = assertIs<MediaCaptureResult.Failed>(result)
    assertEquals("This browser can't capture a photo directly.", failed.message)
  }

  @Test
  fun pickedFile_becomesAnAttachmentNamedByItsQuestionAndCaptureTime() {
    val picker = FakePickers(picked(fileName = "image.jpg", mimeType = "image/jpeg"))

    val captured = assertIs<MediaCaptureResult.Captured>(picker.launch(photoRequest()))

    assertEquals(
      MediaCapture.generateFileName("/data/leaf_photo", "image/jpeg", NOW_MILLIS),
      captured.attachment.fileName,
    )
    assertEquals(NOW_MILLIS, captured.attachment.capturedAtEpochMillis)
    assertEquals(640, captured.attachment.widthPx)
  }

  @Test
  fun pickedFileWithoutAType_isTypedByItsFileName() {
    val picker = FakePickers(picked(fileName = "leaf.png", mimeType = ""))

    val captured = assertIs<MediaCaptureResult.Captured>(picker.launch(photoRequest()))

    assertEquals("image/png", captured.attachment.mimeType)
  }

  @Test
  fun pickedFileOfTheWrongKind_isRejected() {
    val picker = FakePickers(picked(fileName = "notes.txt", mimeType = "text/plain"))

    val failed = assertIs<MediaCaptureResult.Failed>(picker.launch(photoRequest()))

    assertEquals("notes.txt isn't a photo (text/plain).", failed.message)
  }

  @Test
  fun pickedFile_isAttachedByteForByte() {
    val picker = FakePickers(picked(fileName = "leaf.jpg", content = "raw jpeg bytes"))

    val captured = assertIs<MediaCaptureResult.Captured>(picker.launch(photoRequest()))

    assertEquals("raw jpeg bytes".encodeUtf8(), captured.attachment.bytes)
  }

  @Test
  fun cancelledAndFailedPicks_areReportedAsSuch() {
    assertEquals(
      MediaCaptureResult.Cancelled,
      FakePickers(PlatformPickResult.Cancelled).launch(photoRequest()),
    )
    assertEquals(
      MediaCaptureResult.Failed("Camera busy"),
      FakePickers(PlatformPickResult.Failed("Camera busy")).launch(photoRequest()),
    )
  }

  @Test
  fun eachCapturePath_opensItsPlatformSurfaceWithTheRequestedCamera() {
    val mobile = FakePickers(PlatformPickResult.Cancelled, prefersFileInput = true)
    mobile.launch(photoRequest(preferFrontCamera = true))
    mobile.launch(photoRequest(source = MediaCaptureSource.EXISTING_FILE))
    assertEquals(
      listOf("picker image/* capture=user maxPixels=0", "picker image/* capture= maxPixels=0"),
      mobile.opened,
    )

    val desktop = FakePickers(PlatformPickResult.Cancelled, prefersFileInput = false)
    desktop.launch(photoRequest(maxPixels = 1024))
    assertEquals(listOf("live PHOTO facing=environment maxPixels=1024"), desktop.opened)
  }

  /** A platform whose picker and live capture record what they open and return [result]. */
  private class FakePickers(
    private val result: PlatformPickResult,
    prefersFileInput: Boolean = false,
    live: Boolean = true,
  ) {
    val opened = mutableListOf<String>()
    val handler =
      PlatformMediaCaptureHandler(
        pickerAvailable = true,
        liveAvailable = live,
        prefersFileInput = prefersFileInput,
        clock =
          object : Clock {
            override fun now() = Instant.fromEpochMilliseconds(NOW_MILLIS)
          },
        openPicker = { accept, capture, maxPixels, onResult ->
          opened += "picker $accept capture=$capture maxPixels=$maxPixels"
          onResult(result)
        },
        openLiveCapture = { kind, facing, maxPixels, onResult ->
          opened += "live $kind facing=$facing maxPixels=$maxPixels"
          onResult(result)
        },
      )

    fun launch(request: MediaCaptureRequest): MediaCaptureResult? {
      var delivered: MediaCaptureResult? = null
      handler.launch(request) { delivered = it }
      return delivered
    }
  }

  private fun photoRequest(
    source: MediaCaptureSource = MediaCaptureSource.CAPTURE,
    preferFrontCamera: Boolean = false,
    maxPixels: Int? = null,
  ) =
    MediaCaptureRequest(
      fieldPath = "/data/leaf_photo",
      spec =
        MediaCaptureSpec(
          kind = MediaCaptureKind.PHOTO,
          acceptedMediaType = "image/*",
          maxPixels = maxPixels,
          preferFrontCamera = preferFrontCamera,
        ),
      source = source,
      suggestedFileName = "leaf_photo_1.jpg",
    )

  private fun picked(fileName: String, mimeType: String = "image/jpeg", content: String = "hi") =
    PlatformPickResult.Picked(
      PickedMediaFile(
        fileName = fileName,
        mimeType = mimeType,
        content = InMemoryMediaContent(content.encodeUtf8()),
        durationMillis = null,
        widthPx = 640,
        heightPx = 480,
      )
    )

  private companion object {
    const val NOW_MILLIS = 1_767_225_600_000L
  }
}
