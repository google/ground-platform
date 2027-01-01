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
package org.openforis.collectone.web.ui.formeditor

import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag

/** Editable question field shared between a flow-canvas card and the properties panel. */
internal sealed interface QuestionFieldTarget {
  data object Type : QuestionFieldTarget

  data object Label : QuestionFieldTarget

  data object Hint : QuestionFieldTarget

  data class Choice(val index: Int) : QuestionFieldTarget

  val testKey: String
    get() =
      when (this) {
        Type -> "type"
        Label -> "label"
        Hint -> "hint"
        is Choice -> "choice-$index"
      }
}

/** Which pane initiated focus on an [ActiveQuestionField]. */
internal enum class EditorFieldFocusSource {
  CANVAS,
  PROPERTIES_PANEL,
}

/** Currently focused question field across the form canvas and right-hand properties panel. */
internal data class ActiveQuestionField(
  val questionKey: String,
  val target: QuestionFieldTarget,
  val source: EditorFieldFocusSource,
)

/**
 * Coordinates visual focus and scroll synchronization between inline-editable flow-canvas cards and
 * the right-hand properties panel without stealing keyboard focus from the active text field.
 */
@Stable
internal class EditorFieldFocusCoordinator {
  var activeField: ActiveQuestionField? by mutableStateOf(null)
    private set

  fun focusFromCanvas(questionKey: String, target: QuestionFieldTarget) {
    activeField = ActiveQuestionField(questionKey, target, EditorFieldFocusSource.CANVAS)
  }

  fun clearFromCanvas(questionKey: String, target: QuestionFieldTarget? = null) {
    clearIfMatching(EditorFieldFocusSource.CANVAS, questionKey, target)
  }

  fun focusFromPanel(questionKey: String, target: QuestionFieldTarget) {
    activeField = ActiveQuestionField(questionKey, target, EditorFieldFocusSource.PROPERTIES_PANEL)
  }

  fun clearFromPanel(questionKey: String, target: QuestionFieldTarget? = null) {
    clearIfMatching(EditorFieldFocusSource.PROPERTIES_PANEL, questionKey, target)
  }

  private fun clearIfMatching(
    source: EditorFieldFocusSource,
    questionKey: String,
    target: QuestionFieldTarget?,
  ) {
    val current = activeField ?: return
    if (current.source != source || current.questionKey != questionKey) return
    if (target == null || current.target == target) activeField = null
  }

  fun clearIfDifferentQuestion(selectedQuestionKey: String?) {
    val current = activeField ?: return
    if (current.questionKey != selectedQuestionKey) activeField = null
  }

  fun isSyncedFromCanvas(questionKey: String, target: QuestionFieldTarget): Boolean {
    val current = activeField ?: return false
    return current.source == EditorFieldFocusSource.CANVAS &&
      current.questionKey == questionKey &&
      current.target == target
  }

  fun panelFocusedTargetFor(questionKey: String): QuestionFieldTarget? {
    val current = activeField ?: return null
    return current.target.takeIf {
      current.source == EditorFieldFocusSource.PROPERTIES_PANEL &&
        current.questionKey == questionKey
    }
  }
}

internal val LocalEditorFieldFocusCoordinator =
  staticCompositionLocalOf<EditorFieldFocusCoordinator?> { null }

@Composable
internal fun rememberEditorFieldFocusCoordinator(
  selectedQuestionKey: String?
): EditorFieldFocusCoordinator {
  val coordinator = remember { EditorFieldFocusCoordinator() }
  LaunchedEffect(selectedQuestionKey) { coordinator.clearIfDifferentQuestion(selectedQuestionKey) }
  return coordinator
}

/** Sync state for a single field inside the right-hand properties panel. */
internal data class SyncedPropertyFieldState(
  val isSyncedFromCanvas: Boolean,
  val modifier: Modifier,
)

/**
 * Connects a right-hand properties-panel field to [LocalEditorFieldFocusCoordinator]: scrolls the
 * field into view and marks [SyncedPropertyFieldState.isSyncedFromCanvas] while the matching field
 * is being edited on the canvas card, and reports panel focus back so the canvas card highlights
 * its corresponding element.
 */
@Composable
internal fun rememberSyncedPropertyFieldState(
  questionKey: String,
  target: QuestionFieldTarget,
  trackFocus: Boolean = true,
): SyncedPropertyFieldState {
  val coordinator = LocalEditorFieldFocusCoordinator.current
  val isSyncedFromCanvas = coordinator?.isSyncedFromCanvas(questionKey, target) == true
  val bringIntoView = remember(questionKey, target) { BringIntoViewRequester() }
  LaunchedEffect(isSyncedFromCanvas, questionKey, target) {
    if (isSyncedFromCanvas) bringIntoView.bringIntoView()
  }
  DisposableEffect(coordinator, questionKey, target) {
    onDispose { coordinator?.clearFromPanel(questionKey, target) }
  }
  val modifier =
    Modifier.bringIntoViewRequester(bringIntoView)
      .then(
        if (trackFocus) {
          Modifier.onFocusChanged { focusState ->
            if (focusState.isFocused) {
              coordinator?.focusFromPanel(questionKey, target)
            } else {
              coordinator?.clearFromPanel(questionKey, target)
            }
          }
        } else {
          Modifier
        }
      )
      .then(
        if (isSyncedFromCanvas) Modifier.testTag("synced-property-field-${target.testKey}")
        else Modifier
      )
  return SyncedPropertyFieldState(isSyncedFromCanvas = isSyncedFromCanvas, modifier = modifier)
}

/**
 * Colors for a right-hand properties-panel `OutlinedTextField` that mirror the focused border,
 * floating label, and a soft container highlight while the matching canvas field is being edited.
 */
@Composable
internal fun syncedPropertyFieldColors(highlighted: Boolean): TextFieldColors {
  val colors = MaterialTheme.colorScheme
  return if (highlighted) {
    OutlinedTextFieldDefaults.colors(
      unfocusedBorderColor = colors.primary,
      unfocusedLabelColor = colors.primary,
      unfocusedContainerColor = colors.primaryContainer.copy(alpha = 0.16f),
      unfocusedLeadingIconColor = colors.primary,
      unfocusedTrailingIconColor = colors.primary,
    )
  } else {
    OutlinedTextFieldDefaults.colors()
  }
}
