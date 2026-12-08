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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.openforis.collectone.app.domain.model.hasGeometry
import org.openforis.collectone.app.ui.datacollection.EntityDetailsActions
import org.openforis.collectone.app.ui.datacollection.EntityDetailsUiState
import org.openforis.collectone.app.ui.datacollection.submissions.FeatureUploadStatusButton
import org.openforis.collectone.app.ui.datacollection.submissions.effectiveUploadCounts

/**
 * Mobile details surface for the selected entity, replacing the bottom sheet's list:
 * - Header with the entity's label, a tappable upload status icon (with pending/failed transaction
 *   count and popup) right after it, and at the end the Navigate and Share buttons and a Close
 *   button that returns to the list ([onReturnToList]; none when null).
 * - The properties pane, which starts with the entity's data collection buttons. The entity's
 *   history (its submissions) opens from the pane's History link and is shown by the host as a
 *   screen of its own, not in the sheet.
 */
@Composable
internal fun EntityBottomSheetCard(
  uiState: EntityDetailsUiState,
  actions: EntityDetailsActions,
  onReturnToList: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  val entity = uiState.entity
  val effectiveCounts = effectiveUploadCounts(uiState.uploadStatusCounts, entity.syncStatus)
  val hasCountBadge = effectiveCounts.failed > 0 || effectiveCounts.uploading > 0

  Column(
    modifier = modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    EntityDetailsHeader(
      entity = entity,
      onClose = onReturnToList,
      showStatusChip = false,
      largeTitle = true,
      circularCloseButton = true,
      statusAccessoryWidth = if (hasCountBadge) 40.sp else 24.sp,
      statusAccessory = {
        FeatureUploadStatusButton(
          counts = uiState.uploadStatusCounts,
          fallbackSyncStatus = entity.syncStatus,
          onRetryFailedUploads = actions::retryFailedUploads,
          onOpenUploads = { actions.openUploadsForEntity(entity.id) },
        )
      },
      trailingActions = {
        if (entity.hasGeometry) {
          EntityNavigateButton(
            isNavigating = uiState.isNavigating,
            onClick = { actions.toggleNavigationToEntity(entity.id) },
          )
        }
        EntityShareButton(onShowQrCode = { actions.openEntityQrCode(entity.id) })
      },
    )

    Column(
      modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      EntityPropertiesPane(uiState = uiState, actions = actions, isWeb = false)
      Spacer(modifier = Modifier.padding(bottom = 8.dp))
    }
  }
}
