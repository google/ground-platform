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

import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal const val DEFAULT_COLUMN_OVERSCAN = 2

/**
 * Precomputes cumulative horizontal pixel offsets of [columnWidthsPx]: `offsets[i]` is the left
 * edge of column `i`, and `offsets[columnWidthsPx.size]` is the total column width.
 */
fun computeColumnOffsetsPx(columnWidthsPx: FloatArray): FloatArray {
  val offsets = FloatArray(columnWidthsPx.size + 1)
  var acc = 0f
  for (i in columnWidthsPx.indices) {
    offsets[i] = acc
    acc += columnWidthsPx[i].coerceAtLeast(1f)
  }
  offsets[columnWidthsPx.size] = acc
  return offsets
}

/**
 * Returns the inclusive column index range intersecting `[scrollPx, scrollPx + viewportWidthPx]`
 * (after [leadingWidthPx]), padded by [overscan] columns on each side. Runs in O(log C) via binary
 * search over [columnOffsetsPx].
 */
fun visibleVariableColumnRange(
  columnOffsetsPx: FloatArray,
  scrollPx: Float,
  viewportWidthPx: Int,
  leadingWidthPx: Float = 0f,
  overscan: Int = DEFAULT_COLUMN_OVERSCAN,
): IntRange {
  val columnCount = columnOffsetsPx.size - 1
  if (columnCount <= 0) return IntRange.EMPTY
  if (viewportWidthPx <= 0) return 0 until columnCount
  val visibleStart = (scrollPx - leadingWidthPx).coerceAtLeast(0f)
  val visibleEnd = (scrollPx + viewportWidthPx - leadingWidthPx).coerceAtLeast(visibleStart)
  val firstVisible = findColumnAtOffset(columnOffsetsPx, visibleStart)
  val lastVisible = findColumnAtOffset(columnOffsetsPx, visibleEnd)
  val first = (firstVisible - overscan).coerceIn(0, columnCount - 1)
  val last = (lastVisible + overscan).coerceIn(first, columnCount - 1)
  return first..last
}

private fun findColumnAtOffset(offsets: FloatArray, x: Float): Int {
  val lastCol = offsets.size - 2
  if (x <= 0f) return 0
  if (x >= offsets[lastCol]) return lastCol
  var low = 0
  var high = lastCol
  while (low < high) {
    val mid = (low + high + 1) ushr 1
    if (offsets[mid] <= x) low = mid else high = mid - 1
  }
  return low
}

internal fun computeLeadingSpacerWidth(
  visibleColumns: IntRange,
  columnOffsetsPx: FloatArray,
  density: androidx.compose.ui.unit.Density,
): Dp =
  if (visibleColumns.isEmpty() || visibleColumns.first == 0) 0.dp
  else with(density) { columnOffsetsPx[visibleColumns.first].toDp() }

internal fun computeTrailingSpacerWidth(
  visibleColumns: IntRange,
  columnOffsetsPx: FloatArray,
  density: androidx.compose.ui.unit.Density,
): Dp {
  val lastCol = columnOffsetsPx.size - 2
  if (visibleColumns.isEmpty() || visibleColumns.last >= lastCol) return 0.dp
  val trailingPx =
    (columnOffsetsPx[lastCol + 1] - columnOffsetsPx[visibleColumns.last + 1]).coerceAtLeast(0f)
  return with(density) { trailingPx.toDp() }
}
