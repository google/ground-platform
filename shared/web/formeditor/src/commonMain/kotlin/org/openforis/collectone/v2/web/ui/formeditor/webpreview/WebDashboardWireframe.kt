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
package org.openforis.collectone.v2.web.ui.formeditor.webpreview

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openforis.collectone.v2.core.forms.ui.controls.clickable
import org.openforis.collectone.v2.web.ui.common.WebFormPanelWidth

const val WEB_DASHBOARD_WIREFRAME_TAG = "web_dashboard_wireframe_backdrop"

/**
 * Minimalist skeleton-style wireframe of the web dashboard behind the right-hand data collection
 * panel: uses neutral geometric shapes (header bar placeholders, left sidebar skeleton rows, and a
 * muted spatial wireframe) without labels, icons, or realistic map details.
 */
@Composable
internal fun WebDashboardWireframeBackdrop(
  isZoomedIn: Boolean,
  modifier: Modifier = Modifier,
  onMapClick: ((Double, Double) -> Unit)? = null,
) {
  val palette = WireframePalette(MaterialTheme.colorScheme)
  Column(modifier = modifier.testTag(WEB_DASHBOARD_WIREFRAME_TAG)) {
    WebDashboardTopBarSkeleton(palette)
    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
      WebDashboardSidebarSkeleton(palette)
      WebDashboardMapWireframe(
        palette = palette,
        isZoomedIn = isZoomedIn,
        onMapClick = onMapClick,
        modifier = Modifier.weight(1f).fillMaxHeight(),
      )
    }
  }
}

private class WireframePalette(colors: ColorScheme) {
  val chromeSurface: Color = colors.surfaceContainerLowest
  val canvasSurface: Color = colors.surfaceContainerLow
  val hairlineColor: Color = colors.outlineVariant.copy(alpha = 0.45f)
  val skeletonStrong: Color = colors.onSurface.copy(alpha = 0.10f)
  val skeletonMid: Color = colors.onSurface.copy(alpha = 0.065f)
  val skeletonSoft: Color = colors.onSurface.copy(alpha = 0.04f)
  val wireframeStroke: Color = colors.outlineVariant.copy(alpha = 0.55f)
}

@Composable
private fun WebDashboardTopBarSkeleton(palette: WireframePalette) {
  Column(modifier = Modifier.fillMaxWidth().background(palette.chromeSurface)) {
    Row(
      modifier = Modifier.fillMaxWidth().height(43.dp).padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      SkeletonBlock(18.dp, 18.dp, RoundedCornerShape(5.dp), palette.skeletonStrong)
      SkeletonBlock(116.dp, 10.dp, CircleShape, palette.skeletonStrong)
      SkeletonBlock(46.dp, 18.dp, CircleShape, palette.skeletonSoft)
      Spacer(Modifier.weight(1f))
      SkeletonBlock(72.dp, 22.dp, CircleShape, palette.skeletonSoft)
    }
    HorizontalDivider(thickness = 1.dp, color = palette.hairlineColor)
  }
}

@Composable
private fun WebDashboardSidebarSkeleton(palette: WireframePalette) {
  Row(modifier = Modifier.width(204.dp).fillMaxHeight()) {
    Column(
      modifier =
        Modifier.weight(1f).fillMaxHeight().background(palette.chromeSurface).padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .height(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(palette.skeletonSoft)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        SkeletonBlock(11.dp, 11.dp, CircleShape, palette.skeletonMid)
        SkeletonBlock(84.dp, 8.dp, CircleShape, palette.skeletonMid)
      }
      WireframeFeatureRowSkeleton(0.78f, 0.46f, RoundedCornerShape(4.dp), true, palette)
      WireframeFeatureRowSkeleton(0.64f, 0.40f, RoundedCornerShape(4.dp), false, palette)
      WireframeFeatureRowSkeleton(0.72f, 0.50f, CircleShape, false, palette)
      WireframeFeatureRowSkeleton(0.56f, 0.34f, RoundedCornerShape(4.dp), false, palette)
    }
    Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(palette.hairlineColor))
  }
}

@Composable
private fun WebDashboardMapWireframe(
  palette: WireframePalette,
  isZoomedIn: Boolean,
  onMapClick: ((Double, Double) -> Unit)?,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier =
      modifier.background(palette.canvasSurface).let { base ->
        if (onMapClick != null) base.clickable { onMapClick(0.342, 32.581) } else base
      }
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) { drawWireframeMapShapes(palette, isZoomedIn) }
    Column(
      modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      repeat(2) {
        Box(
          modifier =
            Modifier.size(26.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(palette.chromeSurface.copy(alpha = 0.85f))
              .border(1.dp, palette.hairlineColor, RoundedCornerShape(6.dp)),
          contentAlignment = Alignment.Center,
        ) {
          SkeletonBlock(10.dp, 2.dp, CircleShape, palette.skeletonStrong)
        }
      }
    }
  }
}

private fun DrawScope.drawWireframeMapShapes(palette: WireframePalette, isZoomedIn: Boolean) {
  val obscuredRight = (WebFormPanelWidth + WebSkipRailWidth + 24.dp).toPx()
  val openWidth = size.width - obscuredRight
  if (openWidth < 140.dp.toPx()) return
  val zoom = if (isZoomedIn) 1.3f else 1f
  val maxRadiusX = (openWidth * 0.28f).coerceAtMost(58.dp.toPx()) * zoom
  val maxRadiusY = (maxRadiusX * 0.74f).coerceAtMost(44.dp.toPx() * zoom)
  val cx = openWidth * 0.54f
  val cy = size.height * 0.44f
  val vertices =
    listOf(
      Offset(cx - maxRadiusX * 0.85f, cy - maxRadiusY * 0.65f),
      Offset(cx + maxRadiusX * 0.75f, cy - maxRadiusY * 0.80f),
      Offset(cx + maxRadiusX * 0.95f, cy + maxRadiusY * 0.45f),
      Offset(cx - maxRadiusX * 0.35f, cy + maxRadiusY * 0.85f),
    )
  val polyPath =
    Path().apply {
      moveTo(vertices[0].x, vertices[0].y)
      for (i in 1 until vertices.size) lineTo(vertices[i].x, vertices[i].y)
      close()
    }
  drawPath(polyPath, palette.skeletonSoft)
  drawPath(polyPath, palette.wireframeStroke, style = Stroke(width = 1.5.dp.toPx()))
  vertices.forEach { v ->
    drawCircle(palette.canvasSurface, radius = 3.5.dp.toPx(), center = v)
    drawCircle(
      palette.wireframeStroke,
      radius = 3.5.dp.toPx(),
      center = v,
      style = Stroke(width = 1.5.dp.toPx()),
    )
  }
  if (!isZoomedIn && openWidth >= 200.dp.toPx()) {
    drawCircle(
      palette.wireframeStroke,
      radius = 4.5.dp.toPx(),
      center = Offset(openWidth * 0.28f, size.height * 0.24f),
      style = Stroke(width = 1.5.dp.toPx()),
    )
  }
}

@Composable
internal fun SkeletonBlock(
  width: Dp,
  height: Dp,
  shape: Shape,
  color: Color,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.width(width).height(height).clip(shape).background(color))
}

@Composable
private fun WireframeFeatureRowSkeleton(
  titleFraction: Float,
  subtitleFraction: Float,
  leadingShape: Shape,
  highlighted: Boolean,
  palette: WireframePalette,
) {
  val borderColor =
    if (highlighted) palette.hairlineColor else palette.hairlineColor.copy(alpha = 0.3f)
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.small)
        .background(if (highlighted) palette.skeletonSoft else Color.Transparent)
        .border(1.dp, borderColor, MaterialTheme.shapes.small)
        .padding(horizontal = 10.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    SkeletonBlock(
      width = 15.dp,
      height = 15.dp,
      shape = leadingShape,
      color = if (highlighted) palette.skeletonStrong else palette.skeletonMid,
    )
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Box(
        modifier =
          Modifier.fillMaxWidth(titleFraction)
            .height(8.dp)
            .clip(CircleShape)
            .background(if (highlighted) palette.skeletonStrong else palette.skeletonMid)
      )
      Box(
        modifier =
          Modifier.fillMaxWidth(subtitleFraction)
            .height(6.dp)
            .clip(CircleShape)
            .background(if (highlighted) palette.skeletonMid else palette.skeletonSoft)
      )
    }
  }
}
