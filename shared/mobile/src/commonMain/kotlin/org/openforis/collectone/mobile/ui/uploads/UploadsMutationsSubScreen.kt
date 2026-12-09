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
package org.openforis.collectone.mobile.ui.uploads

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.domain.model.MutationLogItem
import org.openforis.collectone.app.domain.model.MutationOperationKind
import org.openforis.collectone.app.domain.model.MutationSyncState
import org.openforis.collectone.app.domain.model.UploadStatusFilter
import org.openforis.collectone.app.ui.common.FlatFilterChip
import org.openforis.collectone.app.ui.common.horizontalScrollWithMouseDrag
import org.openforis.collectone.app.ui.dashboard.UploadsActions
import org.openforis.collectone.app.ui.dashboard.UploadsUiState
import org.openforis.collectone.app.ui.datacollection.entity.EntityGeometryIcon
import org.openforis.collectone.app.ui.datacollection.entity.EntityListRow
import org.openforis.collectone.app.ui.datacollection.entity.EntityListRowStyle
import org.openforis.collectone.app.ui.text.ErrorMessages
import org.openforis.collectone.app.ui.text.labelRes
import org.openforis.collectone.mobile.resources.Res
import org.openforis.collectone.mobile.resources.mobile_back
import org.openforis.collectone.mobile.resources.mobile_debug_inspect_database
import org.openforis.collectone.mobile.resources.mobile_upload_filter_chip
import org.openforis.collectone.mobile.resources.mobile_upload_status_failed_label
import org.openforis.collectone.mobile.resources.mobile_upload_status_in_progress
import org.openforis.collectone.mobile.resources.mobile_upload_status_pending
import org.openforis.collectone.mobile.resources.mobile_upload_status_uploaded
import org.openforis.collectone.mobile.resources.mobile_uploads_empty
import org.openforis.collectone.mobile.resources.mobile_uploads_empty_failed
import org.openforis.collectone.mobile.resources.mobile_uploads_empty_for_feature
import org.openforis.collectone.mobile.resources.mobile_uploads_empty_in_progress
import org.openforis.collectone.mobile.resources.mobile_uploads_empty_pending
import org.openforis.collectone.mobile.resources.mobile_uploads_empty_uploaded
import org.openforis.collectone.mobile.resources.mobile_uploads_pending_activity_records
import org.openforis.collectone.mobile.resources.mobile_uploads_show_all_features
import org.openforis.collectone.mobile.resources.mobile_uploads_sync_all
import org.openforis.collectone.mobile.resources.mobile_uploads_sync_all_count
import org.openforis.collectone.mobile.resources.mobile_uploads_title
import org.openforis.collectone.ui.BadgeTone
import org.openforis.collectone.ui.TonalBadge
import org.openforis.collectone.ui.controls.FilledTonalButton
import org.openforis.collectone.ui.controls.IconButton
import org.openforis.collectone.ui.controls.InputChip
import org.openforis.collectone.ui.controls.OutlinedCard

/**
 * Unified `Uploads` screen accessible from the Hamburger Navigation Drawer, merging pending,
 * in-progress, uploaded, and failed mutations into a single compact, user-friendly list with status
 * filter chips (`Pending`, `In progress`, `Uploaded`, `Failed`).
 *
 * Shows the status filter chips, the optional map feature filter chip, and the filtered mutation
 * cards from [uiState]; filter and sync intents go to [actions].
 *
 * @param onBack closes the sub-screen.
 * @param onOpenSubmission opens the submission a card stands for (and leaves the screen).
 * @param onOpenEntity opens the map feature a card without a submission stands for.
 * @param onInspectLocalDatabase opens the local database inspector; non-null only in debug mode,
 *   which shows a debug icon in the header for it.
 */
@Composable
internal fun UploadsMutationsSubScreen(
  uiState: UploadsUiState,
  actions: UploadsActions,
  onBack: () -> Unit,
  onOpenSubmission: (submissionId: String) -> Unit,
  onOpenEntity: (entityId: String) -> Unit,
  onInspectLocalDatabase: (() -> Unit)? = null,
) {
  val activeFilter = uiState.selectedUploadStatusFilter
  val entityScopedMutations =
    if (uiState.allMutationsSorted.isNotEmpty()) {
      val filterEntityId = uiState.uploadsEntityFilterId
      if (filterEntityId == null) {
        uiState.allMutationsSorted
      } else {
        uiState.allMutationsSorted.filter { it.entityId == filterEntityId }
      }
    } else {
      uiState.filteredUploadMutations
    }
  val groupedEntries =
    groupMutationsBySubmission(entityScopedMutations).filter {
      activeFilter == null || it.statusFilter == activeFilter
    }

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    UploadsHeader(
      outboxMutationCount = uiState.outboxMutationCount,
      pendingActivityRecordCount = uiState.pendingActivityRecordCount,
      onBack = onBack,
      onSyncAll = actions::syncAllOutboxMutations,
      onInspectLocalDatabase = onInspectLocalDatabase,
    )

    val pendingActivityRecords = uiState.pendingActivityRecordCount
    if (pendingActivityRecords > 0) {
      Text(
        text =
          pluralStringResource(
            Res.plurals.mobile_uploads_pending_activity_records,
            pendingActivityRecords,
            pendingActivityRecords,
          ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    UploadsStatusFilterRow(uiState = uiState, activeFilter = activeFilter, actions = actions)

    val entityFilter = uiState.uploadsEntityFilter
    if (entityFilter != null) {
      UploadsEntityFilterChip(
        entityFilter = entityFilter,
        onClear = actions::clearUploadsEntityFilter,
      )
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    if (groupedEntries.isEmpty()) {
      UploadsEmptyState(activeFilter = activeFilter, hasEntityFilter = entityFilter != null)
    } else {
      UploadsMutationList(
        entries = groupedEntries,
        entitiesById = uiState.entitiesById,
        mapLayersById = uiState.mapLayersById,
        onOpenSubmission = onOpenSubmission,
        onOpenEntity = onOpenEntity,
        onBack = onBack,
      )
    }
  }
}

@Composable
private fun UploadsHeader(
  outboxMutationCount: Int,
  pendingActivityRecordCount: Int,
  onBack: () -> Unit,
  onSyncAll: () -> Unit,
  onInspectLocalDatabase: (() -> Unit)?,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      modifier = Modifier.weight(1f),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      IconButton(onClick = onBack) {
        Icon(
          imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
          contentDescription = stringResource(Res.string.mobile_back),
        )
      }
      Icon(
        imageVector = Icons.Outlined.CloudUpload,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(20.dp),
      )
      Spacer(modifier = Modifier.width(4.dp))
      Text(
        text = stringResource(Res.string.mobile_uploads_title),
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
      )
    }

    if (onInspectLocalDatabase != null) {
      IconButton(onClick = onInspectLocalDatabase) {
        Icon(
          imageVector = Icons.Outlined.BugReport,
          contentDescription = stringResource(Res.string.mobile_debug_inspect_database),
        )
      }
    }

    if (outboxMutationCount > 0 || pendingActivityRecordCount > 0) {
      FilledTonalButton(
        onClick = onSyncAll,
        shape = MaterialTheme.shapes.small,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.CloudUpload,
          contentDescription = null,
          modifier = Modifier.size(13.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          text =
            if (outboxMutationCount > 0) {
              stringResource(Res.string.mobile_uploads_sync_all_count, outboxMutationCount)
            } else {
              stringResource(Res.string.mobile_uploads_sync_all)
            },
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        )
      }
    }
  }
}

@Composable
private fun UploadsStatusFilterRow(
  uiState: UploadsUiState,
  activeFilter: UploadStatusFilter?,
  actions: UploadsActions,
) {
  Row(
    modifier = Modifier.fillMaxWidth().horizontalScrollWithMouseDrag(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    UploadStatusFilter.entries.forEach { filter ->
      val isSelected = activeFilter == filter
      val count = uiState.uploadCountForFilter(filter)
      FlatFilterChip(
        selected = isSelected,
        onClick = { actions.toggleUploadStatusFilter(filter) },
        label = {
          Text(
            text =
              stringResource(
                Res.string.mobile_upload_filter_chip,
                uploadStatusFilterLabel(filter),
                count,
              ),
            style =
              MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
              ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
          )
        },
        leadingIcon =
          if (isSelected) {
            {
              Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
              )
            }
          } else {
            null
          },
      )
    }
  }
}

@Composable
private fun UploadsEntityFilterChip(
  entityFilter: org.openforis.collectone.app.domain.model.GeospatialEntityItem,
  onClear: () -> Unit,
) {
  InputChip(
    selected = true,
    onClick = onClear,
    label = { Text(text = entityFilter.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    leadingIcon = { EntityGeometryIcon(entity = entityFilter, size = InputChipDefaults.IconSize) },
    trailingIcon = {
      Icon(
        imageVector = Icons.Outlined.Close,
        contentDescription = stringResource(Res.string.mobile_uploads_show_all_features),
        modifier = Modifier.size(InputChipDefaults.IconSize),
      )
    },
  )
}

@Composable
private fun UploadsEmptyState(activeFilter: UploadStatusFilter?, hasEntityFilter: Boolean) {
  Box(
    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text =
        when {
          activeFilter != null -> uploadsEmptyMessage(activeFilter)
          hasEntityFilter -> stringResource(Res.string.mobile_uploads_empty_for_feature)
          else -> stringResource(Res.string.mobile_uploads_empty)
        },
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
  }
}

@Composable
private fun UploadsMutationList(
  entries: List<GroupedUploadEntry>,
  entitiesById: Map<String, GeospatialEntityItem>,
  mapLayersById: Map<String, MapLayerItem>,
  onOpenSubmission: (submissionId: String) -> Unit,
  onOpenEntity: (entityId: String) -> Unit,
  onBack: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    entries.forEach { entry ->
      val mutation = entry.primary
      val entity = entitiesById[mutation.entityId]
      val layer = entity?.let { mapLayersById[it.layerId] }
      UploadMutationRowCard(
        mutation = mutation,
        steps = entry.steps,
        statusFilter = entry.statusFilter,
        entity = entity,
        layer = layer,
        onOpen = {
          val submissionId = mutation.submissionId
          if (submissionId != null) {
            onOpenSubmission(submissionId)
          } else if (mutation.entityId.isNotBlank()) {
            onOpenEntity(mutation.entityId)
          } else {
            onBack()
          }
        },
      )
    }
  }
}

/**
 * Grouped upload transaction in `Uploads`, combining all mutations that share a submission into a
 * single card with one overall [statusFilter].
 */
internal data class GroupedUploadEntry(
  val primary: MutationLogItem,
  val steps: List<MutationLogItem> = emptyList(),
  val statusFilter: UploadStatusFilter = overallTransactionStatus(primary, steps),
)

/**
 * Overall upload status of a transaction spanning [primary] and [steps]:
 * - `FAILED` if any mutation failed,
 * - `IN_PROGRESS` if any mutation is uploading or retrying,
 * - `PENDING` if any mutation is queued,
 * - `UPLOADED` only once every mutation in the transaction has uploaded.
 */
internal fun overallTransactionStatus(
  primary: MutationLogItem,
  steps: List<MutationLogItem> = emptyList(),
): UploadStatusFilter {
  val all =
    buildList(steps.size + 1) {
      add(primary)
      addAll(steps)
    }
  return when {
    all.any { it.state == MutationSyncState.FAILED } -> UploadStatusFilter.FAILED
    all.any { it.state == MutationSyncState.UPLOADING || it.state == MutationSyncState.RETRYING } ->
      UploadStatusFilter.IN_PROGRESS
    all.any { it.state == MutationSyncState.QUEUED } -> UploadStatusFilter.PENDING
    else -> UploadStatusFilter.UPLOADED
  }
}

internal fun groupMutationsBySubmission(
  mutations: List<MutationLogItem>
): List<GroupedUploadEntry> {
  val bySubmissionId =
    mutations
      .mapNotNull { m -> m.submissionId?.let { it to m } }
      .groupBy({ it.first }, { it.second })
  val emittedSubmissionIds = mutableSetOf<String>()
  return buildList {
    for (mutation in mutations) {
      val subId = mutation.submissionId
      if (subId == null) {
        add(GroupedUploadEntry(primary = mutation))
      } else if (emittedSubmissionIds.add(subId)) {
        val group = bySubmissionId[subId].orEmpty()
        val primary =
          group.firstOrNull {
            it.operationKind == MutationOperationKind.CREATE_SUBMISSION ||
              it.operationKind == MutationOperationKind.UPDATE_SUBMISSION ||
              it.operationKind == MutationOperationKind.DELETE_SUBMISSION
          } ?: group.first()
        val steps = group.filter { it.id != primary.id }
        add(GroupedUploadEntry(primary = primary, steps = steps))
      }
    }
  }
}

/**
 * Compact, user-friendly row card for an upload transaction in `Uploads`, showing:
 * - Action label (`Form submitted`, `Form modified`, `Form deleted`, `Map feature modified`, etc.),
 *   form/feature title, and consolidated overall transaction status badge
 * - Compact inline map feature indicator ([EntityListRowStyle.INLINE]) and concise timestamp
 * - Wrapping bullet lines for any companion mutations in the same transaction
 */
@Composable
internal fun UploadMutationRowCard(
  mutation: MutationLogItem,
  onOpen: () -> Unit,
  steps: List<MutationLogItem> = emptyList(),
  statusFilter: UploadStatusFilter = overallTransactionStatus(mutation, steps),
  entity: GeospatialEntityItem? = null,
  layer: MapLayerItem? = null,
) {
  val allMutations =
    if (steps.isEmpty()) listOf(mutation)
    else
      buildList(steps.size + 1) {
        add(mutation)
        addAll(steps)
      }
  OutlinedCard(
    onClick = onOpen,
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.small,
    border =
      BorderStroke(
        width = 1.dp,
        color =
          when (statusFilter) {
            UploadStatusFilter.FAILED -> MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
            UploadStatusFilter.IN_PROGRESS -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            else -> MaterialTheme.colorScheme.outlineVariant
          },
      ),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      UploadMutationCardTitleRow(mutation = mutation, statusFilter = statusFilter)
      UploadMutationCardSubtitleRow(
        mutation = mutation,
        entity = entity,
        layer = layer,
      )
      if (steps.isNotEmpty()) {
        UploadMutationStepsList(steps = steps)
      }
      UploadMutationProgressOrError(allMutations = allMutations, statusFilter = statusFilter)
    }
  }
}

@Composable
private fun UploadMutationCardTitleRow(
  mutation: MutationLogItem,
  statusFilter: UploadStatusFilter,
) {
  val (badgeTone, badgeIcon) =
    when (statusFilter) {
      UploadStatusFilter.UPLOADED -> BadgeTone.PRIMARY to Icons.Outlined.CloudDone
      UploadStatusFilter.IN_PROGRESS -> BadgeTone.TERTIARY to Icons.Outlined.CloudUpload
      UploadStatusFilter.PENDING -> BadgeTone.NEUTRAL to Icons.Outlined.CloudUpload
      UploadStatusFilter.FAILED -> BadgeTone.ERROR to Icons.Outlined.CloudOff
    }
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = "${stringResource(mutation.operationKind.labelRes)} • ${mutation.title}",
      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f).padding(end = 6.dp),
    )
    TonalBadge(
      text = uploadStatusFilterLabel(statusFilter),
      tone = badgeTone,
      icon = badgeIcon,
    )
  }
}

@Composable
private fun UploadMutationCardSubtitleRow(
  mutation: MutationLogItem,
  entity: GeospatialEntityItem?,
  layer: MapLayerItem?,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (entity != null) {
      EntityListRow(
        entity = entity,
        layer = layer,
        style = EntityListRowStyle.INLINE,
        modifier = Modifier.weight(1f).padding(end = 8.dp),
      )
    } else {
      Text(
        text = mutation.targetLabel,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f).padding(end = 8.dp),
      )
    }
    Text(
      text = mutation.compactTimestamp,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
    )
  }
}

@Composable
private fun UploadMutationStepsList(steps: List<MutationLogItem>) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 2.dp),
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    steps.forEach { step ->
      Text(
        text = "• ${stringResource(step.operationKind.labelRes)}: ${step.title}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Composable
private fun UploadMutationProgressOrError(
  allMutations: List<MutationLogItem>,
  statusFilter: UploadStatusFilter,
) {
  if (
    statusFilter == UploadStatusFilter.IN_PROGRESS &&
      allMutations.any { it.state == MutationSyncState.UPLOADING }
  ) {
    LinearProgressIndicator(
      progress = { 0.74f },
      modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
      color = MaterialTheme.colorScheme.primary,
      trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    )
  } else if (statusFilter == UploadStatusFilter.FAILED) {
    val failedMutation =
      allMutations.firstOrNull { it.state == MutationSyncState.FAILED } ?: allMutations.first()
    failureText(failedMutation)?.let { failure ->
      Text(
        text = failure,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.error,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/** Display label of an upload status [filter] (chips and status badges in `Uploads`). */
@Composable
private fun uploadStatusFilterLabel(filter: UploadStatusFilter): String =
  when (filter) {
    UploadStatusFilter.PENDING -> stringResource(Res.string.mobile_upload_status_pending)
    UploadStatusFilter.IN_PROGRESS -> stringResource(Res.string.mobile_upload_status_in_progress)
    UploadStatusFilter.UPLOADED -> stringResource(Res.string.mobile_upload_status_uploaded)
    UploadStatusFilter.FAILED -> stringResource(Res.string.mobile_upload_status_failed_label)
  }

/** Empty-state message of `Uploads` when filtered by upload status [filter]. */
@Composable
private fun uploadsEmptyMessage(filter: UploadStatusFilter): String =
  when (filter) {
    UploadStatusFilter.PENDING -> stringResource(Res.string.mobile_uploads_empty_pending)
    UploadStatusFilter.IN_PROGRESS -> stringResource(Res.string.mobile_uploads_empty_in_progress)
    UploadStatusFilter.UPLOADED -> stringResource(Res.string.mobile_uploads_empty_uploaded)
    UploadStatusFilter.FAILED -> stringResource(Res.string.mobile_uploads_empty_failed)
  }

/**
 * Why [mutation] failed, in the UI language. Changes logged without an outbox error (sample data,
 * or entries from before failures were typed) fall back to their raw [MutationLogItem.stateDetail].
 */
@Composable
private fun failureText(mutation: MutationLogItem): String? =
  mutation.lastError?.let { ErrorMessages.reason(it).resolve() }
    ?: mutation.stateDetail.takeIf { it.isNotBlank() }
