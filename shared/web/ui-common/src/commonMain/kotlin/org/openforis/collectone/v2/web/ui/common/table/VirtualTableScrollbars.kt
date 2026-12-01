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
package org.openforis.collectone.v2.web.ui.common.table

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

internal val ScrollbarThickness = 14.dp

private val ScrollbarThumbPadding = 3.dp

private val MinScrollbarThumbSize = 36.dp

/** Semantics testTag applied to [VirtualDataTable]'s interactive horizontal scrollbar track. */
const val VIRTUAL_TABLE_HORIZONTAL_SCROLLBAR_TAG = "virtual_table_horizontal_scrollbar"

/** Semantics testTag applied to [VirtualDataTable]'s interactive vertical scrollbar track. */
const val VIRTUAL_TABLE_VERTICAL_SCROLLBAR_TAG = "virtual_table_vertical_scrollbar"

@Composable
internal fun androidx.compose.foundation.layout.BoxScope.VirtualTableScrollbars(
  horizontalScroll: ScrollState,
  listState: LazyListState,
  rowCount: Int,
  hasHorizontalOverflow: Boolean,
  hasVerticalOverflow: Boolean,
) {
  if (hasHorizontalOverflow) {
    VirtualHorizontalScrollbar(
      scrollState = horizontalScroll,
      modifier =
        Modifier.align(Alignment.BottomStart)
          .fillMaxWidth()
          .padding(end = if (hasVerticalOverflow) ScrollbarThickness else 0.dp)
          .height(ScrollbarThickness),
    )
  }
  if (hasVerticalOverflow) {
    VirtualVerticalScrollbar(
      listState = listState,
      rowCount = rowCount,
      modifier =
        Modifier.align(Alignment.CenterEnd)
          .fillMaxHeight()
          .padding(bottom = if (hasHorizontalOverflow) ScrollbarThickness else 0.dp)
          .width(ScrollbarThickness),
    )
  }
}

@Composable
private fun VirtualHorizontalScrollbar(
  scrollState: ScrollState,
  modifier: Modifier = Modifier,
) {
  val scope = rememberCoroutineScope()
  val density = LocalDensity.current
  val maxScroll = scrollState.maxValue
  if (maxScroll <= 0) return

  BoxWithConstraints(
    modifier =
      modifier
        .testTag(VIRTUAL_TABLE_HORIZONTAL_SCROLLBAR_TAG)
        .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.7f))
  ) {
    val trackPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
    val minThumbPx = with(density) { MinScrollbarThumbSize.toPx() }.coerceAtMost(trackPx)
    val totalPx = trackPx + maxScroll.toFloat()
    val thumbPx = (trackPx * (trackPx / totalPx)).coerceIn(minThumbPx, trackPx)
    val travelPx = (trackPx - thumbPx).coerceAtLeast(1f)
    val fraction = (scrollState.value.toFloat() / maxScroll.toFloat()).coerceIn(0f, 1f)
    val thumbOffsetPx = (fraction * travelPx).roundToInt()

    val currentThumbPx by rememberUpdatedState(thumbPx)
    val currentTravelPx by rememberUpdatedState(travelPx)
    val currentMaxScroll by rememberUpdatedState(maxScroll)
    val currentThumbOffsetPx by rememberUpdatedState(thumbOffsetPx)

    Box(
      modifier =
        Modifier.fillMaxSize()
          .pointerInput(scrollState) {
            detectTapGestures { offset ->
              val f = ((offset.x - currentThumbPx / 2f) / currentTravelPx).coerceIn(0f, 1f)
              scope.launch { scrollState.scrollTo((f * currentMaxScroll).roundToInt()) }
            }
          }
          .pointerInput(scrollState) {
            var dragOffset = 0f
            detectHorizontalDragGestures(
              onDragStart = { start ->
                val onThumb =
                  start.x >= currentThumbOffsetPx &&
                    start.x <= currentThumbOffsetPx + currentThumbPx
                dragOffset =
                  if (onThumb) currentThumbOffsetPx.toFloat()
                  else (start.x - currentThumbPx / 2f).coerceIn(0f, currentTravelPx)
                if (!onThumb) {
                  val f = (dragOffset / currentTravelPx).coerceIn(0f, 1f)
                  scope.launch { scrollState.scrollTo((f * currentMaxScroll).roundToInt()) }
                }
              },
              onHorizontalDrag = { change, dragAmount ->
                change.consume()
                dragOffset = (dragOffset + dragAmount).coerceIn(0f, currentTravelPx)
                val f = (dragOffset / currentTravelPx).coerceIn(0f, 1f)
                scope.launch { scrollState.scrollTo((f * currentMaxScroll).roundToInt()) }
              },
            )
          }
    ) {
      Box(
        modifier =
          Modifier.offset { IntOffset(thumbOffsetPx, 0) }
            .width(with(density) { thumbPx.toDp() })
            .fillMaxHeight()
            .padding(vertical = ScrollbarThumbPadding)
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
      )
    }
  }
}

@Composable
private fun VirtualVerticalScrollbar(
  listState: LazyListState,
  rowCount: Int,
  modifier: Modifier = Modifier,
) {
  val scope = rememberCoroutineScope()
  val density = LocalDensity.current
  val visibleCount = listState.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
  if (rowCount <= visibleCount) return

  BoxWithConstraints(
    modifier =
      modifier
        .testTag(VIRTUAL_TABLE_VERTICAL_SCROLLBAR_TAG)
        .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.7f))
  ) {
    val trackPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
    val minThumbPx = with(density) { MinScrollbarThumbSize.toPx() }.coerceAtMost(trackPx)
    val thumbPx =
      (trackPx * (visibleCount.toFloat() / rowCount.toFloat())).coerceIn(minThumbPx, trackPx)
    val travelPx = (trackPx - thumbPx).coerceAtLeast(1f)
    val maxFirstIndex = (rowCount - visibleCount).coerceAtLeast(1)
    val fraction =
      (listState.firstVisibleItemIndex.toFloat() / maxFirstIndex.toFloat()).coerceIn(0f, 1f)
    val thumbOffsetPx = (fraction * travelPx).roundToInt()

    val currentThumbPx by rememberUpdatedState(thumbPx)
    val currentTravelPx by rememberUpdatedState(travelPx)
    val currentMaxFirstIndex by rememberUpdatedState(maxFirstIndex)
    val currentRowCount by rememberUpdatedState(rowCount)
    val currentThumbOffsetPx by rememberUpdatedState(thumbOffsetPx)

    Box(
      modifier =
        Modifier.fillMaxSize()
          .pointerInput(listState) {
            detectTapGestures { offset ->
              val f = ((offset.y - currentThumbPx / 2f) / currentTravelPx).coerceIn(0f, 1f)
              val target = (f * currentMaxFirstIndex).roundToInt().coerceIn(0, currentRowCount - 1)
              scope.launch { listState.scrollToItem(target) }
            }
          }
          .pointerInput(listState) {
            var dragOffset = 0f
            detectVerticalDragGestures(
              onDragStart = { start ->
                val onThumb =
                  start.y >= currentThumbOffsetPx &&
                    start.y <= currentThumbOffsetPx + currentThumbPx
                dragOffset =
                  if (onThumb) currentThumbOffsetPx.toFloat()
                  else (start.y - currentThumbPx / 2f).coerceIn(0f, currentTravelPx)
                if (!onThumb) {
                  val f = (dragOffset / currentTravelPx).coerceIn(0f, 1f)
                  val target =
                    (f * currentMaxFirstIndex).roundToInt().coerceIn(0, currentRowCount - 1)
                  scope.launch { listState.scrollToItem(target) }
                }
              },
              onVerticalDrag = { change, dragAmount ->
                change.consume()
                dragOffset = (dragOffset + dragAmount).coerceIn(0f, currentTravelPx)
                val f = (dragOffset / currentTravelPx).coerceIn(0f, 1f)
                val target =
                  (f * currentMaxFirstIndex).roundToInt().coerceIn(0, currentRowCount - 1)
                scope.launch { listState.scrollToItem(target) }
              },
            )
          }
    ) {
      Box(
        modifier =
          Modifier.offset { IntOffset(0, thumbOffsetPx) }
            .height(with(density) { thumbPx.toDp() })
            .fillMaxWidth()
            .padding(horizontal = ScrollbarThumbPadding)
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
      )
    }
  }
}
