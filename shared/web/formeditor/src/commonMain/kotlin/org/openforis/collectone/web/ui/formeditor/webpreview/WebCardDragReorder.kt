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
package org.openforis.collectone.web.ui.formeditor.webpreview

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import org.openforis.collectone.app.ui.common.DragAxis
import org.openforis.collectone.app.ui.common.awaitDragPastSlop
import org.openforis.collectone.app.ui.common.dragSlopFor
import org.openforis.collectone.web.ui.formeditor.canvas.dragShiftFor

/**
 * Measured layout bounds for variable-height cards inside [WebLayoutCanvasPanel], used to align
 * [WebFlowSkipRail], [WebStepInsertOverlay], and vertical question-card drag reordering.
 */
@Stable
internal class WebPanelLayoutMetrics {
  var panelTotalHeightPx by mutableFloatStateOf(0f)
  var cardsBoxTopInPanelPx by mutableFloatStateOf(0f)
  var footerCenterYInBoxPx by mutableFloatStateOf(-1f)
  val cardBoundsInBox = mutableStateMapOf<Int, Pair<Float, Float>>()

  fun recordPanelHeight(heightPx: Float) {
    if (heightPx > 0f && abs(panelTotalHeightPx - heightPx) > 0.5f) {
      panelTotalHeightPx = heightPx
    }
  }

  fun recordCardsBoxTop(topInPanelPx: Float) {
    if (topInPanelPx >= 0f && abs(cardsBoxTopInPanelPx - topInPanelPx) > 0.5f) {
      cardsBoxTopInPanelPx = topInPanelPx
    }
  }

  fun recordCard(index: Int, topInBoxPx: Float, heightPx: Float) {
    val bottom = topInBoxPx + heightPx
    val existing = cardBoundsInBox[index]
    if (
      existing == null ||
        abs(existing.first - topInBoxPx) > 0.5f ||
        abs(existing.second - bottom) > 0.5f
    ) {
      cardBoundsInBox[index] = topInBoxPx to bottom
    }
  }

  fun recordFooter(centerYInBoxPx: Float) {
    if (abs(footerCenterYInBoxPx - centerYInBoxPx) > 0.5f) {
      footerCenterYInBoxPx = centerYInBoxPx
    }
  }

  fun trimCards(count: Int) {
    cardBoundsInBox.keys.filter { it >= count }.forEach { cardBoundsInBox.remove(it) }
  }

  fun resolvedBounds(
    count: Int,
    topPaddingPx: Float,
    fallbackHeightPx: Float,
    gapPx: Float,
  ): List<Pair<Float, Float>> {
    var cursor = topPaddingPx
    return List(count) { idx ->
      val measured = cardBoundsInBox[idx]
      if (measured != null) {
        cursor = measured.second + gapPx
        measured
      } else {
        val top = cursor
        val bottom = top + fallbackHeightPx
        cursor = bottom + gapPx
        top to bottom
      }
    }
  }
}

/**
 * Target slot index when dragging a variable-height item starting at [from] vertically by [offset]
 * pixels across items whose pre-drag `(top, bottom)` bounds are in [bounds].
 */
internal fun variableDragTargetIndex(
  from: Int,
  offset: Float,
  bounds: List<Pair<Float, Float>>,
): Int {
  if (from !in bounds.indices) return -1
  val (fromTop, fromBottom) = bounds[from]
  var target = from
  if (offset > 0f) {
    val draggedBottom = fromBottom + offset
    for (i in (from + 1) until bounds.size) {
      val siblingCenter = (bounds[i].first + bounds[i].second) / 2f
      if (draggedBottom > siblingCenter) target = i else break
    }
  } else if (offset < 0f) {
    val draggedTop = fromTop + offset
    for (i in (from - 1) downTo 0) {
      val siblingCenter = (bounds[i].first + bounds[i].second) / 2f
      if (draggedTop < siblingCenter) target = i else break
    }
  }
  return target
}

/**
 * Vertical drag-and-drop reordering state for variable-height cards inside [WebLayoutCanvasPanel].
 */
@Stable
internal class WebCardDragReorderState {
  var draggingKey: String? by mutableStateOf(null)
    private set

  var fromIndex: Int by mutableIntStateOf(-1)
    private set

  var offset: Float by mutableFloatStateOf(0f)
    private set

  var draggedHeightPx: Float by mutableFloatStateOf(0f)
    private set

  private var gapPx: Float = 0f
  private var itemBounds: List<Pair<Float, Float>> = emptyList()

  val isDragging: Boolean
    get() = draggingKey != null

  val targetIndex: Int
    get() = if (isDragging) variableDragTargetIndex(fromIndex, offset, itemBounds) else -1

  fun start(key: String, index: Int, bounds: List<Pair<Float, Float>>, gapPx: Float) {
    if (index !in bounds.indices) return
    draggingKey = key
    fromIndex = index
    itemBounds = bounds
    this.gapPx = gapPx
    draggedHeightPx = (bounds[index].second - bounds[index].first).coerceAtLeast(1f)
    offset = 0f
  }

  fun dragBy(delta: Float) {
    if (!isDragging || fromIndex !in itemBounds.indices) return
    val firstTop = itemBounds.first().first
    val lastBottom = itemBounds.last().second
    val startTop = itemBounds[fromIndex].first
    val minOffset = firstTop - startTop - draggedHeightPx / 2f
    val maxOffset = (lastBottom - draggedHeightPx) - startTop + draggedHeightPx / 2f
    offset = (offset + delta).coerceIn(minOffset, maxOffset)
  }

  fun shiftPxFor(index: Int): Float =
    if (!isDragging || index == fromIndex) 0f
    else dragShiftFor(index, fromIndex, targetIndex) * (draggedHeightPx + gapPx)

  fun dropIndicatorYInBoxPx(): Float? {
    val target = targetIndex
    if (!isDragging || target !in itemBounds.indices || target == fromIndex) return null
    return if (target < fromIndex) {
      itemBounds[target].first - gapPx / 2f
    } else {
      itemBounds[target].second + gapPx / 2f
    }
  }

  fun end(): Pair<String, Int>? {
    val key = draggingKey ?: return null
    val result = key to targetIndex
    cancel()
    return result
  }

  fun cancel() {
    draggingKey = null
    fromIndex = -1
    offset = 0f
    itemBounds = emptyList()
  }
}

/**
 * Vertical drag-to-reorder modifier for variable-height cards, attached to the card's header strip
 * so clicks on the header type selector and vertical drags on choice rows stay independent.
 */
internal fun Modifier.webCardDragToReorder(
  state: WebCardDragReorderState,
  key: String,
  index: Int,
  count: Int,
  gapPx: Float,
  boundsSnapshot: () -> List<Pair<Float, Float>>,
  onMove: (key: String, toIndex: Int) -> Unit,
  autoScroll: (() -> Float)? = null,
): Modifier {
  if (count <= 1) return this
  return pointerInput(key, index, count, gapPx) {
    fun step(delta: Float) {
      state.dragBy(delta)
      autoScroll?.invoke()?.let { scrolled -> if (scrolled != 0f) state.dragBy(scrolled) }
    }
    awaitEachGesture {
      val down = awaitFirstDown(requireUnconsumed = false)
      val (start, travel) =
        awaitDragPastSlop(down, dragSlopFor(down), DragAxis.VERTICAL) ?: return@awaitEachGesture
      val bounds = boundsSnapshot()
      if (index !in bounds.indices) return@awaitEachGesture
      state.start(key, index, bounds, gapPx)
      try {
        step(travel.y)
        val released =
          drag(start.id) { change ->
            step(change.positionChange().y)
            change.consume()
          }
        if (released) {
          state.end()?.let { (k, to) -> if (to >= 0 && to != index) onMove(k, to) }
        } else {
          state.cancel()
        }
      } catch (e: CancellationException) {
        state.cancel()
        throw e
      }
    }
  }
}
