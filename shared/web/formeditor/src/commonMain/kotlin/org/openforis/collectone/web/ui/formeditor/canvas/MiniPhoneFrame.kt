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
package org.openforis.collectone.web.ui.formeditor.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.openforis.collectone.ui.AppAccentColors

private val PhoneOuterShape = RoundedCornerShape(28.dp)
private val PhoneRimHighlightShape = RoundedCornerShape(27.dp)
private val PhoneScreenShape = RoundedCornerShape(23.5.dp)
private val LeftSideButtonShape = RoundedCornerShape(topStart = 1.5.dp, bottomStart = 1.5.dp)
private val RightSideButtonShape = RoundedCornerShape(topEnd = 1.5.dp, bottomEnd = 1.5.dp)

private val MetallicRimBrush =
  Brush.linearGradient(
    colors =
      listOf(
        AppAccentColors.NeutralGray.copy(alpha = 0.72f),
        AppAccentColors.BezelSlate,
        AppAccentColors.CharcoalInk,
        AppAccentColors.BezelSlate.copy(alpha = 0.85f),
      )
  )

private val SpecularRimBrush =
  Brush.linearGradient(
    colors =
      listOf(
        Color.White.copy(alpha = 0.24f),
        Color.White.copy(alpha = 0.05f),
        Color.White.copy(alpha = 0.14f),
      )
  )

/**
 * Sleek modern smartphone hardware frame (brushed metallic rim, slim concentric bezel, subtle
 * elevation shadow, low-profile side buttons, and compact status bar with clock, camera pill, and
 * signal/Wi-Fi/battery indicators) surrounding a flow-canvas [MiniScreen].
 */
@Composable
internal fun MiniPhoneFrame(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
  val colors = MaterialTheme.colorScheme
  Box(modifier = modifier) {
    // Low-profile side hardware buttons (action/mute + slim volume rocker + power)
    Box(
      modifier =
        Modifier.align(Alignment.TopStart)
          .offset(y = 48.dp)
          .size(width = 1.5.dp, height = 11.dp)
          .clip(LeftSideButtonShape)
          .background(AppAccentColors.BezelSlate)
    )
    Box(
      modifier =
        Modifier.align(Alignment.TopStart)
          .offset(y = 68.dp)
          .size(width = 1.5.dp, height = 22.dp)
          .clip(LeftSideButtonShape)
          .background(AppAccentColors.BezelSlate)
    )
    Box(
      modifier =
        Modifier.align(Alignment.TopStart)
          .offset(y = 95.dp)
          .size(width = 1.5.dp, height = 22.dp)
          .clip(LeftSideButtonShape)
          .background(AppAccentColors.BezelSlate)
    )
    Box(
      modifier =
        Modifier.align(Alignment.TopEnd)
          .offset(y = 78.dp)
          .size(width = 1.5.dp, height = 30.dp)
          .clip(RightSideButtonShape)
          .background(AppAccentColors.BezelSlate)
    )

    // Brushed metallic outer chassis + slim dark edge-to-edge bezel
    Box(
      modifier =
        Modifier.fillMaxSize()
          .padding(horizontal = 1.5.dp)
          .shadow(
            elevation = 6.dp,
            shape = PhoneOuterShape,
            ambientColor = AppAccentColors.CharcoalInk.copy(alpha = 0.28f),
            spotColor = AppAccentColors.CharcoalInk.copy(alpha = 0.34f),
          )
          .clip(PhoneOuterShape)
          .background(AppAccentColors.CharcoalInk)
          .border(1.25.dp, MetallicRimBrush, PhoneOuterShape)
          .padding(1.dp)
          .border(0.6.dp, SpecularRimBrush, PhoneRimHighlightShape)
          .padding(3.5.dp)
    ) {
      Column(modifier = Modifier.fillMaxSize().clip(PhoneScreenShape).background(colors.surface)) {
        MiniPhoneStatusBar()
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) { content() }
      }
    }
  }
}

@Composable
private fun MiniPhoneStatusBar() {
  val colors = MaterialTheme.colorScheme
  ScaledFontDensity(scale = 0.80f) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .background(colors.surface)
          .padding(start = 14.dp, end = 12.dp, top = 5.dp, bottom = 3.5.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "09:41",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = colors.onSurface,
        maxLines = 1,
      )
      Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
        Box(
          modifier =
            Modifier.width(34.dp)
              .height(9.dp)
              .clip(CircleShape)
              .background(AppAccentColors.BezelNotchInk)
              .border(0.5.dp, colors.outlineVariant.copy(alpha = 0.35f), CircleShape)
        ) {
          Box(
            modifier =
              Modifier.align(Alignment.CenterEnd)
                .padding(end = 3.dp)
                .size(4.dp)
                .clip(CircleShape)
                .background(AppAccentColors.CharcoalInk)
                .border(0.6.dp, AppAccentColors.BezelSlate, CircleShape)
          )
        }
      }
      MiniPhoneStatusIcons(tint = colors.onSurface)
    }
  }
}

@Composable
private fun MiniPhoneStatusIcons(tint: Color) {
  Canvas(modifier = Modifier.width(31.dp).height(9.dp)) {
    drawSignalBars(tint)
    drawWifiIndicator(tint)
    drawBatteryIndicator(tint)
  }
}

private fun DrawScope.drawSignalBars(tint: Color) {
  val barWidth = 1.4.dp.toPx()
  val barGap = 0.9.dp.toPx()
  val heights = floatArrayOf(0.35f, 0.55f, 0.75f, 0.95f)
  val baseY = size.height * 0.9f
  val maxH = size.height * 0.8f
  heights.forEachIndexed { idx, fraction ->
    val h = maxH * fraction
    val x = idx * (barWidth + barGap)
    drawRoundRect(
      color = tint,
      topLeft = Offset(x, baseY - h),
      size = Size(barWidth, h),
      cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
    )
  }
}

private fun DrawScope.drawWifiIndicator(tint: Color) {
  val stroke = 0.9.dp.toPx()
  val centerX = 13.dp.toPx()
  val dotY = size.height * 0.82f
  drawCircle(color = tint, radius = 0.75.dp.toPx(), center = Offset(centerX, dotY))
  listOf(2.4.dp.toPx(), 4.2.dp.toPx()).forEach { r ->
    drawArc(
      color = tint,
      startAngle = 225f,
      sweepAngle = 90f,
      useCenter = false,
      topLeft = Offset(centerX - r, dotY - r),
      size = Size(r * 2f, r * 2f),
      style = Stroke(width = stroke, cap = StrokeCap.Round),
    )
  }
}

private fun DrawScope.drawBatteryIndicator(tint: Color) {
  val bodyLeft = 18.5.dp.toPx()
  val bodyTop = size.height * 0.18f
  val bodyWidth = 10.dp.toPx()
  val bodyHeight = size.height * 0.68f
  val radius = 1.5.dp.toPx()
  val stroke = 0.85.dp.toPx()
  drawRoundRect(
    color = tint.copy(alpha = 0.65f),
    topLeft = Offset(bodyLeft, bodyTop),
    size = Size(bodyWidth, bodyHeight),
    cornerRadius = CornerRadius(radius, radius),
    style = Stroke(width = stroke),
  )
  val inset = 1.2.dp.toPx()
  drawRoundRect(
    color = tint,
    topLeft = Offset(bodyLeft + inset, bodyTop + inset),
    size = Size((bodyWidth - inset * 2f) * 0.85f, bodyHeight - inset * 2f),
    cornerRadius = CornerRadius(radius * 0.5f, radius * 0.5f),
  )
  val nubHeight = bodyHeight * 0.44f
  drawRoundRect(
    color = tint.copy(alpha = 0.65f),
    topLeft = Offset(bodyLeft + bodyWidth + 0.5.dp.toPx(), bodyTop + (bodyHeight - nubHeight) / 2f),
    size = Size(1.1.dp.toPx(), nubHeight),
    cornerRadius = CornerRadius(0.55.dp.toPx(), 0.55.dp.toPx()),
  )
}
