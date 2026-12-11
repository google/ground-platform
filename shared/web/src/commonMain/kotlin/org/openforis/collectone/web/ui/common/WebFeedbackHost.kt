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
package org.openforis.collectone.web.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import kotlinx.coroutines.launch
import org.openforis.collectone.app.domain.model.CapturedScreenshot
import org.openforis.collectone.app.domain.repository.DeviceInfoProvider
import org.openforis.collectone.app.domain.repository.FeedbackRepository
import org.openforis.collectone.app.ui.common.encodeScreenshotBitmap
import org.openforis.collectone.ui.feedback.EXTRA_LONG_PRESS_TIMEOUT_MS
import org.openforis.collectone.ui.feedback.FeedbackTargetRegistry
import org.openforis.collectone.ui.feedback.LocalFeedbackTargetRegistry
import org.openforis.collectone.ui.feedback.observeExtraLongPress

private const val WEB_HEADER_OVERFLOW_FEEDBACK_ID = "web.header.overflow.feedback"

private data class WebFeedbackSession(
  val uiElementId: String,
  val screenshot: CapturedScreenshot?,
  val reporterName: String,
  val reporterEmail: String,
)

/**
 * Root wrapper for the web console that observes stationary extra-long presses across [content],
 * captures a pre-dialog screenshot, resolves the innermost static [FeedbackTargetRegistry] element
 * ID, and opens [WebFeedbackDialog]. Also provides [LocalOpenWebFeedback] for the header overflow
 * menu.
 */
@Composable
internal fun WebFeedbackHost(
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
  val contentGraphicsLayer = rememberGraphicsLayer()
  val scope = rememberCoroutineScope()

  var activeSession by remember { mutableStateOf<WebFeedbackSession?>(null) }
  var isOpening by remember { mutableStateOf(false) }

  fun openFeedback(explicitElementId: String? = null, positionInRoot: Offset? = null) {
    if (activeSession != null || isOpening) return
    isOpening = true
    val elementId =
      explicitElementId?.takeIf { it.isNotBlank() }
        ?: positionInRoot?.let { registry.findTargetAt(it) }
        ?: fallbackElementId()
    scope.launch {
      try {
        val screenshot = runCatching {
          encodeScreenshotBitmap(contentGraphicsLayer.toImageBitmap())
        }
          .getOrNull()
        activeSession =
          WebFeedbackSession(
            uiElementId = elementId,
            screenshot = screenshot,
            reporterName = reporterName().trim(),
            reporterEmail = reporterEmail().trim(),
          )
      } finally {
        isOpening = false
      }
    }
  }

  CompositionLocalProvider(
    LocalFeedbackTargetRegistry provides registry,
    LocalOpenWebFeedback provides
      {
        openFeedback(explicitElementId = WEB_HEADER_OVERFLOW_FEEDBACK_ID)
      },
  ) {
    Box(
      modifier =
        modifier
          .fillMaxSize()
          .observeExtraLongPress(
            holdDurationMs = holdDurationMs,
            isBlocked = { activeSession != null || isOpening },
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

      activeSession?.let { session ->
        WebFeedbackDialog(
          feedbackRepository = feedbackRepository,
          deviceInfoProvider = deviceInfoProvider,
          uiElementId = session.uiElementId,
          screenshot = session.screenshot,
          reporterName = session.reporterName,
          reporterEmail = session.reporterEmail,
          onDismiss = { activeSession = null },
          onSubmitted = { activeSession = null },
        )
      }
    }
  }
}
