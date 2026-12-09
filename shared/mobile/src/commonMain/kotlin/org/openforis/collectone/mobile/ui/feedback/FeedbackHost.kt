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
package org.openforis.collectone.mobile.ui.feedback

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.openforis.collectone.app.domain.repository.DeviceInfoProvider
import org.openforis.collectone.app.domain.repository.FeedbackRepository
import org.openforis.collectone.ui.feedback.FeedbackTargetRegistry
import org.openforis.collectone.ui.feedback.LocalFeedbackTargetRegistry

/** Hold duration required to trigger in-app feedback without colliding with standard long press. */
const val EXTRA_LONG_PRESS_TIMEOUT_MS = 1_500L

/**
 * Root wrapper that observes stationary extra-long presses across [content], captures a pre-sheet
 * screenshot, resolves the innermost static [FeedbackTargetRegistry] element ID, and opens
 * [ProvideFeedbackBottomSheet].
 */
@Composable
fun FeedbackHost(
  feedbackRepository: FeedbackRepository,
  deviceInfoProvider: DeviceInfoProvider,
  fallbackElementId: () -> String,
  modifier: Modifier = Modifier,
  holdDurationMs: Long = EXTRA_LONG_PRESS_TIMEOUT_MS,
  content: @Composable () -> Unit,
) {
  val registry = remember { FeedbackTargetRegistry() }
  val screenCapture = rememberScreenCaptureClient()
  val haptic = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }

  var activeSession by remember { mutableStateOf<FeedbackSession?>(null) }
  var isSubmitting by remember { mutableStateOf(false) }

  fun openFeedbackAt(positionInRoot: Offset) {
    if (activeSession != null) return
    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    val elementId = registry.findTargetAt(positionInRoot) ?: fallbackElementId()
    scope.launch {
      val screenshot = runCatching { screenCapture.capture() }.getOrNull()
      val diagnostics = deviceInfoProvider.diagnostics()
      activeSession =
        FeedbackSession(
          uiElementId = elementId,
          diagnostics = diagnostics,
          screenshot = screenshot,
        )
    }
  }

  CompositionLocalProvider(LocalFeedbackTargetRegistry provides registry) {
    Box(
      modifier =
        modifier.fillMaxSize().pointerInput(holdDurationMs) {
          val touchSlop = viewConfiguration.touchSlop
          awaitPointerEventScope {
            var pendingJob: Job? = null
            var downPosition: Offset? = null
            var activePointerId: Long? = null
            while (true) {
              val event = awaitPointerEvent(PointerEventPass.Initial)
              val pressed = event.changes.filter { it.pressed }
              if (pressed.size != 1 || activeSession != null) {
                pendingJob?.cancel()
                pendingJob = null
                downPosition = null
                activePointerId = null
                continue
              }
              val change = pressed.single()
              if (activePointerId == null) {
                activePointerId = change.id.value
                downPosition = change.position
                val triggerPos = change.position
                pendingJob = scope.launch {
                  delay(holdDurationMs)
                  openFeedbackAt(triggerPos)
                }
              } else if (
                activePointerId != change.id.value ||
                  (downPosition != null &&
                    (change.position - downPosition).getDistance() > touchSlop)
              ) {
                pendingJob?.cancel()
                pendingJob = null
                downPosition = null
                activePointerId = null
              }
            }
          }
        }
    ) {
      content()

      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
      )

      activeSession?.let { session ->
        ProvideFeedbackBottomSheet(
          session = session,
          isSubmitting = isSubmitting,
          onDismiss = { activeSession = null },
          onSubmit = { draft ->
            scope.launch {
              isSubmitting = true
              val result = runCatching { feedbackRepository.submit(draft) }
              isSubmitting = false
              if (result.isSuccess) {
                activeSession = null
                snackbarHostState.showSnackbar("Feedback queued for upload")
              } else {
                snackbarHostState.showSnackbar("Couldn't save feedback. Please try again.")
              }
            }
          },
        )
      }
    }
  }
}
