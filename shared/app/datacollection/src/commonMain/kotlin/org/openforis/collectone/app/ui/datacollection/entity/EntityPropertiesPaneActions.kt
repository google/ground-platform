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
package org.openforis.collectone.app.ui.datacollection.entity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.TableRows
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_collect_data
import org.openforis.collectone.app.resources.app_form_action_completed
import org.openforis.collectone.app.resources.app_history_count
import org.openforis.collectone.app.resources.app_no_submissions_yet
import org.openforis.collectone.app.resources.app_pending_uploads
import org.openforis.collectone.app.resources.app_show_in_table
import org.openforis.collectone.app.resources.app_submissions_stored_offline
import org.openforis.collectone.app.resources.app_view_submission_history
import org.openforis.collectone.app.ui.common.horizontalScrollWithMouseDrag
import org.openforis.collectone.app.ui.datacollection.EntityDetailsActions
import org.openforis.collectone.app.ui.datacollection.EntityDetailsUiState
import org.openforis.collectone.app.ui.datacollection.FormLauncher
import org.openforis.collectone.app.ui.text.typeText
import org.openforis.collectone.core.forms.ui.controls.AssistChip
import org.openforis.collectone.core.forms.ui.controls.FilledTonalButton
import org.openforis.collectone.core.forms.ui.controls.clickable

/** Bottom action row of the web entity details card (`Show in table` plus [trailingWebActions]). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EntityWebFooterActions(
  onShowInTable: () -> Unit,
  trailingWebActions: @Composable () -> Unit,
) {
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    EntityDetailsActionButton(
      text = stringResource(Res.string.app_show_in_table),
      icon = Icons.Outlined.TableRows,
      onClick = onShowInTable,
    )
    trailingWebActions()
  }
}

/** Compact tonal action button for the web entity details footer row. */
@Composable
fun EntityDetailsActionButton(
  text: String,
  icon: ImageVector,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  FilledTonalButton(
    onClick = onClick,
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    modifier = modifier,
  ) {
    Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
    Spacer(modifier = Modifier.width(6.dp))
    Text(text = text, style = MaterialTheme.typography.labelMedium, maxLines = 1)
  }
}

/**
 * Row of mobile entity actions under the sheet header: the data collection buttons of the forms
 * available for the entity, and pending `Uploads`. The row scrolls horizontally when the buttons
 * don't fit. The Navigate and Share actions live in the sheet header next to the Close button.
 */
@Composable
internal fun EntityActionsRow(uiState: EntityDetailsUiState, actions: EntityDetailsActions) {
  val entity = uiState.entity
  val pendingCount = uiState.pendingUploadCount
  val launchers = uiState.formLaunchers
  if (launchers.isEmpty() && pendingCount == 0) return
  Row(
    modifier = Modifier.fillMaxWidth().horizontalScrollWithMouseDrag(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    launchers.forEach { (form, isEnabled) ->
      FilledTonalButton(
        onClick = { actions.launchFormForEntity(entity.id, form.id) },
        enabled = isEnabled,
        colors = dataCollectionButtonColors(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
      ) {
        Icon(
          // Filled check marks the completed state; outlined form icon marks actionable.
          imageVector = if (isEnabled) Icons.Outlined.Description else Icons.Filled.CheckCircle,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text =
            if (isEnabled) form.ctaLabel
            else stringResource(Res.string.app_form_action_completed, form.ctaLabel),
          style = MaterialTheme.typography.labelLarge,
          maxLines = 1,
          softWrap = false,
        )
      }
    }
    if (pendingCount > 0) {
      AssistChip(
        onClick = { actions.openUploadsForEntity(entity.id) },
        label = {
          Text(pluralStringResource(Res.plurals.app_pending_uploads, pendingCount, pendingCount))
        },
        leadingIcon = {
          Icon(
            imageVector = Icons.Outlined.CloudUpload,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
        },
      )
    }
  }
}

/**
 * Colors of the data collection buttons of a map feature: a light surface container tone, so
 * several of them side by side don't outweigh the feature's details.
 */
@Composable
private fun dataCollectionButtonColors(): ButtonColors =
  ButtonDefaults.filledTonalButtonColors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    contentColor = MaterialTheme.colorScheme.onSurface,
  )

/**
 * Organizer-defined data collection buttons ([launchers]) for the map feature with [entityId],
 * limited to the forms the survey designer made available on the current platform. On mobile they
 * open the one-question-per-screen runner over the map; on web they open the same form in the
 * right-hand panel's compact layout (`WebDataCollectionCard`), both through [onLaunchForm]. The
 * optional [notice] (the active survey notice) is shown under the buttons.
 */
@Composable
internal fun EntityDataCollectionLaunchers(
  entityId: String,
  launchers: List<FormLauncher>,
  onLaunchForm: (entityId: String, formId: String) -> Unit,
  notice: String? = null,
) {
  if (launchers.isEmpty()) return
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    DetailsSectionHeading(stringResource(Res.string.app_collect_data))
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScrollWithMouseDrag(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      launchers.forEach { (form, isEnabled) ->
        FilledTonalButton(
          onClick = { onLaunchForm(entityId, form.id) },
          enabled = isEnabled,
          shape = MaterialTheme.shapes.small,
          colors = dataCollectionButtonColors(),
        ) {
          Icon(
            // Filled check marks the completed state; outlined form icon marks actionable.
            imageVector = if (isEnabled) Icons.Outlined.Description else Icons.Filled.CheckCircle,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            if (isEnabled) form.ctaLabel
            else stringResource(Res.string.app_form_action_completed, form.ctaLabel)
          )
        }
      }
    }
    notice?.let {
      Text(
        text = it,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

/**
 * Mobile click-through from an entity's properties to its history ("History (n) ›"), the
 * submissions [EntitySubmissionsPane] lists. On web they are in the details card's `History` tab
 * instead.
 */
@Composable
internal fun EntitySubmissionsLink(uiState: EntityDetailsUiState, onClick: () -> Unit) {
  val entity = uiState.entity
  val isOffline = !uiState.isOnline
  val availableCount =
    if (isOffline) {
      uiState.submissionGroups.sumOf { it.submissions.size }
    } else {
      entity.submissionCount
    }
  // Laid out like a row of the searchable list, flush with the content around it.
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.small)
        .clickable(onClick = onClick)
        .padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Icon(
      imageVector = Icons.Outlined.Description,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = stringResource(Res.string.app_history_count, availableCount),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text =
          when {
            isOffline -> stringResource(Res.string.app_submissions_stored_offline)
            availableCount == 0 -> stringResource(Res.string.app_no_submissions_yet)
            else ->
              stringResource(
                Res.string.app_view_submission_history,
                entity.typeText.resolve().lowercase(),
              )
          },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Icon(
      imageVector = Icons.Outlined.ChevronRight,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
