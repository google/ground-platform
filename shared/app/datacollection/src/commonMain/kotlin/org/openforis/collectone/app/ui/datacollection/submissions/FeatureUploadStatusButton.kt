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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.SyncStatus
import org.openforis.collectone.app.domain.model.UploadStatusCounts
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_retry_failed_uploads
import org.openforis.collectone.app.resources.app_upload_status_all_saved
import org.openforis.collectone.app.resources.app_upload_status_failed
import org.openforis.collectone.app.resources.app_upload_status_summary
import org.openforis.collectone.app.resources.app_upload_status_syncing_now
import org.openforis.collectone.app.resources.app_upload_status_uploading
import org.openforis.collectone.app.resources.app_view_uploads
import org.openforis.collectone.core.forms.ui.SurfaceAlphas
import org.openforis.collectone.core.forms.ui.controls.DropdownMenuItem
import org.openforis.collectone.core.forms.ui.controls.FilledTonalButton
import org.openforis.collectone.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.controls.clickable

/**
 * Upload status icon button for a map feature's header: mirrors the search bar's upload status
 * button (cloud icon + pending/failed transaction count) and opens the same status summary popup
 * scoped to this feature, with Retry and View uploads actions.
 */
@Composable
internal fun FeatureUploadStatusButton(
  counts: UploadStatusCounts,
  fallbackSyncStatus: SyncStatus,
  onRetryFailedUploads: () -> Unit,
  onOpenUploads: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val effectiveCounts = effectiveUploadCounts(counts, fallbackSyncStatus)
  val uploadingCount = effectiveCounts.uploading
  val failedCount = effectiveCounts.failed
  var showDetails by remember { mutableStateOf(false) }

  val (icon, tint, desc) =
    when {
      failedCount > 0 ->
        Triple(
          Icons.Outlined.CloudOff,
          MaterialTheme.colorScheme.error,
          pluralStringResource(Res.plurals.app_upload_status_failed, failedCount, failedCount),
        )
      uploadingCount > 0 ->
        Triple(
          Icons.Outlined.CloudUpload,
          MaterialTheme.colorScheme.primary,
          pluralStringResource(
            Res.plurals.app_upload_status_uploading,
            uploadingCount,
            uploadingCount,
          ),
        )
      else ->
        Triple(
          Icons.Outlined.CloudDone,
          MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = SurfaceAlphas.HIGH),
          stringResource(Res.string.app_upload_status_all_saved),
        )
    }

  Box(modifier = modifier) {
    Surface(
      shape = CircleShape,
      color = Color.Transparent,
      contentColor = tint,
      modifier = Modifier.clip(CircleShape).clickable { showDetails = true },
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = desc,
          tint = tint,
          modifier = Modifier.size(16.dp),
        )
        if (failedCount > 0 || uploadingCount > 0) {
          val count = if (failedCount > 0) failedCount else uploadingCount
          Text(
            text = "$count",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = tint,
          )
        }
      }
    }

    if (showDetails) {
      FeatureUploadStatusDetailsMenu(
        description = desc,
        counts = effectiveCounts,
        onDismiss = { showDetails = false },
        onRetryFailedUploads = {
          showDetails = false
          onRetryFailedUploads()
        },
        onOpenUploads = {
          showDetails = false
          onOpenUploads()
        },
      )
    }
  }
}

internal fun effectiveUploadCounts(
  counts: UploadStatusCounts,
  fallbackSyncStatus: SyncStatus,
): UploadStatusCounts {
  if (counts.uploading > 0 || counts.failed > 0 || counts.synced > 0) return counts
  return when (fallbackSyncStatus) {
    SyncStatus.UPLOADING -> UploadStatusCounts(uploading = 1)
    SyncStatus.FAILED -> UploadStatusCounts(failed = 1)
    SyncStatus.SYNCED -> counts
  }
}

@Composable
private fun FeatureUploadStatusDetailsMenu(
  description: String,
  counts: UploadStatusCounts,
  onDismiss: () -> Unit,
  onRetryFailedUploads: () -> Unit,
  onOpenUploads: () -> Unit,
) {
  DropdownMenu(expanded = true, onDismissRequest = onDismiss) {
    DropdownMenuItem(
      text = {
        Column(modifier = Modifier.padding(4.dp)) {
          Text(
            text = description,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          Spacer(Modifier.height(4.dp))
          Text(
            text =
              stringResource(
                Res.string.app_upload_status_summary,
                counts.synced,
                counts.uploading,
                counts.failed,
              ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (counts.uploading > 0) {
            Spacer(Modifier.height(2.dp))
            Text(
              text = stringResource(Res.string.app_upload_status_syncing_now),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (counts.failed > 0) {
            Spacer(Modifier.height(8.dp))
            FilledTonalButton(onClick = onRetryFailedUploads, modifier = Modifier.fillMaxWidth()) {
              Text(
                stringResource(Res.string.app_retry_failed_uploads),
                style = MaterialTheme.typography.labelSmall,
              )
            }
          }
          Spacer(Modifier.height(8.dp))
          OutlinedButton(onClick = onOpenUploads, modifier = Modifier.fillMaxWidth()) {
            Text(
              stringResource(Res.string.app_view_uploads),
              style = MaterialTheme.typography.labelSmall,
            )
          }
        }
      },
      onClick = {},
    )
  }
}
