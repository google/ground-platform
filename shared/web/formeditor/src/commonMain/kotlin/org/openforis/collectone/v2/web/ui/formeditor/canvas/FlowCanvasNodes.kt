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
package org.openforis.collectone.v2.web.ui.formeditor.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.core.forms.ui.LocalInteractivePointerIcon
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.clickable
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_add_a_question
import org.openforis.collectone.v2.web.resources.formeditor_add_question_at_end_of_flow
import org.openforis.collectone.v2.web.resources.formeditor_add_question_here
import org.openforis.collectone.v2.web.resources.formeditor_ghost_card_subtitle
import org.openforis.collectone.v2.web.resources.formeditor_start_node_description
import org.openforis.collectone.v2.web.ui.common.GrabPointerIcon
import org.openforis.collectone.v2.web.ui.formeditor.AddQuestionMenu
import org.openforis.collectone.v2.web.ui.formeditor.text

@Composable
internal fun AddQuestionAffordance(
  centerX: Dp,
  centerY: Dp,
  atIndex: Int,
  onAdd: (EditorQuestionType, Int?) -> Unit,
  alwaysVisible: Boolean = false,
  onAddSection: ((Int?) -> Unit)? = null,
  onAddRepeatedSection: ((Int?) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isHovered by interactionSource.collectIsHoveredAsState()
  var menuExpanded by remember { mutableStateOf(false) }
  val colors = MaterialTheme.colorScheme

  val buttonSize = 32.dp
  val slotWidth = SlotGap
  val slotHeight = 64.dp

  Box(
    modifier =
      modifier
        .offset(x = centerX - slotWidth / 2, y = centerY - slotHeight / 2)
        .size(slotWidth, slotHeight)
        .hoverable(interactionSource),
    contentAlignment = Alignment.Center,
  ) {
    // The button is always composed and hit-testable, only transparent until hovered. Touch input
    // has no hover, so composing it on hover alone meant the first tap merely revealed it.
    val visible = alwaysVisible || isHovered || menuExpanded
    CompositionLocalProvider(
      LocalInteractivePointerIcon provides
        if (visible) LocalInteractivePointerIcon.current else GrabPointerIcon
    ) {
      Surface(
        onClick = { menuExpanded = true },
        shape = CircleShape,
        color = if (alwaysVisible && !isHovered) colors.secondaryContainer else colors.secondary,
        contentColor =
          if (alwaysVisible && !isHovered) colors.onSecondaryContainer else colors.onSecondary,
        shadowElevation = if (isHovered || menuExpanded) 4.dp else if (visible) 1.dp else 0.dp,
        modifier = Modifier.size(buttonSize).graphicsLayer { alpha = if (visible) 1f else 0f },
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            Icons.Outlined.Add,
            contentDescription = stringResource(Res.string.formeditor_add_question_here),
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
    AddQuestionMenu(
      expanded = menuExpanded,
      onDismiss = { menuExpanded = false },
      onAdd = onAdd,
      atIndex = atIndex,
      onAddSection = onAddSection,
      onAddRepeatedSection = onAddRepeatedSection,
    )
  }
}

/**
 * Start node of the flow: renders the data-collection launch button shown in the app using the
 * user-specified button label (or form title when blank). Selecting it shows Form properties.
 */
@Composable
internal fun LaunchButtonNode(
  text: String,
  modifier: Modifier = Modifier,
  isSelected: Boolean = false,
  onClick: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val startDescription = stringResource(Res.string.formeditor_start_node_description, text)
  val sized =
    modifier.width(StartButtonWidth).height(StartButtonHeight).semantics {
      contentDescription = startDescription
    }
  val border = if (isSelected) BorderStroke(2.dp, colors.onPrimaryContainer) else null
  Surface(
    onClick = onClick,
    modifier = sized,
    shape = MaterialTheme.shapes.small,
    color = colors.primary,
    contentColor = colors.onPrimary,
    border = border,
  ) {
    Row(
      modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Outlined.Description,
        contentDescription = null,
        modifier = Modifier.size(16.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/** End node of the flow; selecting it shows Form properties. */
@Composable
internal fun TerminalNode(
  text: String,
  modifier: Modifier = Modifier,
  isSelected: Boolean = false,
  onClick: (() -> Unit)? = null,
) {
  val colors = MaterialTheme.colorScheme
  val content: @Composable () -> Unit = {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
      Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        maxLines = 2,
      )
    }
  }
  val sized = modifier.width(TerminalWidth).height(TerminalHeight)
  val shape = RoundedCornerShape(50)
  val border = if (isSelected) BorderStroke(2.dp, colors.secondary) else null
  if (onClick != null) {
    Surface(
      onClick = onClick,
      modifier = sized,
      shape = shape,
      color = colors.secondaryContainer,
      contentColor = colors.onSecondaryContainer,
      border = border,
      content = content,
    )
  } else {
    Surface(
      modifier = sized,
      shape = shape,
      color = colors.secondaryContainer,
      contentColor = colors.onSecondaryContainer,
      border = border,
      content = content,
    )
  }
}

/**
 * Dashed "ghost" screen card at the end of the flow (before Review & submit) or inside a section
 * container that lets authors append a new question screen directly on the canvas.
 */
@Composable
internal fun GhostQuestionCard(
  atIndex: Int,
  onAdd: (EditorQuestionType, Int?) -> Unit,
  modifier: Modifier = Modifier,
  title: String = stringResource(Res.string.formeditor_add_a_question),
  subtitle: String = stringResource(Res.string.formeditor_ghost_card_subtitle),
  contentDescription: String = stringResource(Res.string.formeditor_add_question_at_end_of_flow),
  onAddSection: ((Int?) -> Unit)? = null,
  onAddRepeatedSection: ((Int?) -> Unit)? = null,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isHovered by interactionSource.collectIsHoveredAsState()
  var menuExpanded by remember { mutableStateOf(false) }
  val colors = MaterialTheme.colorScheme
  val highlighted = isHovered || menuExpanded
  val borderColor = if (highlighted) colors.primary else colors.outlineVariant
  val containerColor =
    if (highlighted) colors.secondaryContainer.copy(alpha = 0.25f)
    else colors.surfaceContainerLow.copy(alpha = 0.7f)

  Box(
    modifier =
      modifier
        .width(CardWidth)
        .height(CardHeight)
        .clip(MaterialTheme.shapes.medium)
        .background(containerColor)
        .hoverable(interactionSource)
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          onClick = { menuExpanded = true },
        )
        .semantics { this.contentDescription = contentDescription },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val strokePx = (if (highlighted) 2.dp else 1.5.dp).toPx()
      val cornerPx = 12.dp.toPx()
      drawRoundRect(
        color = borderColor,
        topLeft = Offset(strokePx / 2f, strokePx / 2f),
        size =
          androidx.compose.ui.geometry.Size(
            size.width - strokePx,
            size.height - strokePx,
          ),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(cornerPx, cornerPx),
        style =
          Stroke(
            width = strokePx,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
          ),
      )
    }
    GhostQuestionCardContent(highlighted = highlighted, title = title, subtitle = subtitle)
    AddQuestionMenu(
      expanded = menuExpanded,
      onDismiss = { menuExpanded = false },
      onAdd = onAdd,
      atIndex = atIndex,
      onAddSection = onAddSection,
      onAddRepeatedSection = onAddRepeatedSection,
    )
  }
}

@Composable
private fun GhostQuestionCardContent(highlighted: Boolean, title: String, subtitle: String) {
  val colors = MaterialTheme.colorScheme
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.padding(16.dp),
  ) {
    Surface(
      shape = CircleShape,
      color = if (highlighted) colors.primary else colors.secondaryContainer,
      contentColor = if (highlighted) colors.onPrimary else colors.onSecondaryContainer,
      modifier = Modifier.size(44.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(22.dp))
      }
    }
    Text(
      text = title,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.SemiBold,
      color = if (highlighted) colors.primary else colors.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    Text(
      text = subtitle,
      style = MaterialTheme.typography.bodySmall,
      color = colors.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
  }
}
