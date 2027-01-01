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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorSection
import org.openforis.collectone.ui.BadgeTone
import org.openforis.collectone.ui.LocalAppFixedColors
import org.openforis.collectone.ui.SurfaceAlphas
import org.openforis.collectone.ui.TonalBadge
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.mobile.appBarProgressTrackColor
import org.openforis.collectone.ui.resources.Res as UiRes
import org.openforis.collectone.ui.resources.forms_back
import org.openforis.collectone.ui.resources.forms_badge_read_only
import org.openforis.collectone.ui.resources.forms_next
import org.openforis.collectone.ui.resources.forms_number_badge
import org.openforis.collectone.ui.resources.forms_required_label
import org.openforis.collectone.ui.resources.forms_review
import org.openforis.collectone.ui.resources.forms_step_counter
import org.openforis.collectone.ui.resources.forms_step_of_total
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_add_hint
import org.openforis.collectone.web.resources.formeditor_no_label
import org.openforis.collectone.web.resources.formeditor_untitled_form
import org.openforis.collectone.web.ui.formeditor.QuestionFieldTarget

/**
 * Static, non-interactive miniature of how the question screen looks in the mobile app's
 * `MobileFormRunner`, sharing theme tokens, localized runner strings, progress-track color math,
 * and static widget visuals without per-card `FormRunnerViewModel` or focus/IME overhead.
 */
@Composable
internal fun MiniScreen(
  question: EditorQuestion,
  formTitle: String,
  datasets: List<EditorDataset>,
  stepIndex: Int = 0,
  totalQuestions: Int = 1,
  section: EditorSection? = null,
  activeLanguage: String = "en",
  defaultLanguage: String = "en",
  editSession: MiniInlineEditSession? = null,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val totalSteps = (totalQuestions + 1).coerceAtLeast(1)
  val progress = (stepIndex + 1).toFloat() / totalSteps.toFloat()
  val displayLabel = question.displayLabel(activeLanguage, defaultLanguage)
  val displayHint = question.displayHint(activeLanguage, defaultLanguage)

  Column(modifier = modifier.fillMaxSize().background(colors.surface)) {
    MiniMobileTopBar(
      title = formTitle.ifBlank { stringResource(Res.string.formeditor_untitled_form) },
      stepIndex = stepIndex,
      totalSteps = totalSteps,
      progress = progress,
    )
    if (section != null && section.repeatable) {
      MiniRepeatEntryBar(sectionTitle = section.title)
    }
    MiniScreenBody(
      question = question,
      section = section,
      displayLabel = displayLabel,
      displayHint = displayHint,
      datasets = datasets,
      activeLanguage = activeLanguage,
      defaultLanguage = defaultLanguage,
      editSession = editSession,
      modifier = Modifier.weight(1f).fillMaxWidth(),
    )
    MiniMobileBottomBar(
      stepIndex = stepIndex,
      totalSteps = totalSteps,
      isLastQuestion = stepIndex >= totalQuestions - 1,
    )
  }
}

@Composable
private fun MiniMobileTopBar(title: String, stepIndex: Int, totalSteps: Int, progress: Float) {
  val colors = MaterialTheme.colorScheme
  val onAppBar = colors.onPrimary
  val onAppBarSecondary = onAppBar.copy(alpha = SurfaceAlphas.ON_CONTAINER_SECONDARY)
  val progressTrack =
    appBarProgressTrackColor(indicator = onAppBar, fixed = LocalAppFixedColors.current)
  Column(modifier = Modifier.fillMaxWidth().background(colors.primary)) {
    Row(
      modifier =
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          color = onAppBar,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = stringResource(UiRes.string.forms_step_of_total, stepIndex + 1, totalSteps),
          style = MaterialTheme.typography.labelSmall,
          color = onAppBarSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Icon(
        imageVector = Icons.Default.Close,
        contentDescription = null,
        tint = onAppBar,
        modifier = Modifier.size(13.dp),
      )
    }
    Box(modifier = Modifier.fillMaxWidth().height(3.dp).background(progressTrack)) {
      Box(
        modifier =
          Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(onAppBar)
      )
    }
  }
}

@Composable
private fun MiniRepeatEntryBar(sectionTitle: String) {
  val colors = MaterialTheme.colorScheme
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .background(colors.secondaryContainer)
        .padding(horizontal = 8.dp, vertical = 3.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = sectionTitle.ifBlank { stringResource(UiRes.string.forms_number_badge, 1) },
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.Bold,
      color = colors.onSecondaryContainer,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    Text(
      text = stringResource(UiRes.string.forms_number_badge, 1),
      style = MaterialTheme.typography.labelSmall,
      color = colors.onSecondaryContainer.copy(alpha = SurfaceAlphas.ON_CONTAINER_SECONDARY),
    )
  }
}

@Composable
private fun MiniScreenBody(
  question: EditorQuestion,
  section: EditorSection?,
  displayLabel: String,
  displayHint: String,
  datasets: List<EditorDataset>,
  activeLanguage: String,
  defaultLanguage: String,
  editSession: MiniInlineEditSession?,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.padding(horizontal = 10.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    if (section != null && !section.repeatable && section.title.isNotBlank()) {
      MiniSectionTitleBanner(section.title)
    }
    if (question.type.isReadOnly) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TonalBadge(
          text = stringResource(UiRes.string.forms_badge_read_only),
          tone = BadgeTone.NEUTRAL,
        )
      }
    }
    MiniScreenPromptFields(
      question = question,
      displayLabel = displayLabel,
      displayHint = displayHint,
      editSession = editSession,
    )
    Spacer(Modifier.height(2.dp))
    Box(modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
      MiniWidget(
        question = question,
        datasets = datasets,
        activeLanguage = activeLanguage,
        defaultLanguage = defaultLanguage,
        editSession = editSession,
      )
    }
  }
}

@Composable
private fun MiniSectionTitleBanner(title: String) {
  val colors = MaterialTheme.colorScheme
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(6.dp))
        .background(colors.secondaryContainer)
        .padding(horizontal = 6.dp, vertical = 2.dp)
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.SemiBold,
      color = colors.onSecondaryContainer,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun MiniScreenPromptFields(
  question: EditorQuestion,
  displayLabel: String,
  displayHint: String,
  editSession: MiniInlineEditSession?,
) {
  val colors = MaterialTheme.colorScheme
  val noLabelText = stringResource(Res.string.formeditor_no_label)
  val addHintPrompt = stringResource(Res.string.formeditor_add_hint)
  val rawLabel = displayLabel.ifBlank { noLabelText }
  val formattedLabel =
    if (question.required && !question.type.isReadOnly) {
      stringResource(UiRes.string.forms_required_label, rawLabel)
    } else {
      rawLabel
    }
  val editingLabel = editSession?.activeTarget == MiniInlineEditTarget.Label
  val labelHighlighted = editSession?.panelFocusedTarget == QuestionFieldTarget.Label

  MiniInlineEditableText(
    value = displayLabel,
    displayText = formattedLabel,
    emptyPrompt = noLabelText,
    textStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
    textColor = colors.onSurface,
    maxLines = 3,
    enabled = editSession != null,
    editing = editingLabel,
    highlighted = labelHighlighted,
    onStartEditing = { editSession?.onStartEdit(MiniInlineEditTarget.Label, false) },
    onValueChange = { editSession?.actions?.onUpdateLabel(it) },
    onStopEditing = { editSession?.onStopEdit(MiniInlineEditTarget.Label) },
    modifier =
      Modifier.fillMaxWidth()
        .then(if (labelHighlighted) Modifier.testTag("synced-canvas-field-label") else Modifier),
  )
  MiniScreenHintField(
    displayHint = displayHint,
    addHintPrompt = addHintPrompt,
    editSession = editSession,
  )
}

@Composable
private fun MiniScreenHintField(
  displayHint: String,
  addHintPrompt: String,
  editSession: MiniInlineEditSession?,
) {
  val colors = MaterialTheme.colorScheme
  val editingHint = editSession?.activeTarget == MiniInlineEditTarget.Hint
  val hintHighlighted = editSession?.panelFocusedTarget == QuestionFieldTarget.Hint
  val hintTagModifier =
    if (hintHighlighted) Modifier.testTag("synced-canvas-field-hint") else Modifier
  when {
    displayHint.isNotBlank() || editingHint ->
      MiniInlineEditableText(
        value = displayHint,
        displayText = displayHint.ifBlank { addHintPrompt },
        emptyPrompt = addHintPrompt,
        textStyle = MaterialTheme.typography.labelSmall,
        textColor =
          if (displayHint.isNotBlank()) colors.onSurfaceVariant
          else colors.onSurfaceVariant.copy(alpha = SurfaceAlphas.HIGH),
        maxLines = 2,
        enabled = editSession != null,
        editing = editingHint,
        highlighted = hintHighlighted,
        onStartEditing = { editSession?.onStartEdit(MiniInlineEditTarget.Hint, false) },
        onValueChange = { editSession?.actions?.onUpdateHint(it) },
        onStopEditing = { editSession?.onStopEdit(MiniInlineEditTarget.Hint) },
        modifier = Modifier.fillMaxWidth().then(hintTagModifier),
      )
    editSession != null ->
      // Fixed-height slot keeps widgets below from shifting when "Add hint…" appears on hover.
      Box(
        modifier = Modifier.fillMaxWidth().height(18.dp),
        contentAlignment = Alignment.CenterStart,
      ) {
        if (editSession.isCardHovered || hintHighlighted) {
          MiniInlineEditableText(
            value = "",
            displayText = addHintPrompt,
            emptyPrompt = addHintPrompt,
            textStyle = MaterialTheme.typography.labelSmall,
            textColor = colors.onSurfaceVariant.copy(alpha = SurfaceAlphas.HIGH),
            maxLines = 1,
            enabled = true,
            editing = false,
            highlighted = hintHighlighted,
            onStartEditing = { editSession.onStartEdit(MiniInlineEditTarget.Hint, false) },
            onValueChange = { editSession.actions.onUpdateHint(it) },
            onStopEditing = { editSession.onStopEdit(MiniInlineEditTarget.Hint) },
            modifier = Modifier.fillMaxWidth().then(hintTagModifier),
          )
        }
      }
  }
}

/**
 * Proportionally scales `sp` typography inside miniature phone-screen controls while preserving
 * `dp` layout geometry and theme typography roles.
 */
@Composable
internal fun ScaledFontDensity(scale: Float, content: @Composable () -> Unit) {
  val density = LocalDensity.current
  CompositionLocalProvider(
    LocalDensity provides Density(density.density, fontScale = density.fontScale * scale),
    content = content,
  )
}

@Composable
private fun MiniMobileBottomBar(stepIndex: Int, totalSteps: Int, isLastQuestion: Boolean) {
  val colors = MaterialTheme.colorScheme
  val canGoBack = stepIndex > 0
  val backText = stringResource(UiRes.string.forms_back)
  val stepCounterText = stringResource(UiRes.string.forms_step_counter, stepIndex + 1, totalSteps)
  val primaryText =
    stringResource(if (isLastQuestion) UiRes.string.forms_review else UiRes.string.forms_next)

  Surface(
    modifier = Modifier.fillMaxWidth(),
    color = colors.surfaceContainer,
    contentColor = colors.onSurface,
    tonalElevation = 3.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      ScaledFontDensity(scale = 0.80f) {
        Layout(
          content = {
            MiniBackButton(label = backText, showLabel = true, enabled = canGoBack)
            MiniBackButton(label = backText, showLabel = false, enabled = canGoBack)
            MiniStepCounterChip(text = stepCounterText)
            MiniPrimaryButton(label = primaryText)
          },
          modifier =
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 5.dp, bottom = 3.dp),
        ) { measurables, constraints ->
          val gap = 4.dp.roundToPx()
          val loose = constraints.copy(minWidth = 0, minHeight = 0)
          val width = constraints.maxWidth
          val primary = measurables[3].measure(loose)
          val chip =
            measurables[2].measure(
              loose.copy(maxWidth = (width - primary.width - gap).coerceAtLeast(0))
            )
          val fullBack = measurables[0].measure(loose)
          val useFullBack = fullBack.width + chip.width + primary.width + 2 * gap <= width
          val back =
            if (useFullBack) {
              fullBack
            } else {
              measurables[1].measure(
                loose.copy(
                  maxWidth = (width - primary.width - chip.width - 2 * gap).coerceAtLeast(0)
                )
              )
            }
          val height =
            maxOf(primary.height, chip.height, back.height)
              .coerceIn(constraints.minHeight, constraints.maxHeight)
          layout(width, height) {
            back.placeRelative(0, (height - back.height) / 2)
            primary.placeRelative(width - primary.width, (height - primary.height) / 2)
            val chipMinX = back.width + gap
            val chipMaxX = width - primary.width - gap - chip.width
            val chipX =
              if (chipMaxX >= chipMinX) ((width - chip.width) / 2).coerceIn(chipMinX, chipMaxX)
              else chipMinX
            chip.placeRelative(chipX, (height - chip.height) / 2)
          }
        }
      }
      Box(
        modifier =
          Modifier.padding(top = 2.dp, bottom = 5.dp)
            .width(54.dp)
            .height(2.5.dp)
            .clip(CircleShape)
            .background(colors.onSurface.copy(alpha = SurfaceAlphas.MEDIUM))
      )
    }
  }
}

@Composable
private fun MiniBackButton(label: String, showLabel: Boolean, enabled: Boolean) {
  val colors = MaterialTheme.colorScheme
  val borderColor =
    if (enabled) colors.outline else colors.onSurface.copy(alpha = SurfaceAlphas.MUTED)
  val contentColor =
    if (enabled) colors.primary else colors.onSurface.copy(alpha = SurfaceAlphas.DISABLED)
  Row(
    modifier =
      Modifier.clip(RoundedCornerShape(50))
        .background(Color.Transparent)
        .border(1.dp, borderColor, RoundedCornerShape(50))
        .padding(horizontal = if (showLabel) 5.5.dp else 4.5.dp, vertical = 2.5.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Icon(
      imageVector = Icons.AutoMirrored.Filled.ArrowBack,
      contentDescription = null,
      tint = contentColor,
      modifier = Modifier.size(9.dp),
    )
    if (showLabel) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = contentColor,
        maxLines = 1,
        softWrap = false,
      )
    }
  }
}

@Composable
private fun MiniStepCounterChip(text: String) {
  val colors = MaterialTheme.colorScheme
  Row(
    modifier =
      Modifier.clip(RoundedCornerShape(5.dp))
        .border(1.dp, colors.outline, RoundedCornerShape(5.dp))
        .padding(horizontal = 4.5.dp, vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = colors.onSurface,
      maxLines = 1,
      softWrap = false,
    )
    Icon(
      imageVector = Icons.Default.KeyboardArrowUp,
      contentDescription = null,
      tint = colors.primary,
      modifier = Modifier.size(10.dp),
    )
  }
}

@Composable
private fun MiniPrimaryButton(label: String) {
  val colors = MaterialTheme.colorScheme
  Row(
    modifier =
      Modifier.clip(RoundedCornerShape(50))
        .background(colors.primary)
        .padding(horizontal = 6.5.dp, vertical = 2.5.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.Medium,
      color = colors.onPrimary,
      maxLines = 1,
      softWrap = false,
    )
    Icon(
      imageVector = Icons.AutoMirrored.Filled.ArrowForward,
      contentDescription = null,
      tint = colors.onPrimary,
      modifier = Modifier.size(9.dp),
    )
  }
}
