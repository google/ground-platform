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
package org.openforis.collectone.ui.qr

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import org.openforis.collectone.ui.AppAccentColors

/**
 * A scannable QR code of [payload] ([encodeQrMatrix]), dark on white in both themes, with a quiet
 * zone of [quietZoneModules] modules around it. Size it square with [modifier].
 */
@Composable
fun QrCodeImage(payload: String, modifier: Modifier = Modifier, quietZoneModules: Int = 4) {
  val matrix = remember(payload) { encodeQrMatrix(payload) }
  Canvas(modifier = modifier.background(Color.White)) {
    val cellSize = size.minDimension / (matrix.size + quietZoneModules * 2)
    for (r in matrix.indices) {
      for (c in matrix.indices) {
        if (matrix[r][c]) {
          drawRect(
            color = AppAccentColors.CharcoalInk,
            topLeft = Offset((c + quietZoneModules) * cellSize, (r + quietZoneModules) * cellSize),
            // Slightly oversized, so neighboring modules leave no hairline gaps between them.
            size = Size(cellSize + 0.5f, cellSize + 0.5f),
          )
        }
      }
    }
  }
}
