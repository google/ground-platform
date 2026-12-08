/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.web.ui.dashboard.datatable

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.relatedEntityForPropertyValue
import org.openforis.collectone.app.ui.common.appendGeoId
import org.openforis.collectone.app.ui.common.geoIdInlineContent
import org.openforis.collectone.app.ui.common.geoIdPendingSyncDescription
import org.openforis.collectone.app.ui.dashboard.DashboardUiState
import org.openforis.collectone.app.ui.datacollection.entity.EntityStatusChip
import org.openforis.collectone.core.forms.ui.SurfaceAlphas
import org.openforis.collectone.web.domain.model.GroupedTableColumn
import org.openforis.collectone.web.domain.model.PagedEntityTableCache
import org.openforis.collectone.web.domain.model.TableCellLoadState
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.web_column_geo_id
import org.openforis.collectone.web.resources.web_column_label
import org.openforis.collectone.web.resources.web_column_status
import org.openforis.collectone.web.resources.web_column_submissions
import org.openforis.collectone.web.ui.common.HorizontalResizePointerIcon
import org.openforis.collectone.web.ui.common.showPlatformHorizontalResizeCursor
import org.openforis.collectone.web.ui.common.table.CollapsedColumnGroupBodyCell
import org.openforis.collectone.web.ui.common.table.CollapsedColumnGroupHeaderCell
import org.openforis.collectone.web.ui.common.table.ExpandedGroupAccentStrip
import org.openforis.collectone.web.ui.common.table.ExpandedGroupCollapseButton
import org.openforis.collectone.web.ui.common.table.VirtualTableLoadingCell

/**
 * Display labels of the fixed leading columns ([DASHBOARD_STATUS_COLUMN], [DASHBOARD_LABEL_COLUMN],
 * `Submissions`, [DASHBOARD_GEO_ID_COLUMN]); the column names themselves stay in English because
 * they also serve as CSV headers.
 */
private val DashboardFixedColumnLabels: List<StringResource> =
  listOf(
    Res.string.web_column_status,
    Res.string.web_column_label,
    Res.string.web_column_submissions,
    Res.string.web_column_geo_id,
  )

private val DashboardCellHeight = 36.dp

@Composable
internal fun DashboardTableHeaderSlot(
  index: Int,
  propSlot: GroupedTableColumn<String>?,
  width: Dp,
  onToggleGroup: (String) -> Unit,
  onResize: (Dp) -> Unit,
) {
  val density = LocalDensity.current
  when (propSlot) {
    is GroupedTableColumn.CollapsedGroup ->
      CollapsedColumnGroupHeaderCell(
        groupId = propSlot.group.id,
        wildcardLabel = propSlot.group.wildcardLabel,
        count = propSlot.group.size,
        width = width,
        height = DashboardCellHeight,
        onExpand = { onToggleGroup(propSlot.group.id) },
      )
    is GroupedTableColumn.Single ->
      DashboardResizableHeaderCell(
        columnIndex = index,
        columnName = propSlot.item,
        width = width,
        density = density,
        groupSlot = propSlot,
        onCollapseGroup = onToggleGroup,
        onResize = onResize,
      )
    null ->
      DashboardResizableHeaderCell(
        columnIndex = index,
        columnName = "",
        width = width,
        density = density,
        onResize = onResize,
      )
  }
}

@Composable
internal fun DashboardTableBodySlot(
  entity: GeospatialEntityItem,
  rowIndex: Int,
  colIndex: Int,
  propSlot: GroupedTableColumn<String>?,
  width: Dp,
  selectedEntityId: String?,
  uiState: DashboardUiState,
  tableCache: PagedEntityTableCache?,
  cacheRevision: Int,
  onToggleGroup: (String) -> Unit,
) {
  if (propSlot is GroupedTableColumn.CollapsedGroup) {
    CollapsedColumnGroupBodyCell(
      width = width,
      height = DashboardCellHeight,
      showBorder = false,
      onExpand = { onToggleGroup(propSlot.group.id) },
    )
    return
  }
  val isSelected = entity.id == selectedEntityId
  val textColor =
    if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer
    else MaterialTheme.colorScheme.onSurface
  val loadState =
    if (propSlot is GroupedTableColumn.Single) {
      resolveDashboardPropertyLoadState(
        entity = entity,
        rowIndex = rowIndex,
        propIndex = colIndex - DASHBOARD_FIXED_COLUMN_COUNT,
        columnName = propSlot.item,
        tableCache = tableCache,
        cacheRevision = cacheRevision,
      )
    } else {
      null
    }
  DashboardTableBodyCell(
    entity = entity,
    colIndex = colIndex,
    width = width,
    isSelected = isSelected,
    textColor = textColor,
    uiState = uiState,
    loadState = loadState,
  )
}

@Composable
private fun DashboardResizableHeaderCell(
  columnIndex: Int,
  columnName: String,
  width: Dp,
  density: androidx.compose.ui.unit.Density,
  groupSlot: GroupedTableColumn.Single<String>? = null,
  onCollapseGroup: ((String) -> Unit)? = null,
  onResize: (Dp) -> Unit,
) {
  val currentWidthState by rememberUpdatedState(width)
  val resizeInteraction = remember { MutableInteractionSource() }
  val isResizing by resizeInteraction.collectIsDraggedAsState()
  val isHoveringResize by resizeInteraction.collectIsHoveredAsState()
  showPlatformHorizontalResizeCursor(isResizing)
  val groupId = groupSlot?.groupId
  Box(modifier = Modifier.width(width), contentAlignment = Alignment.CenterStart) {
    if (groupId != null) {
      ExpandedGroupAccentStrip(modifier = Modifier.align(Alignment.TopStart))
    }
    Row(
      modifier =
        Modifier.fillMaxWidth().padding(start = 10.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (groupId != null && groupSlot.isGroupStart && onCollapseGroup != null) {
        ExpandedGroupCollapseButton(
          groupId = groupId,
          wildcardLabel = groupSlot.groupLabel,
          count = groupSlot.groupSize,
          onCollapse = { onCollapseGroup(groupId) },
        )
      }
      Text(
        text =
          DashboardFixedColumnLabels.getOrNull(columnIndex)?.let { stringResource(it) }
            ?: columnName,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Box(
      modifier =
        Modifier.align(Alignment.CenterEnd)
          .width(8.dp)
          .height(28.dp)
          .hoverable(resizeInteraction)
          .pointerHoverIcon(HorizontalResizePointerIcon)
          .draggable(
            orientation = Orientation.Horizontal,
            interactionSource = resizeInteraction,
            state =
              rememberDraggableState { deltaPx ->
                val deltaDp = with(density) { deltaPx.toDp() }
                onResize((currentWidthState + deltaDp).coerceIn(72.dp, 640.dp))
              },
          ),
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier =
          Modifier.width(if (isResizing || isHoveringResize) 2.dp else 1.dp)
            .height(18.dp)
            .background(
              if (isResizing || isHoveringResize) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.outlineVariant.copy(alpha = SurfaceAlphas.MEDIUM)
            )
      )
    }
  }
}

private fun resolveDashboardPropertyLoadState(
  entity: GeospatialEntityItem,
  rowIndex: Int,
  propIndex: Int,
  columnName: String,
  tableCache: PagedEntityTableCache?,
  @Suppress("UNUSED_PARAMETER") cacheRevision: Int = 0,
): TableCellLoadState {
  val localValue = entity.properties[columnName]
  return if (tableCache == null) {
    TableCellLoadState.Loaded(localValue.orEmpty())
  } else {
    tableCache.cellState(
      entityId = entity.id,
      rowIndex = rowIndex,
      colIndex = propIndex,
      columnKey = columnName,
      hasLocalValue = localValue != null,
      localValue = localValue.orEmpty(),
    )
  }
}

@Composable
private fun DashboardTableBodyCell(
  entity: GeospatialEntityItem,
  colIndex: Int,
  width: Dp,
  isSelected: Boolean,
  textColor: Color,
  uiState: DashboardUiState,
  loadState: TableCellLoadState?,
) {
  when (colIndex) {
    0 ->
      Box(modifier = Modifier.width(width).padding(horizontal = 12.dp, vertical = 6.dp)) {
        EntityStatusChip(entity = entity, compact = true)
      }
    1 -> DashboardTextCell(AnnotatedString(entity.label), width, isSelected, textColor)
    2 ->
      DashboardTextCell(
        AnnotatedString(entity.submissionCount.toString()),
        width,
        isSelected,
        textColor,
      )
    3 ->
      DashboardTextCell(
        text = buildAnnotatedString { appendGeoId(entity, geoIdPendingSyncDescription()) },
        width = width,
        isSelected = isSelected,
        textColor = textColor,
      )
    else ->
      when (val state = loadState ?: TableCellLoadState.Loaded("")) {
        TableCellLoadState.Loading ->
          VirtualTableLoadingCell(width = width, height = DashboardCellHeight)
        is TableCellLoadState.Loaded -> {
          val resolved =
            uiState.relatedEntityForPropertyValue(entity, state.value)?.label ?: state.value
          DashboardTextCell(AnnotatedString(resolved), width, isSelected, textColor)
        }
      }
  }
}

@Composable
private fun DashboardTextCell(
  text: AnnotatedString,
  width: Dp,
  isSelected: Boolean,
  textColor: Color,
) {
  Text(
    text = text,
    inlineContent = geoIdInlineContent(tint = textColor),
    style = MaterialTheme.typography.bodySmall,
    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
    color = textColor,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = Modifier.width(width).padding(horizontal = 12.dp, vertical = 8.dp),
  )
}
