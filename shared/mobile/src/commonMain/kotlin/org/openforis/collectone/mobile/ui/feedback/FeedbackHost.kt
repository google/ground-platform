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
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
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
 * Trigger exposed by [FeedbackHost] so menu items (such as the mobile navigation drawer) can open
 * the in-app feedback sheet directly with an optional explicit [uiElementId].
 */
val LocalOpenFeedback: ProvidableCompositionLocal<((uiElementId: String?) -> Unit)?> =
  compositionLocalOf {
    null
  }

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
  reporterName: () -> String = { "" },
  reporterEmail: () -> String = { "" },
  holdDurationMs: Long = EXTRA_LONG_PRESS_TIMEOUT_MS,
  content: @Composable () -> Unit,
) {
  val registry = remember { FeedbackTargetRegistry() }
  val screenCapture = rememberScreenCaptureClient()
  val contentGraphicsLayer = rememberGraphicsLayer()
  val haptic = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }

  var activeSession by remember { mutableStateOf<FeedbackSession?>(null) }
  var isSubmitting by remember { mutableStateOf(false) }

  fun openFeedback(explicitElementId: String? = null, positionInRoot: Offset? = null) {
    if (activeSession != null) return
    if (positionInRoot != null) {
      runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    }
    val elementId =
      explicitElementId?.takeIf { it.isNotBlank() }
        ?: positionInRoot?.let { registry.findTargetAt(it) }
        ?: fallbackElementId()
    scope.launch {
      val screenshot =
        runCatching { screenCapture.capture() }.getOrNull()
          ?: runCatching { encodeScreenshotBitmap(contentGraphicsLayer.toImageBitmap()) }
            .getOrNull()
      val diagnostics = deviceInfoProvider.diagnostics()
      activeSession =
        FeedbackSession(
          uiElementId = elementId,
          diagnostics = diagnostics,
          screenshot = screenshot,
          reporterName = reporterName().trim(),
          reporterEmail = reporterEmail().trim(),
        )
    }
  }

  CompositionLocalProvider(
    LocalFeedbackTargetRegistry provides registry,
    LocalOpenFeedback provides { elementId -> openFeedback(explicitElementId = elementId) },
  ) {
    Box(
      modifier =
        modifier
          .fillMaxSize()
          .observeExtraLongPress(
            holdDurationMs = holdDurationMs,
            isBlocked = { activeSession != null },
            scope = scope,
            onTrigger = { pos -> openFeedback(positionInRoot = pos) },
          )
    ) {
      Box(
        modifier =
          Modifier.fillMaxSize().drawWithContent {
            contentGraphicsLayer.record { this@drawWithContent.drawContent() }
            drawLayer(contentGraphicsLayer)
          }
      ) {
        content()
      }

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

private fun Modifier.observeExtraLongPress(
  holdDurationMs: Long,
  isBlocked: () -> Boolean,
  scope: kotlinx.coroutines.CoroutineScope,
  onTrigger: (Offset) -> Unit,
): Modifier =
  pointerInput(holdDurationMs) {
    val touchSlop = viewConfiguration.touchSlop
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
        if (pressed.size != 1 || isBlocked()) {
          reset()
          continue
        }
        val change = pressed.single()
        if (activePointerId == null) {
          activePointerId = change.id.value
          downPosition = change.position
          val triggerPos = change.position
          pendingJob = scope.launch {
            delay(holdDurationMs)
            onTrigger(triggerPos)
          }
        } else {
          val start = downPosition
          val movedTooFar = start != null && (change.position - start).getDistance() > touchSlop
          if (activePointerId != change.id.value || movedTooFar) reset()
        }
      }
    }
  }
