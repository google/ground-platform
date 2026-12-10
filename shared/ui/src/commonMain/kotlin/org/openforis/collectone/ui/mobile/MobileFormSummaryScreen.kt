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
package org.openforis.collectone.ui.mobile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.core.forms.model.ValidationStatus
import org.openforis.collectone.ui.BadgeTone
import org.openforis.collectone.ui.FormRunnerViewModel
import org.openforis.collectone.ui.SurfaceAlphas
import org.openforis.collectone.ui.TonalBadge
import org.openforis.collectone.ui.choice.ChoiceColorPillsRow
import org.openforis.collectone.ui.choice.ChoiceImageRegistry
import org.openforis.collectone.ui.controls.Card
import org.openforis.collectone.ui.controls.IconButton
import org.openforis.collectone.ui.controls.OutlinedCard
import org.openforis.collectone.ui.controls.clickable
import org.openforis.collectone.ui.fieldValueDisplayText
import org.openforis.collectone.ui.resolve
import org.openforis.collectone.ui.resources.Res
import org.openforis.collectone.ui.resources.forms_cannot_submit_errors
import org.openforis.collectone.ui.resources.forms_edit
import org.openforis.collectone.ui.resources.forms_form_finalized
import org.openforis.collectone.ui.resources.forms_invalid_badge
import org.openforis.collectone.ui.resources.forms_issue_count
import org.openforis.collectone.ui.resources.forms_location_metadata_notice
import org.openforis.collectone.ui.resources.forms_ready_to_submit
import org.openforis.collectone.ui.resources.forms_review_answers
import org.openforis.collectone.ui.resources.forms_review_answers_hint
import org.openforis.collectone.ui.resources.forms_validation_error_item

/**
 * The pre-submission review: whether the form can be submitted, the result of a submission attempt,
 * and every relevant question with its answer (see [ReviewSection] for how they are grouped into
 * cards).
 */
@Composable
internal fun FormSummaryScreenContent(controller: FormRunnerViewModel) {
  val colors = MaterialTheme.colorScheme
  val uiState by controller.uiState.collectAsState()
  val state = uiState.formState
  val reviewSections = remember(uiState.steps) { buildReviewSections(uiState.steps) }
  val subResult = uiState.submissionResult

  // The review sits directly on the page background, without a container of its own.
  Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(Res.string.forms_review_answers),
          style =
            MaterialTheme.typography.titleMedium.copy(
              fontWeight = FontWeight.Bold,
              color = colors.onSurface,
            ),
        )
        Text(
          text = stringResource(Res.string.forms_review_answers_hint),
          style = MaterialTheme.typography.bodySmall.copy(color = colors.onSurfaceVariant),
        )
      }
      TonalBadge(
        text =
          if (state.isValid) {
            stringResource(Res.string.forms_ready_to_submit)
          } else {
            pluralStringResource(
              Res.plurals.forms_issue_count,
              state.validationErrors.size,
              state.validationErrors.size,
            )
          },
        tone = if (state.isValid) BadgeTone.PRIMARY else BadgeTone.ERROR,
      )
    }

    if (subResult != null) {
      SubmissionResultBanner(subResult, controller)
    }

    LocationMetadataNoticeBanner()

    // Every relevant question, one card per standalone question, repeat entry, and page group.
    reviewSections.forEach { section -> ReviewSectionCard(section, controller) }
  }
}

@Composable
private fun LocationMetadataNoticeBanner() {
  val colors = MaterialTheme.colorScheme
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    colors =
      CardDefaults.cardColors(
        containerColor = colors.surfaceContainerLow,
        contentColor = colors.onSurfaceVariant,
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Outlined.LocationOn,
        contentDescription = null,
        tint = colors.primary,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = stringResource(Res.string.forms_location_metadata_notice),
        style = MaterialTheme.typography.bodySmall.copy(color = colors.onSurfaceVariant),
      )
    }
  }
}

@Composable
private fun SubmissionResultBanner(
  subResult: FinalizationResult,
  controller: FormRunnerViewModel,
) {
  val colors = MaterialTheme.colorScheme
  when (subResult) {
    is FinalizationResult.Success -> {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors =
          CardDefaults.cardColors(
            containerColor = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer,
          ),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = stringResource(Res.string.forms_form_finalized),
            style =
              MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Bold,
                color = colors.onPrimaryContainer,
              ),
          )
        }
      }
    }
    is FinalizationResult.ValidationFailure -> {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors =
          CardDefaults.cardColors(
            containerColor = colors.errorContainer,
            contentColor = colors.onErrorContainer,
          ),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text =
              pluralStringResource(
                Res.plurals.forms_cannot_submit_errors,
                subResult.errors.size,
                subResult.errors.size,
              ),
            style =
              MaterialTheme.typography.bodySmall.copy(
                fontWeight = FontWeight.Bold,
                color = colors.onErrorContainer,
              ),
          )
          subResult.errors.forEach { err ->
            Text(
              text =
                stringResource(
                  Res.string.forms_validation_error_item,
                  controller.questionTitleFor(err.fieldPath).resolve(),
                  err.message,
                ),
              style = MaterialTheme.typography.labelSmall.copy(color = colors.onErrorContainer),
              modifier = Modifier.clickable { controller.jumpToField(err.fieldPath) },
            )
          }
        }
      }
    }
  }
}

/**
 * One card of the review: a standalone question, or the questions of one repeat entry or page group
 * under the entry's or group's title. The outline turns to the error color when an answer in the
 * card is invalid.
 */
@Composable
private fun ReviewSectionCard(section: ReviewSection, controller: FormRunnerViewModel) {
  val colors = MaterialTheme.colorScheme
  val hasInvalidAnswer =
    section.questions.any { it.control.fieldState.validationStatus is ValidationStatus.Invalid }
  OutlinedCard(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    colors =
      CardDefaults.outlinedCardColors(
        containerColor = colors.surfaceContainerLow,
        contentColor = colors.onSurface,
      ),
    border =
      BorderStroke(
        width = 1.dp,
        color = if (hasInvalidAnswer) colors.error else colors.outlineVariant,
      ),
  ) {
    val title = section.title
    if (title != null) {
      Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
        if (section.context.isNotEmpty()) {
          Text(
            text = section.context.joinToString(" › "),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
          )
        }
        Text(
          text = title.resolve(),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = colors.onSurface,
          modifier = Modifier.semantics { heading() },
        )
      }
    }
    section.questions.forEachIndexed { index, question ->
      if (title != null || index > 0) {
        HorizontalDivider(color = colors.outlineVariant)
      }
      ReviewQuestionRow(question, controller)
    }
  }
}

/**
 * A question's label and answer on the review; tapping it (or its Edit icon) opens the question.
 */
@Composable
private fun ReviewQuestionRow(question: ReviewQuestion, controller: FormRunnerViewModel) {
  val colors = MaterialTheme.colorScheme
  val control = question.control
  val isInvalid = control.fieldState.validationStatus is ValidationStatus.Invalid
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .background(if (isInvalid) colors.errorContainer else Color.Transparent)
        .clickable { controller.jumpToField(control.canonicalPath) }
        .padding(horizontal = 12.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      if (question.context.isNotEmpty()) {
        Text(
          text = question.context.joinToString(" › "),
          style =
            MaterialTheme.typography.labelSmall.copy(
              color =
                if (isInvalid) colors.onErrorContainer.copy(alpha = SurfaceAlphas.STRONG)
                else colors.onSurfaceVariant
            ),
        )
      }
      Text(
        text = question.label,
        style =
          MaterialTheme.typography.bodyMedium.copy(
            fontWeight = FontWeight.SemiBold,
            color = if (isInvalid) colors.onErrorContainer else colors.onSurface,
          ),
      )
      ReviewQuestionAnswerValue(control = control, isInvalid = isInvalid)
    }
    if (isInvalid) {
      TonalBadge(
        text = stringResource(Res.string.forms_invalid_badge),
        tone = BadgeTone.ERROR,
      )
    }
    IconButton(onClick = { controller.jumpToField(control.canonicalPath) }) {
      Icon(
        imageVector = Icons.Outlined.Edit,
        contentDescription = stringResource(Res.string.forms_edit),
        tint = if (isInvalid) colors.onErrorContainer else colors.primary,
      )
    }
  }
}

@Composable
private fun ReviewQuestionAnswerValue(
  control: org.openforis.collectone.core.forms.model.ComponentState.ControlState,
  isInvalid: Boolean,
) {
  val colors = MaterialTheme.colorScheme
  val fieldState = control.fieldState
  val selectedValues =
    fieldState.value?.list_value?.values?.mapNotNull { it.string_value }?.filter { it.isNotBlank() }
      ?: fieldState.value?.scalar_value?.string_value?.split(' ')?.filter { it.isNotBlank() }
      ?: emptyList()
  val coloredSelections =
    if (!isInvalid && !fieldState.isEmpty) {
      ChoiceImageRegistry.resolveSelectedOptionColors(control.options, selectedValues)
    } else {
      emptyList()
    }
  if (coloredSelections.isNotEmpty()) {
    ChoiceColorPillsRow(
      items = coloredSelections,
      compact = true,
      modifier = Modifier.padding(top = 4.dp),
    )
  } else {
    Text(
      text = fieldValueDisplayText(fieldState.value, fieldState.dataType),
      style =
        MaterialTheme.typography.bodySmall.copy(
          color =
            when {
              isInvalid -> colors.onErrorContainer.copy(alpha = SurfaceAlphas.STRONG)
              fieldState.isEmpty -> colors.onSurfaceVariant
              else -> colors.primary
            }
        ),
    )
  }
}
