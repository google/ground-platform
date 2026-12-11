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
package org.openforis.collectone.ui.feedback

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Hold duration required to trigger in-app feedback without colliding with standard long press. */
const val EXTRA_LONG_PRESS_TIMEOUT_MS = 1_500L

/**
 * Observes a stationary single-pointer hold lasting [holdDurationMs] in [PointerEventPass.Initial]
 * without consuming events, invoking [onTrigger] with the initial pointer position in this node's
 * coordinates.
 *
 * For mouse pointers, only primary-button holds trigger [onTrigger] so secondary/context clicks do
 * not accidentally open feedback.
 */
@Composable
fun Modifier.observeExtraLongPress(
  holdDurationMs: Long = EXTRA_LONG_PRESS_TIMEOUT_MS,
  isBlocked: () -> Boolean,
  onTrigger: (Offset) -> Unit,
): Modifier {
  val currentIsBlocked by rememberUpdatedState(isBlocked)
  val currentOnTrigger by rememberUpdatedState(onTrigger)
  return pointerInput(holdDurationMs) {
    val touchSlop = viewConfiguration.touchSlop
    coroutineScope {
      val gestureScope = this
      awaitPointerEventScope {
        var pendingJob: Job? = null
        var downPosition: Offset? = null
        var activePointerId: Long? = null
        fun reset() {
          pendingJob?.cancel()
          pendingJob = null
          downPosition = null
          activePointerId = null
        }
        while (true) {
          val event = awaitPointerEvent(PointerEventPass.Initial)
          val pressed = event.changes.filter { it.pressed }
          val change =
            pressed.singleOrNull()?.takeUnless {
              currentIsBlocked() ||
                (it.type == PointerType.Mouse && !event.buttons.isPrimaryPressed)
            }
          if (change == null) {
            reset()
          } else if (activePointerId == null) {
            activePointerId = change.id.value
            downPosition = change.position
            val triggerPos = change.position
            pendingJob = gestureScope.launch {
              delay(holdDurationMs)
              if (!currentIsBlocked()) {
                currentOnTrigger(triggerPos)
              }
            }
          } else {
            val start = downPosition
            val movedTooFar = start != null && (change.position - start).getDistance() > touchSlop
            if (activePointerId != change.id.value || movedTooFar) reset()
          }
        }
      }
    }
  }
}
