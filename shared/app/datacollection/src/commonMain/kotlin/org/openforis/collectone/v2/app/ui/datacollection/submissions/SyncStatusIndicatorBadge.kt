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
package org.openforis.collectone.v2.app.ui.datacollection.submissions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material3.DropdownMenu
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.SyncStatus
import org.openforis.collectone.v2.app.resources.Res
import org.openforis.collectone.v2.app.resources.app_sync_all_changes_saved
import org.openforis.collectone.v2.app.resources.app_sync_synced_description
import org.openforis.collectone.v2.app.resources.app_sync_upload_failed_retry
import org.openforis.collectone.v2.app.resources.app_sync_uploading_changes
import org.openforis.collectone.v2.app.resources.app_sync_uploading_description
import org.openforis.collectone.v2.core.forms.ui.controls.DropdownMenuItem
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.clickable

/**
 * Material Design 3 status icon indicating whether a map feature (`GeospatialEntityItem`) or form
 * submission (`SubmissionPreviewItem`) is [SyncStatus.UPLOADING], [SyncStatus.SYNCED], or
 * [SyncStatus.FAILED]. Modeled after Google apps (Drive/Docs/Photos): small subtle icon with tap
 * popup.
 */
@Composable
internal fun SyncStatusIndicatorBadge(
  syncStatus: SyncStatus,
  modifier: Modifier = Modifier,
  countSuffix: String? = null,
  isHighlighted: Boolean = false,
  onClick: (() -> Unit)? = null,
) {
  var showPopup by remember { mutableStateOf(false) }

  val (icon, tint, desc) =
    when (syncStatus) {
      SyncStatus.UPLOADING ->
        Triple(
          Icons.Outlined.CloudUpload,
          MaterialTheme.colorScheme.primary,
          stringResource(Res.string.app_sync_uploading_changes),
        )
      SyncStatus.SYNCED ->
        Triple(
          Icons.Outlined.CloudDone,
          MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
          stringResource(Res.string.app_sync_all_changes_saved),
        )
      SyncStatus.FAILED ->
        Triple(
          Icons.Outlined.CloudOff,
          MaterialTheme.colorScheme.error,
          stringResource(Res.string.app_sync_upload_failed_retry),
        )
    }

  Box(modifier = modifier) {
    Surface(
      shape = CircleShape,
      color =
        if (isHighlighted) {
          when (syncStatus) {
            SyncStatus.UPLOADING -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
            SyncStatus.SYNCED -> MaterialTheme.colorScheme.surfaceContainerHigh
            SyncStatus.FAILED -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
          }
        } else {
          Color.Transparent
        },
      contentColor = tint,
      modifier =
        Modifier.clip(CircleShape).clickable {
          if (onClick != null) {
            onClick()
          } else {
            showPopup = true
          }
        },
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = desc,
          tint = tint,
          modifier = Modifier.size(16.dp),
        )
        if (countSuffix != null) {
          Text(
            text = countSuffix,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = tint,
          )
        }
      }
    }

    if (showPopup) {
      DropdownMenu(
        expanded = showPopup,
        onDismissRequest = { showPopup = false },
      ) {
        DropdownMenuItem(
          text = {
            Column(modifier = Modifier.padding(4.dp)) {
              Text(
                text = desc,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = syncStatusDescription(syncStatus),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          },
          onClick = {
            showPopup = false
            onClick?.invoke()
          },
        )
      }
    }
  }
}

/** Localized longer description of [syncStatus], shown in the sync status popup. */
@Composable
private fun syncStatusDescription(syncStatus: SyncStatus): String =
  stringResource(
    when (syncStatus) {
      SyncStatus.UPLOADING -> Res.string.app_sync_uploading_description
      SyncStatus.SYNCED -> Res.string.app_sync_synced_description
      SyncStatus.FAILED -> Res.string.app_sync_upload_failed_retry
    }
  )
