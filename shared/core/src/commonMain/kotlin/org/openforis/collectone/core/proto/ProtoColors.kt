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
import kotlin.math.roundToInt

/**
 * Converts between the `google.type.Color` of the proto messages and the packed ARGB `Long`
 * (`0xAARRGGBB`) the clients keep in memory.
 *
 * Each 8-bit channel `n` is written as `n / 255f` and read back by rounding, so every channel value
 * round-trips exactly. An opaque color leaves `alpha` unset, which `google.type.Color` defines as
 * opaque.
 */
public object ProtoColors {
  /** The ARGB value the clients use for "no color set"; its proto form is an unset field. */
  public const val NO_COLOR_ARGB: Long = 0L

  /** This color as a packed ARGB `Long`; an unset `alpha` reads as opaque. */
  public fun Color.toArgb(): Long =
    (channel(alpha ?: 1f) shl ALPHA_SHIFT) or
      (channel(red) shl RED_SHIFT) or
      (channel(green) shl GREEN_SHIFT) or
      channel(blue)

  /** This packed ARGB `Long` as a proto color; `alpha` stays unset when it is opaque. */
  public fun Long.toProtoColor(): Color {
    val alpha = byteAt(ALPHA_SHIFT)
    return Color(
      red = byteAt(RED_SHIFT) / CHANNEL_MAX,
      green = byteAt(GREEN_SHIFT) / CHANNEL_MAX,
      blue = byteAt(0) / CHANNEL_MAX,
      alpha = if (alpha == OPAQUE) null else alpha / CHANNEL_MAX,
    )
  }

  /** This color as a packed ARGB `Long`, or [NO_COLOR_ARGB] when the field is unset. */
  public fun Color?.toArgbOrNone(): Long = this?.toArgb() ?: NO_COLOR_ARGB

  /** This packed ARGB `Long` as a proto color, or `null` (unset) when it is [NO_COLOR_ARGB]. */
  public fun Long.toProtoColorOrNull(): Color? = if (this == NO_COLOR_ARGB) null else toProtoColor()

  private fun Long.byteAt(shift: Int): Int = ((this ushr shift) and BYTE_MASK).toInt()

  /** The 8-bit value of the channel [value] in `[0, 1]`; out-of-range values are clamped. */
  private fun channel(value: Float): Long =
    if (value.isNaN()) 0L else (value * CHANNEL_MAX).roundToInt().coerceIn(0, OPAQUE).toLong()

  private const val ALPHA_SHIFT = 24
  private const val RED_SHIFT = 16
  private const val GREEN_SHIFT = 8
  private const val BYTE_MASK = 0xFFL
  private const val OPAQUE = 0xFF
  private const val CHANNEL_MAX = 255f
}
