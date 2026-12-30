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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import org.openforis.collectone.core.forms.media.MediaCaptureKind

// Material Symbols path data (Apache 2.0), inlined because `material-icons-core` omits these.
private fun materialIcon(name: String, pathData: String): ImageVector =
  ImageVector.Builder(
      name = name,
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    )
    .addPath(
      pathData = PathParser().parsePathString(pathData).toNodes(),
      fill = SolidColor(Color.Black),
    )
    .build()

private val CameraIcon: ImageVector by lazy {
  materialIcon(
    "App.Camera",
    "M12,12m-3.2,0a3.2,3.2 0,1 1,6.4 0a3.2,3.2 0,1 1,-6.4 0" +
      "M9,2L7.17,4H4c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V6" +
      "c0,-1.1 -0.9,-2 -2,-2h-3.17L15,2H9zM12,17c-2.76,0 -5,-2.24 -5,-5s2.24,-5 5,-5 5,2.24 5,5" +
      " -2.24,5 -5,5z",
  )
}

private val VideocamIcon: ImageVector by lazy {
  materialIcon(
    "App.Videocam",
    "M17,10.5V7c0,-0.55 -0.45,-1 -1,-1H4c-0.55,0 -1,0.45 -1,1v10c0,0.55 0.45,1 1,1h12" +
      "c0.55,0 1,-0.45 1,-1v-3.5l4,4v-11l-4,4z",
  )
}

private val MicIcon: ImageVector by lazy {
  materialIcon(
    "App.Mic",
    "M12,14c1.66,0 2.99,-1.34 2.99,-3L15,5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v6" +
      "c0,1.66 1.34,3 3,3zM17.3,11c0,3 -2.54,5.1 -5.3,5.1S6.7,14 6.7,11H5c0,3.41 2.72,6.23 6,6.72" +
      "V21h2v-3.28c3.28,-0.48 6,-3.3 6,-6.72h-1.7z",
  )
}

private val AttachFileIcon: ImageVector by lazy {
  materialIcon(
    "App.AttachFile",
    "M16.5,6v11.5c0,2.21 -1.79,4 -4,4s-4,-1.79 -4,-4V5c0,-1.38 1.12,-2.5 2.5,-2.5" +
      "s2.5,1.12 2.5,2.5v10.5c0,0.55 -0.45,1 -1,1s-1,-0.45 -1,-1V6H10v9.5c0,1.38 1.12,2.5 2.5,2.5" +
      "s2.5,-1.12 2.5,-2.5V5c0,-2.21 -1.79,-4 -4,-4S7,2.79 7,5v12.5c0,3.04 2.46,5.5 5.5,5.5" +
      "s5.5,-2.46 5.5,-5.5V6h-1.5z",
  )
}

/** Padlock icon marking a capture-only media question. */
val LockIcon: ImageVector by lazy {
  materialIcon(
    "App.Lock",
    "M18,8h-1V6c0,-2.76 -2.24,-5 -5,-5S7,3.24 7,6v2H6c-1.1,0 -2,0.9 -2,2v10c0,1.1 0.9,2 2,2h12" +
      "c1.1,0 2,-0.9 2,-2V10c0,-1.1 -0.9,-2 -2,-2zM12,17c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2 2,0.9 2,2" +
      " -0.9,2 -2,2zM15.1,8H8.9V6c0,-1.71 1.39,-3.1 3.1,-3.1 1.71,0 3.1,1.39 3.1,3.1v2z",
  )
}

/** Material Symbols icon for [kind] (camera, videocam, microphone, or attachment). */
fun mediaKindIcon(kind: MediaCaptureKind): ImageVector =
  when (kind) {
    MediaCaptureKind.PHOTO -> CameraIcon
    MediaCaptureKind.VIDEO -> VideocamIcon
    MediaCaptureKind.AUDIO -> MicIcon
    MediaCaptureKind.FILE -> AttachFileIcon
  }
