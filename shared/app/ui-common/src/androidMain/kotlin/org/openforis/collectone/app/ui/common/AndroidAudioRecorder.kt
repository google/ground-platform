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

import android.content.Context
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Records the microphone into [file] as AAC audio in an MPEG-4 container (`audio/mp4`), the format
 * Android, iOS, and browsers all play. [file] becomes the content of the recording that [stop]
 * returns; if there is none, the caller deletes it. Requires the `RECORD_AUDIO` permission.
 */
internal class AndroidAudioRecorder(private val context: Context, private val file: File) :
  PlatformAudioRecorder {
  private var recorder: MediaRecorder? = null

  override fun start(): Boolean {
    val recorder = newRecorder()
    return try {
      recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
      recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
      recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
      recorder.setAudioSamplingRate(SAMPLE_RATE_HZ)
      recorder.setAudioEncodingBitRate(BIT_RATE_BPS)
      recorder.setOutputFile(file.path)
      recorder.prepare()
      recorder.start()
      this.recorder = recorder
      true
    } catch (_: IOException) {
      recorder.release()
      false
    } catch (_: IllegalStateException) {
      // The microphone is in use by another app, or unavailable.
      recorder.release()
      false
    }
  }

  override suspend fun stop(): PickedMediaFile? {
    val recorder = this.recorder ?: return null
    this.recorder = null
    val isStopped =
      try {
        recorder.stop()
        true
      } catch (_: IllegalStateException) {
        false
      } catch (_: RuntimeException) {
        // MediaRecorder reports a recording stopped before any audio arrived this way.
        false
      } finally {
        recorder.release()
      }
    if (!isStopped) return null
    return withContext(Dispatchers.IO) {
      try {
        AndroidMediaFiles.import(
          context,
          Uri.fromFile(file),
          maxPixels = 0,
          knownMimeType = AUDIO_MIME_TYPE,
          capturedInto = file,
        )
      } catch (_: IOException) {
        null
      }
    }
  }

  override fun cancel() {
    val recorder = this.recorder ?: return
    this.recorder = null
    try {
      recorder.stop()
    } catch (_: IllegalStateException) {
      // Nothing was being recorded.
    } catch (_: RuntimeException) {
      // Stopped before any audio arrived; there is nothing to discard.
    } finally {
      recorder.release()
    }
  }

  private fun newRecorder(): MediaRecorder =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      MediaRecorder(context)
    } else {
      @Suppress("DEPRECATION") MediaRecorder()
    }

  private companion object {
    const val AUDIO_MIME_TYPE = "audio/mp4"
    const val SAMPLE_RATE_HZ = 44_100
    const val BIT_RATE_BPS = 96_000
  }
}
