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
package org.openforis.collectone.core.proto

import com.google.type.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.openforis.collectone.core.proto.ProtoColors.toArgb
import org.openforis.collectone.core.proto.ProtoColors.toArgbOrNone
import org.openforis.collectone.core.proto.ProtoColors.toProtoColor
import org.openforis.collectone.core.proto.ProtoColors.toProtoColorOrNull

class ProtoColorsTest {
  @Test
  fun everyChannelValue_roundTripsExactlyInEveryChannel() {
    for (value in 0L..0xFFL) {
      for (shift in listOf(0, 8, 16, 24)) {
        // The other channels hold a fixed pattern, so a channel leaking into another one shows.
        val argb = (0x5AA5C33CL and (0xFFL shl shift).inv()) or (value shl shift)

        assertEquals(argb, argb.toProtoColor().toArgb(), "value $value at bit $shift")
      }
    }
  }

  @Test
  fun everyChannelValue_roundTripsThroughTheBinaryEncoding() {
    for (value in 0L..0xFFL) {
      val argb = (value shl 24) or (value shl 16) or (value shl 8) or value
      val decoded = Color.ADAPTER.decode(Color.ADAPTER.encode(argb.toProtoColor()))

      assertEquals(argb, decoded.toArgb(), "value $value")
    }
  }

  @Test
  fun toProtoColor_writesChannelsAsFractionsOf255() {
    val color = 0x80FF3300L.toProtoColor()

    assertEquals(Color(red = 1f, green = 51 / 255f, blue = 0f, alpha = 128 / 255f), color)
  }

  @Test
  fun toProtoColor_leavesAlphaUnsetWhenOpaque() {
    assertNull(0xFF2E7D32L.toProtoColor().alpha)
    assertEquals(0f, 0x002E7D32L.toProtoColor().alpha)
  }

  @Test
  fun toArgb_readsAnUnsetAlphaAsOpaque() {
    assertEquals(0xFF000000L, Color().toArgb())
    assertEquals(0xFFFF0000L, Color(red = 1f).toArgb())
  }

  @Test
  fun toArgb_roundsToTheNearestChannelValue() {
    assertEquals(0xFF336699L, Color(red = 0.2f, green = 0.4f, blue = 0.6f).toArgb())
    assertEquals(0xFF010000L, Color(red = 0.0039f).toArgb())
  }

  @Test
  fun toArgb_clampsChannelsOutOfRange() {
    val color = Color(red = 2f, green = -1f, blue = Float.NaN, alpha = 7f)

    assertEquals(0xFFFF0000L, color.toArgb())
  }

  @Test
  fun noColor_isAnUnsetField() {
    assertNull(ProtoColors.NO_COLOR_ARGB.toProtoColorOrNull())
    assertEquals(ProtoColors.NO_COLOR_ARGB, (null as Color?).toArgbOrNone())
  }

  @Test
  fun aSetColor_convertsLikeTheNonNullForms() {
    assertEquals(0xFF2E7D32L.toProtoColor(), 0xFF2E7D32L.toProtoColorOrNull())
    assertEquals(0xFF2E7D32L, 0xFF2E7D32L.toProtoColor().toArgbOrNone())
  }
}
