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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.FormSubmissionsGroup
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.app.domain.model.SubmissionViewer
import org.openforis.collectone.app.domain.model.updatedAtLabel
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_form_action_subtitle
import org.openforis.collectone.app.resources.app_latest
import org.openforis.collectone.app.resources.app_more_submission_actions
import org.openforis.collectone.app.resources.app_share_pdf
import org.openforis.collectone.app.resources.app_share_submission_pdf
import org.openforis.collectone.app.resources.app_submission_details
import org.openforis.collectone.app.resources.app_target_no_feature
import org.openforis.collectone.app.resources.app_target_no_feature_with_location
import org.openforis.collectone.app.resources.app_target_with_entity
import org.openforis.collectone.app.ui.common.collectorNameText
import org.openforis.collectone.app.ui.datacollection.SubmissionDetailsUiState
import org.openforis.collectone.app.ui.datacollection.entity.DetailsOverflowMenu
import org.openforis.collectone.app.ui.datacollection.entity.downloadPdfMenuAction
import org.openforis.collectone.app.ui.text.coordinatesText
import org.openforis.collectone.app.ui.text.targetTypeText
import org.openforis.collectone.core.forms.ui.BadgeTone
import org.openforis.collectone.core.forms.ui.TonalBadge
import org.openforis.collectone.core.forms.ui.controls.AssistChip
import org.openforis.collectone.core.forms.ui.controls.IconButton
import org.openforis.collectone.core.forms.ui.controls.OutlinedCard

/**
 * Shared component that renders chronological submissions grouped by form ([FormSubmissionsGroup])
 * as a single expandable list. Clicking a submission row or its expando chevron toggles its full
 * question-and-answer details inline ([expandedSubmission]) on both web and mobile.
 */
@Composable
internal fun FormGroupedSubmissionsSection(
  groups: List<FormSubmissionsGroup>,
  viewer: SubmissionViewer,
  showTargetEntityLabel: Boolean,
  showFormActionSubtitle: Boolean,
  onSelectSubmission: (SubmissionPreviewItem) -> Unit,
  expandedSubmission: SubmissionDetailsUiState? = null,
  onSharePdf: ((String) -> Unit)? = null,
  onCycleSyncStatus: ((String) -> Unit)? = null,
  isSidePanel: Boolean = false,
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    groups.forEach { group ->
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        FormGroupHeader(form = group.form, showFormActionSubtitle = showFormActionSubtitle)

        group.submissions.forEachIndexed { index, sub ->
          val expandedDetails = expandedSubmission?.takeIf { it.submission.id == sub.id }
          ExpandableSubmissionCard(
            sub = sub,
            isLatest = index == 0 && !showTargetEntityLabel,
            viewer = viewer,
            showTargetEntityLabel = showTargetEntityLabel,
            expandedDetails = expandedDetails,
            onToggle = { onSelectSubmission(sub) },
            onSharePdf = onSharePdf?.let { share -> { share(sub.id) } },
            onCycleSyncStatus = onCycleSyncStatus?.let { cycle -> { cycle(sub.id) } },
            isSidePanel = isSidePanel,
          )
        }
      }
    }
  }
}

@Composable
private fun FormGroupHeader(form: FormPreviewItem, showFormActionSubtitle: Boolean) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.Description,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(13.dp),
        )
        Text(
          text = form.title,
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      if (showFormActionSubtitle) {
        Text(
          text = stringResource(Res.string.app_form_action_subtitle, form.ctaLabel, form.version),
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}

@Composable
private fun ExpandableSubmissionCard(
  sub: SubmissionPreviewItem,
  isLatest: Boolean,
  viewer: SubmissionViewer,
  showTargetEntityLabel: Boolean,
  expandedDetails: SubmissionDetailsUiState?,
  onToggle: () -> Unit,
  onSharePdf: (() -> Unit)?,
  onCycleSyncStatus: (() -> Unit)?,
  isSidePanel: Boolean,
) {
  val isExpanded = expandedDetails != null
  OutlinedCard(
    onClick = onToggle,
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.small,
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        SubmissionRowSummary(
          sub = sub,
          isLatest = isLatest,
          viewer = viewer,
          showTargetEntityLabel = showTargetEntityLabel,
          modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onToggle, modifier = Modifier.size(32.dp)) {
          Icon(
            imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            contentDescription = stringResource(Res.string.app_submission_details),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
          )
        }
      }

      AnimatedVisibility(visible = isExpanded) {
        if (expandedDetails != null) {
          SubmissionInlineDetails(
            uiState = expandedDetails,
            onSharePdf = onSharePdf,
            onCycleSyncStatus = onCycleSyncStatus,
            isSidePanel = isSidePanel,
          )
        }
      }
    }
  }
}

@Composable
private fun SubmissionRowSummary(
  sub: SubmissionPreviewItem,
  isLatest: Boolean,
  viewer: SubmissionViewer,
  showTargetEntityLabel: Boolean,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
    if (showTargetEntityLabel) {
      val location = sub.location
      val targetDisplayLabel =
        if (sub.hasAttachedEntity) {
          stringResource(
            Res.string.app_target_with_entity,
            sub.targetTypeText.resolve(),
            sub.entityLabel,
          )
        } else if (location != null) {
          stringResource(
            Res.string.app_target_no_feature_with_location,
            sub.targetTypeText.resolve(),
            coordinatesText(location).resolve(),
          )
        } else {
          stringResource(Res.string.app_target_no_feature, sub.targetTypeText.resolve())
        }
      Text(
        text = targetDisplayLabel,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
    Row(
      horizontalArrangement = Arrangement.spacedBy(5.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Icon(
        imageVector = Icons.Outlined.Person,
        contentDescription = null,
        tint =
          if (showTargetEntityLabel) {
            MaterialTheme.colorScheme.onSurfaceVariant
          } else {
            MaterialTheme.colorScheme.onSurface
          },
        modifier = Modifier.padding(top = MetadataIconTopInset).size(13.dp),
      )
      Text(
        text = collectorNameText(viewer, sub).resolve(),
        style =
          if (showTargetEntityLabel) {
            MaterialTheme.typography.labelSmall
          } else {
            MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
          },
        color =
          if (showTargetEntityLabel) {
            MaterialTheme.colorScheme.onSurfaceVariant
          } else {
            MaterialTheme.colorScheme.onSurface
          },
      )
      if (isLatest) {
        TonalBadge(text = stringResource(Res.string.app_latest), tone = BadgeTone.SECONDARY)
      }
    }
    Row(
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.Schedule,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = MetadataIconTopInset).size(11.dp),
      )
      Text(
        text = "${sub.updatedAtLabel} • ${sub.formVersion}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun SubmissionInlineDetails(
  uiState: SubmissionDetailsUiState,
  onSharePdf: (() -> Unit)?,
  onCycleSyncStatus: (() -> Unit)?,
  isSidePanel: Boolean,
) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    if (isSidePanel && onSharePdf != null) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        DetailsOverflowMenu(
          actions = listOf(downloadPdfMenuAction(onSharePdf)),
          contentDescription = stringResource(Res.string.app_more_submission_actions),
        )
      }
    } else if (!isSidePanel && (uiState.showsSyncStatus || onSharePdf != null)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (uiState.showsSyncStatus) {
          SyncStatusIndicatorBadge(
            syncStatus = uiState.submission.syncStatus,
            onClick = onCycleSyncStatus,
          )
        }
        if (onSharePdf != null) {
          AssistChip(
            onClick = onSharePdf,
            label = {
              Text(
                text = stringResource(Res.string.app_share_pdf),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                softWrap = false,
              )
            },
            leadingIcon = {
              Icon(
                imageVector = Icons.Outlined.Share,
                contentDescription = stringResource(Res.string.app_share_submission_pdf),
                modifier = Modifier.size(12.dp),
              )
            },
          )
        }
      }
    }
    SubmissionFieldsList(uiState = uiState, isSidePanel = isSidePanel)
  }
}
