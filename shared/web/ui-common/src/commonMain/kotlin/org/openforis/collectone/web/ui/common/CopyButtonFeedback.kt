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

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.delay

/** How long a copy button says "Copied" before it offers to copy again. */
const val COPIED_FEEDBACK_MILLIS = 2_500L

/** Whether a copy button was pressed within the last [COPIED_FEEDBACK_MILLIS]. */
@Stable
class CopyFeedbackState internal constructor() {
  /** Presses still showing; the newest one's timer clears them all. */
  internal var presses by mutableIntStateOf(0)

  /** Whether the button shows its "Copied" confirmation. */
  val copied: Boolean
    get() = presses > 0

  /** Shows the confirmation, restarting its timer if it is already showing. */
  fun markCopied() {
    presses++
  }
}

/**
 * State of a copy button's "Copied" confirmation, which clears itself [COPIED_FEEDBACK_MILLIS]
 * after the last press. A new [key] (the text the button copies) starts over.
 */
@Composable
fun rememberCopyFeedback(key: Any? = null): CopyFeedbackState {
  val state = remember(key) { CopyFeedbackState() }
  LaunchedEffect(state, state.presses) {
    if (state.presses > 0) {
      delay(COPIED_FEEDBACK_MILLIS)
      state.presses = 0
    }
  }
  return state
}

/**
 * Content of a copy button: a copy icon and [copyLabel], or a check mark and [copiedLabel] while
 * [copied]. Call it in the button's content.
 */
@Composable
fun CopyButtonContent(
  copied: Boolean,
  copyLabel: String,
  copiedLabel: String,
  iconSize: Dp = ButtonDefaults.IconSize,
  textStyle: TextStyle = LocalTextStyle.current,
) {
  Icon(
    imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
    contentDescription = null,
    modifier = Modifier.size(iconSize),
  )
  Spacer(Modifier.width(ButtonDefaults.IconSpacing))
  Text(text = if (copied) copiedLabel else copyLabel, style = textStyle)
}
