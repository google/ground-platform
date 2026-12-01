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
package org.openforis.collectone.v2.app.ui.datacollection.entity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.resources.Res
import org.openforis.collectone.v2.app.resources.app_qr_code
import org.openforis.collectone.v2.app.resources.app_share
import org.openforis.collectone.v2.app.resources.app_share_pdf
import org.openforis.collectone.v2.app.ui.datacollection.EntityDetailsActions
import org.openforis.collectone.v2.app.ui.datacollection.EntityDetailsUiState
import org.openforis.collectone.v2.app.ui.datacollection.submissions.SyncStatusIndicatorBadge
import org.openforis.collectone.v2.core.forms.ui.controls.DropdownMenuItem
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton

/**
 * Mobile details surface for the selected entity, replacing the bottom sheet's list:
 * - Header with back (← to the list, [onReturnToList]), status, and a tappable sync status chip.
 * - The properties pane. The entity's history (its submissions) opens from the pane's History link
 *   and is shown by the host as a screen of its own, not in the sheet.
 */
@Composable
internal fun EntityBottomSheetCard(
  uiState: EntityDetailsUiState,
  actions: EntityDetailsActions,
  onReturnToList: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val entity = uiState.entity
  var isShareMenuExpanded by remember { mutableStateOf(false) }

  Column(
    modifier = modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    EntityDetailsHeader(
      entity = entity,
      onBack = onReturnToList,
      onClose = null,
      layer = uiState.layer,
      statusAccessory = {
        SyncStatusIndicatorBadge(
          syncStatus = entity.syncStatus,
          onClick = { actions.cycleEntitySyncStatus(entity.id) },
        )
      },
      trailingActions = {
        Box {
          IconButton(
            onClick = { isShareMenuExpanded = true },
            modifier = Modifier.size(32.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Share,
              contentDescription = stringResource(Res.string.app_share),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(20.dp),
            )
          }
          DropdownMenu(
            expanded = isShareMenuExpanded,
            onDismissRequest = { isShareMenuExpanded = false },
          ) {
            DropdownMenuItem(
              text = { Text(stringResource(Res.string.app_qr_code)) },
              leadingIcon = {
                Icon(imageVector = Icons.Outlined.QrCode, contentDescription = null)
              },
              onClick = {
                isShareMenuExpanded = false
                actions.openEntityQrCode(entity.id)
              },
            )
            DropdownMenuItem(
              text = { Text(stringResource(Res.string.app_share_pdf)) },
              leadingIcon = { Icon(imageVector = Icons.Outlined.Share, contentDescription = null) },
              onClick = {
                isShareMenuExpanded = false
                actions.shareEntityPdf(entity.id)
              },
            )
          }
        }
      },
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    Column(
      modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      EntityPropertiesPane(uiState = uiState, actions = actions, isWeb = false)
      Spacer(modifier = Modifier.padding(bottom = 8.dp))
    }
  }
}
