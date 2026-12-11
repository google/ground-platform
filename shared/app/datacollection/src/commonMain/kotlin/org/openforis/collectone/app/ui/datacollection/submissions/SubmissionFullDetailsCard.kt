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
package org.openforis.collectone.app.ui.datacollection.submissions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.updatedAtLabel
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_collected_at
import org.openforis.collectone.app.resources.app_data_collector
import org.openforis.collectone.app.resources.app_more_submission_actions
import org.openforis.collectone.app.resources.app_schema_version
import org.openforis.collectone.app.resources.app_target_no_feature
import org.openforis.collectone.app.resources.app_target_no_feature_with_location
import org.openforis.collectone.app.resources.app_target_with_entity
import org.openforis.collectone.app.resources.app_view_pdf
import org.openforis.collectone.app.ui.common.collectorAttributionText
import org.openforis.collectone.app.ui.datacollection.SubmissionDetailsUiState
import org.openforis.collectone.app.ui.datacollection.entity.DetailsOverflowMenu
import org.openforis.collectone.app.ui.datacollection.entity.downloadPdfMenuAction
import org.openforis.collectone.app.ui.datacollection.media.MediaFieldPreview
import org.openforis.collectone.app.ui.datacollection.media.resolveSubmissionMediaField
import org.openforis.collectone.app.ui.text.coordinatesText
import org.openforis.collectone.app.ui.text.targetTypeText
import org.openforis.collectone.app.ui.text.wayfindingBadge
import org.openforis.collectone.ui.BadgeTone
import org.openforis.collectone.ui.TonalBadge
import org.openforis.collectone.ui.choice.ChoiceColorPillsRow
import org.openforis.collectone.ui.choice.ChoiceImageRegistry
import org.openforis.collectone.ui.controls.AssistChip
import org.openforis.collectone.ui.controls.IconButton
import org.openforis.collectone.ui.controls.OutlinedCard

/**
 * Nudges a small leading icon down so that, top-aligned, it sits on the first line of the label
 * beside it instead of floating at the middle of a label that wraps.
 */
internal val MetadataIconTopInset = 2.dp

/**
 * Full Submission Details Card shown when a submission in a 1:N list or List view is clicked.
 * - [onViewPdf]: opens the submission's PDF in the device's PDF viewer on mobile (`View PDF`);
 *   downloads it from the web side panel's overflow menu.
 * - [onCycleSyncStatus]: tapping the mobile sync status badge (mock uploads in the workbench). The
 *   badge shows only for this device's own uploads ([SubmissionDetailsUiState.showsSyncStatus]).
 * - [isSidePanel]: the web layout, with an overflow menu instead of the mobile sync status and View
 *   PDF chips, and distance and bearing badges on geometry answers.
 */
@Composable
fun SubmissionFullDetailsCard(
  uiState: SubmissionDetailsUiState,
  backLabel: String,
  onBack: () -> Unit,
  onViewPdf: () -> Unit,
  onCycleSyncStatus: () -> Unit = {},
  isSidePanel: Boolean = false,
  showBackButton: Boolean = true,
  showHeader: Boolean = true,
  showTitle: Boolean = true,
) {
  val submission = uiState.submission
  // The card uses the same container color as the answer blocks so the submission reads as one
  // document-like surface, set apart from the surrounding panel by a subtle outline.
  OutlinedCard(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      if (showHeader) {
        SubmissionDetailsHeader(
          formTitle = submission.formTitle,
          backLabel = backLabel,
          onBack = onBack,
          onViewPdf = onViewPdf,
          isSidePanel = isSidePanel,
          showBackButton = showBackButton,
          showTitle = showTitle,
        )
      }

      SubmissionActionsRow(
        uiState = uiState,
        isSidePanel = isSidePanel,
        onViewPdf = onViewPdf,
        onCycleSyncStatus = onCycleSyncStatus,
      )

      SubmissionMetadataSection(uiState = uiState)

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      SubmissionFieldsList(uiState = uiState, isSidePanel = isSidePanel)
    }
  }
}

@Composable
private fun SubmissionDetailsHeader(
  formTitle: String,
  backLabel: String,
  onBack: () -> Unit,
  onViewPdf: () -> Unit,
  isSidePanel: Boolean,
  showBackButton: Boolean,
  showTitle: Boolean,
) {
  // Header: back arrow navigation, form title, and (side panel) overflow menu. Hosts that already
  // show the form title and actions (e.g. a tab or their own header) hide it.
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    if (showBackButton) {
      IconButton(onClick = { onBack() }, modifier = Modifier.size(28.dp)) {
        Icon(
          imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
          contentDescription = backLabel,
          tint = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.size(18.dp),
        )
      }
    }
    if (showTitle) {
      Text(
        text = formTitle,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f),
      )
    } else {
      Spacer(modifier = Modifier.weight(1f))
    }
    if (isSidePanel) {
      DetailsOverflowMenu(
        actions = listOf(downloadPdfMenuAction(onViewPdf)),
        contentDescription = stringResource(Res.string.app_more_submission_actions),
      )
    }
  }
}

@Composable
private fun SubmissionActionsRow(
  uiState: SubmissionDetailsUiState,
  isSidePanel: Boolean,
  onViewPdf: () -> Unit,
  onCycleSyncStatus: () -> Unit,
) {
  val submission = uiState.submission
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (!isSidePanel) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        // The cloud icon is for this device's own uploads, not for what others uploaded.
        if (uiState.showsSyncStatus) {
          SyncStatusIndicatorBadge(
            syncStatus = submission.syncStatus,
            onClick = onCycleSyncStatus,
          )
        }

        AssistChip(
          onClick = { onViewPdf() },
          label = {
            Text(
              text = stringResource(Res.string.app_view_pdf),
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              softWrap = false,
            )
          },
          leadingIcon = {
            Icon(
              imageVector = Icons.Outlined.PictureAsPdf,
              contentDescription = null,
              modifier = Modifier.size(12.dp),
            )
          },
        )
      }
    }

    Text(
      text = stringResource(Res.string.app_schema_version, submission.formVersion),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      softWrap = false,
    )
  }
}

@Composable
private fun SubmissionMetadataSection(uiState: SubmissionDetailsUiState) {
  val submission = uiState.submission
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    val location = submission.location
    val detailTargetLabel =
      if (submission.hasAttachedEntity) {
        stringResource(
          Res.string.app_target_with_entity,
          submission.targetTypeText.resolve(),
          submission.entityLabel,
        )
      } else if (location != null) {
        stringResource(
          Res.string.app_target_no_feature_with_location,
          submission.targetTypeText.resolve(),
          coordinatesText(location).resolve(),
        )
      } else {
        stringResource(Res.string.app_target_no_feature, submission.targetTypeText.resolve())
      }
    Text(
      text = detailTargetLabel,
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
      color = MaterialTheme.colorScheme.primary,
    )
    SubmissionMetadataRow(
      icon = Icons.Outlined.Person,
      text =
        stringResource(
          Res.string.app_data_collector,
          collectorAttributionText(uiState.viewer, submission).resolve(),
        ),
    )
    SubmissionMetadataRow(
      icon = Icons.Outlined.Schedule,
      text = stringResource(Res.string.app_collected_at, submission.updatedAtLabel),
    )
  }
}

@Composable
private fun SubmissionMetadataRow(icon: ImageVector, text: String) {
  Row(
    verticalAlignment = Alignment.Top,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(top = MetadataIconTopInset).size(12.dp),
    )
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/**
 * Compact question-and-answer list for a submission, shared by [SubmissionFullDetailsCard] and the
 * inline expanded submission cards in [FormGroupedSubmissionsSection].
 */
@Composable
internal fun SubmissionFieldsList(
  uiState: SubmissionDetailsUiState,
  isSidePanel: Boolean = false,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    uiState.submission.fields.forEach { field ->
      val fieldWayfindingBadge = wayfindingBadge(uiState.fieldWayfinding[field])
      val coloredAnswers =
        remember(field.questionName, field.answerValue, uiState.formDefs) {
          ChoiceImageRegistry.resolveChoiceAnswerColors(
            questionName = field.questionName,
            answerValue = field.answerValue,
            formDefs = uiState.formDefs,
          )
        }
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = field.questionLabel,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.fillMaxWidth(),
        )
        val mediaRef =
          remember(uiState.submission.id, uiState.submission.mediaAttachments, field.answerValue) {
            resolveSubmissionMediaField(uiState.submission, field.answerValue)
          }
        if (mediaRef != null) {
          MediaFieldPreview(ref = mediaRef)
        } else if (coloredAnswers.isNotEmpty()) {
          ChoiceColorPillsRow(items = coloredAnswers)
        } else {
          Text(
            text = field.answerValue,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
        // Distance and bearing to a geometry answer go below the label and value, so every
        // answer keeps the same label-over-value layout at the full width of the card.
        if (isSidePanel && fieldWayfindingBadge.isNotEmpty()) {
          TonalBadge(
            text = "➤ $fieldWayfindingBadge",
            tone = BadgeTone.WARNING,
            monospace = true,
          )
        }
      }
    }
  }
}
