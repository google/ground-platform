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

import androidx.compose.ui.graphics.ImageBitmap
import org.openforis.collectone.app.domain.model.CapturedScreenshot

/** Decodes compressed screenshot bytes into an [ImageBitmap] for preview in feedback UI. */
expect fun decodeScreenshotBitmap(bytes: ByteArray): ImageBitmap?

/**
 * Encodes a Compose [ImageBitmap] (captured from a host's [GraphicsLayer]) into a compressed
 * [CapturedScreenshot] when a native platform window capture is not used (such as on Wasm or
 * Desktop JVM).
 */
expect fun encodeScreenshotBitmap(bitmap: ImageBitmap): CapturedScreenshot?

internal const val MAX_SCREENSHOT_DIMENSION_PX = 1440
internal const val SCREENSHOT_JPEG_QUALITY = 80
