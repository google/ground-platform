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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.EditorDataset
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.editor.EditorSection
import org.openforis.collectone.v2.core.forms.ui.BadgeTone
import org.openforis.collectone.v2.core.forms.ui.TonalBadge
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.clickable
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_add_a_question
import org.openforis.collectone.v2.web.resources.formeditor_add_question_at_end_of_web_form
import org.openforis.collectone.v2.web.resources.formeditor_always_shown
import org.openforis.collectone.v2.web.resources.formeditor_answered_progress
import org.openforis.collectone.v2.web.resources.formeditor_has_issues
import org.openforis.collectone.v2.web.resources.formeditor_repeated_section_badge
import org.openforis.collectone.v2.web.resources.formeditor_repeated_section_badge_untitled
import org.openforis.collectone.v2.web.resources.formeditor_review_and_submit
import org.openforis.collectone.v2.web.resources.formeditor_section_badge
import org.openforis.collectone.v2.web.resources.formeditor_section_badge_untitled
import org.openforis.collectone.v2.web.ui.formeditor.AddQuestionMenu
import org.openforis.collectone.v2.web.ui.formeditor.form
import org.openforis.collectone.v2.web.ui.formeditor.text

/**
 * Compact card representing a newly added section that has no questions yet in Web layout mode, so
 * authors can see and select it immediately.
 */
@Composable
internal fun WebEmptySectionCard(
  section: EditorSection,
  form: EditorForm,
  datasets: List<EditorDataset>,
  isSelected: Boolean,
  hasIssues: Boolean,
  onClick: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val badgeText =
    when {
      section.repeatable && section.title.isBlank() ->
        stringResource(Res.string.formeditor_repeated_section_badge_untitled)
      section.repeatable ->
        stringResource(Res.string.formeditor_repeated_section_badge, section.title)
      section.title.isBlank() -> stringResource(Res.string.formeditor_section_badge_untitled)
      else -> stringResource(Res.string.formeditor_section_badge, section.title)
    }
  val relevanceText =
    form.describeRelevance(section, datasets) ?: stringResource(Res.string.formeditor_always_shown)

  OutlinedCard(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    colors =
      CardDefaults.outlinedCardColors(
        containerColor = if (isSelected) colors.secondaryContainer else colors.surfaceContainerLow,
        contentColor = if (isSelected) colors.onSecondaryContainer else colors.onSurface,
      ),
    border =
      BorderStroke(
        width = if (isSelected) 2.dp else 1.dp,
        color =
          when {
            hasIssues -> colors.error
            isSelected -> colors.secondary
            section.repeatable -> colors.primary.copy(alpha = 0.6f)
            else -> colors.outlineVariant
          },
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      TonalBadge(
        text = badgeText,
        tone = if (section.repeatable) BadgeTone.PRIMARY else BadgeTone.SECONDARY,
      )
      Text(
        text = relevanceText,
        style = MaterialTheme.typography.labelSmall,
        color = if (section.isConditional) colors.primary else colors.onSurfaceVariant,
        fontWeight = if (section.isConditional) FontWeight.Bold else FontWeight.Normal,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      if (hasIssues) {
        Icon(
          Icons.Outlined.Warning,
          contentDescription = stringResource(Res.string.formeditor_has_issues),
          tint = colors.error,
          modifier = Modifier.size(14.dp),
        )
      }
    }
  }
}

/**
 * Compact dashed ghost card at the bottom of the web question stack (`F6`), opening
 * [AddQuestionMenu] when clicked.
 */
@Composable
internal fun WebGhostQuestionCard(
  atIndex: Int,
  onAdd: (EditorQuestionType, Int?) -> Unit,
  onAddSection: ((Int?) -> Unit)? = null,
  onAddRepeatedSection: ((Int?) -> Unit)? = null,
) {
  var isHovered by remember { mutableStateOf(false) }
  var menuExpanded by remember { mutableStateOf(false) }
  val colors = MaterialTheme.colorScheme
  val addQuestionDescription = stringResource(Res.string.formeditor_add_question_at_end_of_web_form)
  val highlighted = isHovered || menuExpanded
  val borderColor = if (highlighted) colors.primary else colors.outlineVariant
  val containerColor =
    if (highlighted) colors.secondaryContainer.copy(alpha = 0.25f)
    else colors.surfaceContainerLow.copy(alpha = 0.7f)

  Box(
    modifier =
      Modifier.fillMaxWidth()
        .height(WebWireframeGhostHeight)
        .clip(MaterialTheme.shapes.medium)
        .background(containerColor)
        .pointerInput(Unit) {
          awaitPointerEventScope {
            while (true) {
              val event = awaitPointerEvent()
              when (event.type) {
                PointerEventType.Enter -> isHovered = true
                PointerEventType.Exit -> isHovered = false
              }
            }
          }
        }
        .clickable { menuExpanded = true }
        .semantics { contentDescription = addQuestionDescription },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val strokePx = (if (highlighted) 2.dp else 1.5.dp).toPx()
      val cornerPx = 12.dp.toPx()
      drawRoundRect(
        color = borderColor,
        topLeft = Offset(strokePx / 2f, strokePx / 2f),
        size = Size(size.width - strokePx, size.height - strokePx),
        cornerRadius = CornerRadius(cornerPx, cornerPx),
        style =
          Stroke(
            width = strokePx,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f)),
          ),
      )
    }
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        Icons.Outlined.Add,
        contentDescription = null,
        tint = if (highlighted) colors.primary else colors.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = stringResource(Res.string.formeditor_add_a_question),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = if (highlighted) colors.primary else colors.onSurfaceVariant,
      )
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

@Composable
internal fun WebWireframeSubmitFooter(
  questionCount: Int,
  isSelected: Boolean,
  onClick: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Surface(
    onClick = onClick,
    shape = MaterialTheme.shapes.small,
    color = if (isSelected) colors.secondaryContainer else colors.surfaceContainerLow,
    border =
      BorderStroke(
        width = if (isSelected) 2.dp else 1.dp,
        color = if (isSelected) colors.secondary else colors.outlineVariant,
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = stringResource(Res.string.formeditor_answered_progress, questionCount),
        style = MaterialTheme.typography.labelSmall,
        color = colors.onSurfaceVariant,
      )
      Surface(
        shape = RoundedCornerShape(50),
        color = colors.primary,
        contentColor = colors.onPrimary,
      ) {
        Text(
          text = stringResource(Res.string.formeditor_review_and_submit),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
        )
      }
    }
  }
}
