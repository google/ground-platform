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
package org.openforis.collectone.web.ui.formeditor.canvas

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import org.openforis.collectone.app.ui.common.DragAxis
import org.openforis.collectone.app.ui.common.MouseDragSlop
import org.openforis.collectone.app.ui.common.awaitDragPastSlop
import org.openforis.collectone.app.ui.common.dragSlopFor

/** Index an item starting at [from] lands on after being dragged [delta] px in a [pitch] list. */
fun dragTargetIndex(from: Int, delta: Float, pitch: Float, count: Int): Int {
  if (count <= 0) return -1
  return (from + (delta / pitch).roundToInt()).coerceIn(0, count - 1)
}

/**
 * Direction (-1, 0, +1) the item at [index] shifts while the item at [from] hovers over [target].
 */
fun dragShiftFor(index: Int, from: Int, target: Int): Int =
  when {
    from < target && index in (from + 1)..target -> -1
    from > target && index in target until from -> 1
    else -> 0
  }

/** Returns a copy of this list with the element at [from] moved to [to]. */
fun <T> List<T>.moved(from: Int, to: Int): List<T> {
  if (from !in indices || to !in indices || from == to) return this
  return toMutableList().apply { add(to, removeAt(from)) }
}

/**
 * Makes this item draggable within a [DragReorderState] list. [onMove] receives the item key and
 * its drop index. [autoScroll] is called after each drag step and returns how many pixels the
 * surrounding container scrolled, so the dragged item stays under the pointer.
 *
 * A drag only starts past [dragSlopFor] (see [MouseDragSlop]), so a click with a slightly moving
 * mouse still reaches the item's `clickable`.
 */
fun Modifier.dragToReorder(
  state: DragReorderState,
  key: String,
  index: Int,
  count: Int,
  pitchPx: Float,
  axis: DragAxis,
  onMove: (key: String, toIndex: Int) -> Unit,
  autoScroll: (() -> Float)? = null,
): Modifier =
  pointerInput(key, index, count, pitchPx) {
    fun along(offset: Offset) = if (axis == DragAxis.HORIZONTAL) offset.x else offset.y
    fun step(delta: Float) {
      state.dragBy(delta)
      autoScroll?.invoke()?.let { scrolled -> if (scrolled != 0f) state.dragBy(scrolled) }
    }
    awaitEachGesture {
      val down = awaitFirstDown(requireUnconsumed = false)
      val (start, travel) =
        awaitDragPastSlop(down, dragSlopFor(down), axis) ?: return@awaitEachGesture
      state.start(key, index, count, pitchPx)
      try {
        step(along(travel))
        val released =
          drag(start.id) { change ->
            step(along(change.positionChange()))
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
