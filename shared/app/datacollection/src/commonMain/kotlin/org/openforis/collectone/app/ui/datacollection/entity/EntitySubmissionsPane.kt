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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_no_local_submissions_for_entity
import org.openforis.collectone.app.resources.app_no_submissions_for_entity
import org.openforis.collectone.app.resources.app_offline_showing_local_submissions
import org.openforis.collectone.app.ui.datacollection.EntityDetailsActions
import org.openforis.collectone.app.ui.datacollection.EntityDetailsUiState
import org.openforis.collectone.app.ui.datacollection.submissions.FormGroupedSubmissionsSection
import org.openforis.collectone.app.ui.text.typeText
import org.openforis.collectone.core.forms.ui.controls.Surface

/**
 * Entity submissions pane: the entity's `1:N` submissions grouped by form. Submissions open in a
 * document-style view ([SubmissionFullDetailsCard]).
 * - On mobile it is the body of the entity's full-screen history, opened from the properties.
 * - On web ([isWeb]) it is the body of the details card's `History` tab.
 *
 * Both hosts label it and provide the way back, so the pane has no heading of its own.
 *
 * Seeing the full list requires a connection, so on mobile while offline only submissions stored on
 * the device are listed, with a notice.
 */
@Composable
fun EntitySubmissionsPane(
  uiState: EntityDetailsUiState,
  actions: EntityDetailsActions,
  isWeb: Boolean,
) {
  val entity = uiState.entity
  val isOffline = !isWeb && !uiState.isOnline
  val groups = uiState.submissionGroups

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    if (isOffline) {
      Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.CloudOff,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = stringResource(Res.string.app_offline_showing_local_submissions),
            style = MaterialTheme.typography.bodySmall,
          )
        }
      }
    }

    if (groups.isEmpty()) {
      Text(
        text =
          if (isOffline) {
            stringResource(
              Res.string.app_no_local_submissions_for_entity,
              entity.typeText.resolve().lowercase(),
            )
          } else {
            stringResource(
              Res.string.app_no_submissions_for_entity,
              entity.typeText.resolve().lowercase(),
            )
          },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      FormGroupedSubmissionsSection(
        groups = groups,
        viewer = uiState.viewer,
        showTargetEntityLabel = false,
        showFormActionSubtitle = false,
        onSelectSubmission = { sub ->
          val nextId = if (uiState.openSubmission?.submission?.id == sub.id) null else sub.id
          actions.selectSubmissionDetail(nextId)
        },
        expandedSubmission = uiState.openSubmission,
        onSharePdf = actions::shareSubmissionPdf,
        onCycleSyncStatus = actions::cycleSubmissionSyncStatus,
        isSidePanel = isWeb,
      )
    }
  }
}
