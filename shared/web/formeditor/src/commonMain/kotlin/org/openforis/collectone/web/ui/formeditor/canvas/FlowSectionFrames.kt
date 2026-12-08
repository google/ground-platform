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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.EditorSection
import org.openforis.collectone.app.domain.model.editor.structure.sectionAnchorIndex
import org.openforis.collectone.core.forms.ui.BadgeTone
import org.openforis.collectone.core.forms.ui.SurfaceAlphas
import org.openforis.collectone.core.forms.ui.TonalBadge
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.controls.clickable
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_add_question_inside_named_section
import org.openforis.collectone.web.resources.formeditor_add_question_inside_section
import org.openforis.collectone.web.resources.formeditor_add_to_named_section
import org.openforis.collectone.web.resources.formeditor_add_to_section
import org.openforis.collectone.web.resources.formeditor_append_question_in_section
import org.openforis.collectone.web.resources.formeditor_conditional
import org.openforis.collectone.web.resources.formeditor_repeat_count_expression
import org.openforis.collectone.web.resources.formeditor_repeated_section_badge
import org.openforis.collectone.web.resources.formeditor_repeated_section_badge_untitled
import org.openforis.collectone.web.resources.formeditor_section_badge
import org.openforis.collectone.web.resources.formeditor_section_badge_untitled
import org.openforis.collectone.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.web.ui.formeditor.FormSelectionActions
import org.openforis.collectone.web.ui.formeditor.QuestionActions
import org.openforis.collectone.web.ui.formeditor.SectionActions
import org.openforis.collectone.web.ui.formeditor.form
import org.openforis.collectone.web.ui.formeditor.text

/**
 * The frames that group each section's screens, with the affordances to add a question to a section
 * or after it.
 */
@Composable
internal fun FlowSectionFrames(
  uiState: FormEditorUiState,
  layout: FlowLayout,
  hoveredSectionId: String?,
  selectionActions: FormSelectionActions,
  questionActions: QuestionActions,
  sectionActions: SectionActions,
) {
  val form = uiState.form
  form.sections.forEach { section ->
    val bounds = layout.sectionFrameBounds(section.id)
    val isSectionHovered = hoveredSectionId == section.id
    val isSectionSelected = uiState.selectedSectionId == section.id
    val hasSectionIssues = uiState.issuesForSection(section.id).isNotEmpty()

    if (bounds != null) {
      FlowSectionFrame(
        section = section,
        bounds = bounds,
        isSectionHovered = isSectionHovered,
        isSectionSelected = isSectionSelected,
        hasSectionIssues = hasSectionIssues,
        selectionActions = selectionActions,
      )

      if (layout.hasSectionGhost(section.id)) {
        FlowSectionGhostSlot(
          uiState = uiState,
          section = section,
          layout = layout,
          selectionActions = selectionActions,
          questionActions = questionActions,
          sectionActions = sectionActions,
        )
      }
    }
  }
}

/** The frame around a section's screens; clicking it selects the section. */
@Composable
private fun FlowSectionFrame(
  section: EditorSection,
  bounds: SectionFrameBounds,
  isSectionHovered: Boolean,
  isSectionSelected: Boolean,
  hasSectionIssues: Boolean,
  selectionActions: FormSelectionActions,
) {
  val colors = MaterialTheme.colorScheme
  Surface(
    onClick = { selectionActions.selectSection(section.id) },
    modifier = Modifier.offset(bounds.minX, bounds.minY).width(bounds.width).height(bounds.height),
    shape = RoundedCornerShape(20.dp),
    color =
      if (isSectionHovered) colors.primaryContainer.copy(alpha = 0.28f)
      else if (isSectionSelected) colors.primaryContainer.copy(alpha = SurfaceAlphas.MUTED)
      else colors.surfaceContainerLow.copy(alpha = 0.45f),
    border =
      BorderStroke(
        if (isSectionHovered || isSectionSelected) 2.5.dp else 1.5.dp,
        if (isSectionHovered) colors.primary
        else if (isSectionSelected) colors.primary
        else if (hasSectionIssues) colors.error
        else if (section.repeatable) colors.primary.copy(alpha = SurfaceAlphas.MEDIUM)
        else colors.outlineVariant.copy(alpha = SurfaceAlphas.ON_CONTAINER_SECONDARY),
      ),
  ) {
    Box(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
      FlowSectionBadges(
        section = section,
        selectionActions = selectionActions,
        modifier = Modifier.align(Alignment.TopStart),
      )
    }
  }
}

/** A section's name, and whether it's conditional or repeated a number of times. */
@Composable
private fun FlowSectionBadges(
  section: EditorSection,
  selectionActions: FormSelectionActions,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier,
  ) {
    TonalBadge(
      text =
        when {
          section.repeatable && section.title.isBlank() ->
            stringResource(Res.string.formeditor_repeated_section_badge_untitled)
          section.repeatable ->
            stringResource(
              Res.string.formeditor_repeated_section_badge,
              section.title,
            )
          section.title.isBlank() -> stringResource(Res.string.formeditor_section_badge_untitled)
          else -> stringResource(Res.string.formeditor_section_badge, section.title)
        },
      tone = if (section.repeatable) BadgeTone.PRIMARY else BadgeTone.SECONDARY,
      modifier =
        Modifier.clip(CircleShape).clickable {
          selectionActions.selectSection(section.id)
        },
    )
    if (section.relevance != null) {
      TonalBadge(
        text = stringResource(Res.string.formeditor_conditional),
        tone = BadgeTone.TERTIARY,
      )
    }
    if (section.repeatable && section.repeatCountExpression.isNotBlank()) {
      Text(
        text =
          stringResource(
            Res.string.formeditor_repeat_count_expression,
            section.repeatCountExpression,
          ),
        style = MaterialTheme.typography.labelSmall,
        color = colors.onSurfaceVariant,
      )
    }
  }
}

/** The slot to add a question at the end of a section, and the affordance to add one after it. */
@Composable
private fun FlowSectionGhostSlot(
  uiState: FormEditorUiState,
  section: EditorSection,
  layout: FlowLayout,
  selectionActions: FormSelectionActions,
  questionActions: QuestionActions,
  sectionActions: SectionActions,
) {
  val form = uiState.form
  val lastSectionIdx = form.questions.indexOfLast { it.sectionId == section.id }
  val sectionInsertIndex =
    if (lastSectionIdx >= 0) lastSectionIdx + 1 else form.sectionAnchorIndex(section)
  GhostQuestionCard(
    atIndex = sectionInsertIndex,
    onAdd = { type, idx ->
      questionActions.addQuestion(type, idx, sectionId = section.id)
    },
    title =
      if (section.title.isBlank()) stringResource(Res.string.formeditor_add_to_section)
      else stringResource(Res.string.formeditor_add_to_named_section, section.title),
    subtitle = stringResource(Res.string.formeditor_append_question_in_section),
    contentDescription =
      if (section.title.isBlank()) {
        stringResource(Res.string.formeditor_add_question_inside_section)
      } else {
        stringResource(
          Res.string.formeditor_add_question_inside_named_section,
          section.title,
        )
      },
    modifier =
      Modifier.offset(
        layout.sectionGhostX(section.id),
        layout.sectionGhostY(section.id),
      ),
  )
  if (!uiState.isReadOnly) {
    AddQuestionAffordance(
      centerX = layout.sectionGhostX(section.id) + CardWidth + SlotGap / 2,
      centerY = layout.sectionGhostY(section.id) + CardHeight / 2,
      atIndex = sectionInsertIndex,
      onAdd = { type, idx ->
        questionActions.addQuestion(
          type,
          idx,
          sectionId = "",
          afterSectionId = section.id,
        )
      },
      onAddSection = { idx ->
        val secId =
          sectionActions.addSection(
            "Section",
            repeatable = false,
            atIndex = idx,
            afterSectionId = section.id,
          )
        selectionActions.selectSection(secId)
      },
      onAddRepeatedSection = { idx ->
        val secId =
          sectionActions.addSection(
            "Section",
            repeatable = true,
            atIndex = idx,
            afterSectionId = section.id,
          )
        selectionActions.selectSection(secId)
      },
      alwaysVisible = false,
    )
  }
}
