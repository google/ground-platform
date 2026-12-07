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
package org.openforis.collectone.web.ui.formeditor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.openforis.collectone.web.ui.common.SidePanelSeparator
import org.openforis.collectone.web.ui.common.SidePanelSeparatorWidth

internal const val FORM_EDITOR_PANEL_SEPARATOR_GRIP_TAG = "formEditorPanelSeparatorGrip"

private val GripWidth = 4.dp
private val GripHeight = 40.dp

/**
 * The draggable divider between the Form editor's canvas and its properties panel. It is always
 * visible: a divider line on the canvas edge and a grip in the middle show where to drag. The
 * [SidePanelSeparator] laid over them is the drag target, [SidePanelSeparatorWidth] wide, which
 * shows the horizontal-resize cursor and tints the whole strip while hovered or dragged.
 */
@Composable
internal fun FormEditorPanelSeparator(
  widthDp: Float,
  onWidthChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  Box(modifier = modifier.width(SidePanelSeparatorWidth).background(colors.surface)) {
    VerticalDivider(modifier = Modifier.align(Alignment.CenterStart), color = colors.outlineVariant)
    Box(
      modifier =
        Modifier.align(Alignment.Center)
          .width(GripWidth)
          .height(GripHeight)
          .clip(MaterialTheme.shapes.extraSmall)
          .background(colors.outline)
          .testTag(FORM_EDITOR_PANEL_SEPARATOR_GRIP_TAG)
    )
    // Last, so it is on top and receives the pointer; transparent at rest so the line and the grip
    // show through its hover and drag tint.
    SidePanelSeparator(
      widthDp = widthDp,
      onWidthChange = onWidthChange,
      panelOnRight = true,
      containerColor = Color.Transparent,
      modifier = Modifier.matchParentSize(),
    )
  }
}
