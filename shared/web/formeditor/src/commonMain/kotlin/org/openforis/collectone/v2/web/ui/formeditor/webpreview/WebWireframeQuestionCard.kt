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
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Link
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
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.EditorDataset
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.editor.EditorSection
import org.openforis.collectone.v2.app.ui.text.labelRes
import org.openforis.collectone.v2.core.forms.ui.BadgeTone
import org.openforis.collectone.v2.core.forms.ui.FitScreenIcon
import org.openforis.collectone.v2.core.forms.ui.TonalBadge
import org.openforis.collectone.v2.core.forms.ui.choice.ChoiceColorPill
import org.openforis.collectone.v2.core.forms.ui.choice.ChoiceImageRegistry
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.clickable
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_adjust_view
import org.openforis.collectone.v2.web.resources.formeditor_always_shown
import org.openforis.collectone.v2.web.resources.formeditor_decimal_input
import org.openforis.collectone.v2.web.resources.formeditor_has_issues
import org.openforis.collectone.v2.web.resources.formeditor_integer_input
import org.openforis.collectone.v2.web.resources.formeditor_linked_to_standard_field
import org.openforis.collectone.v2.web.resources.formeditor_no_label
import org.openforis.collectone.v2.web.resources.formeditor_question_number_badge
import org.openforis.collectone.v2.web.resources.formeditor_reset_view
import org.openforis.collectone.v2.web.ui.formeditor.activeLanguage
import org.openforis.collectone.v2.web.ui.formeditor.defaultLanguage
import org.openforis.collectone.v2.web.ui.formeditor.form
import org.openforis.collectone.v2.web.ui.formeditor.questionTypeIcon
import org.openforis.collectone.v2.web.ui.formeditor.text

/**
 * Compact 2-line wireframe question card inside the web layout canvas. Highlights on hover (`F5`),
 * selects the question on click, and offers an interactive "Adjust view" button (`M5`) on geometry
 * questions.
 */
@Composable
internal fun WebWireframeQuestionCard(
  index: Int,
  question: EditorQuestion,
  form: EditorForm,
  datasets: List<EditorDataset>,
  isSelected: Boolean,
  hasIssues: Boolean,
  isLinked: Boolean,
  activeLanguage: String,
  defaultLanguage: String,
  isZoomedIn: Boolean,
  onToggleZoom: () -> Unit,
  onClick: () -> Unit,
  onSelectSection: (String) -> Unit = {},
) {
  val colors = MaterialTheme.colorScheme
  var isHovered by remember { mutableStateOf(false) }
  val isHoverHighlighted = isHovered && !isSelected
  val noLabel = stringResource(Res.string.formeditor_no_label)
  val displayLabel = question.displayLabel(activeLanguage, defaultLanguage).ifBlank { noLabel }
  val section = form.sectionOf(question)
  val isConditionallyShown = form.isShownConditionally(question)
  val relevanceText =
    form.describeRelevance(question, datasets) ?: stringResource(Res.string.formeditor_always_shown)

  OutlinedCard(
    onClick = onClick,
    modifier =
      Modifier.fillMaxWidth().height(WebWireframeCardHeight).pointerInput(Unit) {
        awaitPointerEventScope {
          while (true) {
            val event = awaitPointerEvent()
            when (event.type) {
              PointerEventType.Enter -> isHovered = true
              PointerEventType.Exit -> isHovered = false
            }
          }
        }
      },
    shape = MaterialTheme.shapes.medium,
    colors =
      CardDefaults.outlinedCardColors(
        containerColor =
          when {
            isSelected -> colors.secondaryContainer
            isHoverHighlighted -> colors.secondaryContainer.copy(alpha = 0.28f)
            else -> colors.surface
          },
        contentColor = if (isSelected) colors.onSecondaryContainer else colors.onSurface,
      ),
    border =
      BorderStroke(
        width = if (isSelected || isHoverHighlighted) 2.dp else 1.dp,
        color =
          when {
            hasIssues -> colors.error
            isSelected -> colors.secondary
            isHoverHighlighted -> colors.primary.copy(alpha = 0.65f)
            else -> colors.outlineVariant
          },
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      WebWireframeCardHeader(
        index = index,
        question = question,
        section = section,
        displayLabel = displayLabel,
        isSelected = isSelected,
        isLinked = isLinked,
        hasIssues = hasIssues,
        onSelectSection = onSelectSection,
      )
      WebWireframeCardFooter(
        question = question,
        datasets = datasets,
        activeLanguage = activeLanguage,
        defaultLanguage = defaultLanguage,
        relevanceText = relevanceText,
        isConditionallyShown = isConditionallyShown,
        isSelected = isSelected,
        isZoomedIn = isZoomedIn,
        onToggleZoom = onToggleZoom,
      )
    }
  }
}

@Composable
private fun WebWireframeCardHeader(
  index: Int,
  question: EditorQuestion,
  section: EditorSection?,
  displayLabel: String,
  isSelected: Boolean,
  isLinked: Boolean,
  hasIssues: Boolean,
  onSelectSection: (String) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val iconTint = if (isSelected) colors.onSecondaryContainer else colors.primary
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    TonalBadge(
      text = stringResource(Res.string.formeditor_question_number_badge, index + 1),
      tone = BadgeTone.NEUTRAL,
    )
    if (section != null) {
      TonalBadge(
        text = if (section.repeatable) "↻ ${section.title}" else "▤ ${section.title}",
        tone = if (section.repeatable) BadgeTone.PRIMARY else BadgeTone.SECONDARY,
        modifier = Modifier.clip(CircleShape).clickable { onSelectSection(section.id) },
      )
    }
    Icon(
      imageVector = questionTypeIcon(question.type),
      contentDescription = null,
      modifier = Modifier.size(15.dp),
      tint = iconTint,
    )
    Text(
      text = if (question.required) "$displayLabel *" else displayLabel,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    if (isLinked) {
      Icon(
        Icons.Outlined.Link,
        contentDescription = stringResource(Res.string.formeditor_linked_to_standard_field),
        tint = iconTint,
        modifier = Modifier.size(14.dp),
      )
    }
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

@Composable
private fun WebWireframeCardFooter(
  question: EditorQuestion,
  datasets: List<EditorDataset>,
  activeLanguage: String,
  defaultLanguage: String,
  relevanceText: String,
  isConditionallyShown: Boolean,
  isSelected: Boolean,
  isZoomedIn: Boolean,
  onToggleZoom: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = relevanceText,
      style = MaterialTheme.typography.labelSmall,
      color =
        when {
          isSelected -> colors.onSecondaryContainer
          isConditionallyShown -> colors.primary
          else -> colors.onSurfaceVariant
        },
      fontWeight = if (isConditionallyShown) FontWeight.Bold else FontWeight.Normal,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    Spacer(Modifier.width(8.dp))
    if (question.type.isGeometry) {
      WireframeGeometryZoomChip(isZoomedIn = isZoomedIn, onToggleZoom = onToggleZoom)
    } else {
      WireframeQuestionSummaryBadge(
        question = question,
        datasets = datasets,
        activeLanguage = activeLanguage,
        defaultLanguage = defaultLanguage,
      )
    }
  }
}

@Composable
private fun WireframeGeometryZoomChip(isZoomedIn: Boolean, onToggleZoom: () -> Unit) {
  val colors = MaterialTheme.colorScheme
  Surface(
    onClick = onToggleZoom,
    shape = RoundedCornerShape(50),
    color = if (isZoomedIn) colors.primaryContainer else colors.surfaceContainerHighest,
    contentColor = if (isZoomedIn) colors.onPrimaryContainer else colors.onSurfaceVariant,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = FitScreenIcon,
        contentDescription = null,
        modifier = Modifier.size(12.dp),
      )
      Text(
        text =
          if (isZoomedIn) stringResource(Res.string.formeditor_reset_view)
          else stringResource(Res.string.formeditor_adjust_view),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
      )
    }
  }
}

@Composable
private fun WireframeQuestionSummaryBadge(
  question: EditorQuestion,
  datasets: List<EditorDataset>,
  activeLanguage: String,
  defaultLanguage: String,
) {
  val colors = MaterialTheme.colorScheme
  val resolvedChoices =
    if (
      question.type == EditorQuestionType.SELECT_ONE ||
        question.type == EditorQuestionType.SELECT_MULTIPLE
    ) {
      question.resolvedChoices(datasets)
    } else {
      emptyList()
    }
  val coloredChoices = resolvedChoices.mapNotNull { choice ->
    ChoiceImageRegistry.parseChoiceColor(choice.colorHex)?.let { color ->
      choice.displayLabel(activeLanguage, defaultLanguage).ifBlank { choice.value } to color
    }
  }
  if (coloredChoices.isNotEmpty()) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      coloredChoices.take(2).forEach { (label, color) ->
        ChoiceColorPill(label = label, color = color, compact = true)
      }
      if (resolvedChoices.size > 2) {
        Text(
          text = "+${resolvedChoices.size - 2}",
          style = MaterialTheme.typography.labelSmall,
          color = colors.onSurfaceVariant,
        )
      }
    }
  } else {
    Surface(
      shape = RoundedCornerShape(6.dp),
      color = colors.surfaceContainerLowest,
      border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
      Text(
        text = wireframeWidgetSummary(question, datasets, activeLanguage, defaultLanguage),
        style = MaterialTheme.typography.labelSmall,
        color = colors.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
      )
    }
  }
}

@Composable
private fun wireframeWidgetSummary(
  question: EditorQuestion,
  datasets: List<EditorDataset>,
  activeLanguage: String,
  defaultLanguage: String,
): String =
  when (question.type) {
    EditorQuestionType.SELECT_ONE,
    EditorQuestionType.SELECT_MULTIPLE -> {
      val choices = question.resolvedChoices(datasets)
      if (choices.isEmpty()) stringResource(question.type.labelRes)
      else
        choices.take(2).joinToString(" · ") {
          it.displayLabel(activeLanguage, defaultLanguage).ifBlank { it.value }
        } + if (choices.size > 2) " (+${choices.size - 2})" else ""
    }
    EditorQuestionType.NUMBER ->
      if (question.decimalPlaces <= 0) stringResource(Res.string.formeditor_integer_input)
      else stringResource(Res.string.formeditor_decimal_input, question.decimalPlaces)
    else -> stringResource(question.type.labelRes)
  }
