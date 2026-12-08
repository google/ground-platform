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
package org.openforis.collectone.ui.compact

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.ui.controls.Button
import org.openforis.collectone.ui.controls.OutlinedButton
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.isDenseDensity
import org.openforis.collectone.ui.resources.Res
import org.openforis.collectone.ui.resources.forms_cancel
import org.openforis.collectone.ui.resources.forms_progress_answered_count
import org.openforis.collectone.ui.resources.forms_progress_pending_count
import org.openforis.collectone.ui.resources.forms_progress_skipped_count
import org.openforis.collectone.ui.resources.forms_questions_need_attention
import org.openforis.collectone.ui.resources.forms_review_and_submit
import org.openforis.collectone.ui.resources.forms_submit

@Composable
internal fun CompactFormFooter(
  progress: CompactFormProgress,
  isValid: Boolean,
  submissionResult: FinalizationResult?,
  onCancel: (() -> Unit)?,
  onSubmit: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val dense = isDenseDensity()
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(if (dense) 6.dp else 8.dp),
  ) {
    HorizontalDivider(color = colors.outlineVariant)
    if (submissionResult is FinalizationResult.ValidationFailure) {
      CompactValidationErrorBanner(errorCount = submissionResult.errors.size, dense = dense)
    }
    CompactFooterActionsRow(
      progress = progress,
      isValid = isValid,
      dense = dense,
      onCancel = onCancel,
      onSubmit = onSubmit,
    )
  }
}

@Composable
private fun CompactValidationErrorBanner(errorCount: Int, dense: Boolean) {
  val colors = MaterialTheme.colorScheme
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.small,
    color = colors.errorContainer,
    contentColor = colors.onErrorContainer,
  ) {
    Text(
      text =
        pluralStringResource(Res.plurals.forms_questions_need_attention, errorCount, errorCount),
      style = MaterialTheme.typography.labelMedium,
      modifier =
        Modifier.padding(
          horizontal = if (dense) 8.dp else 12.dp,
          vertical = if (dense) 5.dp else 8.dp,
        ),
    )
  }
}

@Composable
private fun CompactFooterActionsRow(
  progress: CompactFormProgress,
  isValid: Boolean,
  dense: Boolean,
  onCancel: (() -> Unit)?,
  onSubmit: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val buttonModifier = if (dense) Modifier.heightIn(min = 32.dp) else Modifier
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(if (dense) 6.dp else 8.dp),
  ) {
    Text(
      text =
        buildList {
            add(stringResource(Res.string.forms_progress_answered_count, progress.answered))
            if (progress.skipped > 0) {
              add(stringResource(Res.string.forms_progress_skipped_count, progress.skipped))
            }
            if (progress.pending > 0) {
              add(stringResource(Res.string.forms_progress_pending_count, progress.pending))
            }
          }
          .joinToString(" • "),
      style = MaterialTheme.typography.labelSmall,
      color = colors.onSurfaceVariant,
      modifier = Modifier.weight(1f),
      maxLines = 2,
    )
    if (onCancel != null) {
      OutlinedButton(
        onClick = onCancel,
        modifier = buttonModifier,
        contentPadding =
          if (dense) PaddingValues(horizontal = 10.dp, vertical = 4.dp)
          else PaddingValues(horizontal = 14.dp),
      ) {
        Text(stringResource(Res.string.forms_cancel), softWrap = false)
      }
    }
    Button(
      onClick = onSubmit,
      modifier = buttonModifier,
      contentPadding =
        if (dense) PaddingValues(horizontal = 14.dp, vertical = 4.dp)
        else PaddingValues(horizontal = 18.dp),
    ) {
      Text(
        stringResource(
          if (isValid) Res.string.forms_submit else Res.string.forms_review_and_submit
        ),
        softWrap = false,
      )
    }
  }
}
