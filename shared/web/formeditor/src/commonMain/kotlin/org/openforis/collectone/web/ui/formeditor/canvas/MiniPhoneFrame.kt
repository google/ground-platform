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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.openforis.collectone.ui.AppAccentColors

private val PhoneOuterShape = RoundedCornerShape(26.dp)
private val PhoneRimHighlightShape = RoundedCornerShape(24.5.dp)
private val PhoneScreenShape = RoundedCornerShape(20.dp)
private val LeftSideButtonShape = RoundedCornerShape(topStart = 2.dp, bottomStart = 2.dp)
private val RightSideButtonShape = RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp)

/**
 * Miniature smartphone hardware frame (metallic side buttons, concentric charcoal bezel, status bar
 * with clock, camera pill, and signal/Wi-Fi/battery indicators) surrounding a flow-canvas
 * [MiniScreen].
 */
@Composable
internal fun MiniPhoneFrame(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
  val colors = MaterialTheme.colorScheme
  Box(modifier = modifier) {
    // Left side hardware buttons (mute toggle + volume rocker)
    Box(
      modifier =
        Modifier.align(Alignment.TopStart)
          .offset(y = 44.dp)
          .size(width = 2.dp, height = 14.dp)
          .clip(LeftSideButtonShape)
          .background(AppAccentColors.BezelSlate)
    )
    Box(
      modifier =
        Modifier.align(Alignment.TopStart)
          .offset(y = 66.dp)
          .size(width = 2.dp, height = 24.dp)
          .clip(LeftSideButtonShape)
          .background(AppAccentColors.BezelSlate)
    )
    Box(
      modifier =
        Modifier.align(Alignment.TopStart)
          .offset(y = 96.dp)
          .size(width = 2.dp, height = 24.dp)
          .clip(LeftSideButtonShape)
          .background(AppAccentColors.BezelSlate)
    )
    // Right side power button
    Box(
      modifier =
        Modifier.align(Alignment.TopEnd)
          .offset(y = 76.dp)
          .size(width = 2.dp, height = 34.dp)
          .clip(RightSideButtonShape)
          .background(AppAccentColors.BezelSlate)
    )

    // Outer metallic rim + dark bezel
    Box(
      modifier =
        Modifier.fillMaxSize()
          .padding(horizontal = 2.dp)
          .clip(PhoneOuterShape)
          .background(AppAccentColors.CharcoalInk)
          .border(1.5.dp, AppAccentColors.BezelSlate, PhoneOuterShape)
          .padding(1.5.dp)
          .border(0.75.dp, Color.White.copy(alpha = 0.14f), PhoneRimHighlightShape)
          .padding(4.5.dp)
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
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .background(colors.surface)
        .padding(start = 12.dp, end = 10.dp, top = 5.dp, bottom = 4.dp),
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
          Modifier.width(46.dp)
            .height(12.dp)
            .clip(CircleShape)
            .background(AppAccentColors.BezelNotchInk)
            .border(0.5.dp, colors.outlineVariant.copy(alpha = 0.4f), CircleShape)
      ) {
        Box(
          modifier =
            Modifier.align(Alignment.CenterEnd)
              .padding(end = 3.5.dp)
              .size(5.dp)
              .clip(CircleShape)
              .background(AppAccentColors.CharcoalInk)
              .border(0.75.dp, AppAccentColors.BezelSlate, CircleShape)
        )
      }
    }
    MiniPhoneStatusIcons(tint = colors.onSurface)
  }
}

@Composable
private fun MiniPhoneStatusIcons(tint: Color) {
  Canvas(modifier = Modifier.width(34.dp).height(10.dp)) {
    drawSignalBars(tint)
    drawWifiIndicator(tint)
    drawBatteryIndicator(tint)
  }
}

private fun DrawScope.drawSignalBars(tint: Color) {
  val barWidth = 1.6.dp.toPx()
  val barGap = 1.dp.toPx()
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
  val stroke = 1.dp.toPx()
  val centerX = 14.5.dp.toPx()
  val dotY = size.height * 0.82f
  drawCircle(color = tint, radius = 0.85.dp.toPx(), center = Offset(centerX, dotY))
  listOf(2.8.dp.toPx(), 4.8.dp.toPx()).forEach { r ->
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
  val bodyLeft = 20.5.dp.toPx()
  val bodyTop = size.height * 0.18f
  val bodyWidth = 11.dp.toPx()
  val bodyHeight = size.height * 0.68f
  val radius = 1.6.dp.toPx()
  val stroke = 0.9.dp.toPx()
  drawRoundRect(
    color = tint.copy(alpha = 0.65f),
    topLeft = Offset(bodyLeft, bodyTop),
    size = Size(bodyWidth, bodyHeight),
    cornerRadius = CornerRadius(radius, radius),
    style = Stroke(width = stroke),
  )
  val inset = 1.3.dp.toPx()
  drawRoundRect(
    color = tint,
    topLeft = Offset(bodyLeft + inset, bodyTop + inset),
    size = Size((bodyWidth - inset * 2f) * 0.85f, bodyHeight - inset * 2f),
    cornerRadius = CornerRadius(radius * 0.5f, radius * 0.5f),
  )
  val nubHeight = bodyHeight * 0.44f
  drawRoundRect(
    color = tint.copy(alpha = 0.65f),
    topLeft = Offset(bodyLeft + bodyWidth + 0.6.dp.toPx(), bodyTop + (bodyHeight - nubHeight) / 2f),
    size = Size(1.3.dp.toPx(), nubHeight),
    cornerRadius = CornerRadius(0.6.dp.toPx(), 0.6.dp.toPx()),
  )
}
