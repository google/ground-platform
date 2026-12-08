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
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import org.openforis.collectone.web.ui.common.SidePanelSeparator
import org.openforis.collectone.web.ui.common.SidePanelSeparatorWidth

/**
 * The draggable divider between the Form editor's canvas and its properties panel. It is always
 * visible: a divider line on the canvas edge shows where to drag. The [SidePanelSeparator] laid
 * over it is the drag target, [SidePanelSeparatorWidth] wide, which shows the horizontal-resize
 * cursor and tints the whole strip while hovered or dragged.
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
    // Last, so it is on top and receives the pointer; transparent at rest so the line shows
    // through its hover and drag tint.
    SidePanelSeparator(
      widthDp = widthDp,
      onWidthChange = onWidthChange,
      panelOnRight = true,
      containerColor = Color.Transparent,
      modifier = Modifier.matchParentSize(),
    )
  }
}
