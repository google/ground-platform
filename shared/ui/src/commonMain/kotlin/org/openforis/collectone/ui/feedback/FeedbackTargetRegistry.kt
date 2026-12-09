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

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo

/**
 * Tracks static Compose UI element identifiers and their root-space bounds so an extra-long press
 * at any screen coordinate resolves to the innermost tagged UI element without capturing user data.
 */
class FeedbackTargetRegistry {
  private data class Entry(val elementId: String, val bounds: Rect)

  private val entries = LinkedHashMap<Any, Entry>()

  fun update(token: Any, elementId: String, bounds: Rect) {
    if (bounds.width > 0f && bounds.height > 0f) {
      entries[token] = Entry(elementId = elementId, bounds = bounds)
    } else {
      entries.remove(token)
    }
  }

  fun remove(token: Any) {
    entries.remove(token)
  }

  /**
   * Returns the static [elementId] of the smallest (innermost) registered element whose bounds
   * contain [positionInRoot], or `null` if none match.
   */
  fun findTargetAt(positionInRoot: Offset): String? {
    var bestId: String? = null
    var bestArea = Float.POSITIVE_INFINITY
    for (entry in entries.values) {
      if (entry.bounds.contains(positionInRoot)) {
        val area = entry.bounds.width * entry.bounds.height
        if (area <= bestArea) {
          bestArea = area
          bestId = entry.elementId
        }
      }
    }
    return bestId
  }

  companion object {
    private val STATIC_ELEMENT_ID_PATTERN = Regex("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+")

    /** True when [elementId] is a valid static, dot-separated UI element identifier. */
    fun isValidStaticId(elementId: String): Boolean = STATIC_ELEMENT_ID_PATTERN.matches(elementId)
  }
}

/** Provides the active [FeedbackTargetRegistry] to descendant [Modifier.feedbackTarget] nodes. */
val LocalFeedbackTargetRegistry = staticCompositionLocalOf<FeedbackTargetRegistry?> { null }

/**
 * Tags this composable with a static [elementId] (for example, `"mobile.map.layers_button"`) for
 * in-app feedback attribution. Never pass dynamic user data, entity IDs, or labels.
 */
fun Modifier.feedbackTarget(elementId: String): Modifier =
  this.then(FeedbackTargetElement(elementId))

private data class FeedbackTargetElement(val elementId: String) :
  ModifierNodeElement<FeedbackTargetNode>() {
  override fun create(): FeedbackTargetNode = FeedbackTargetNode(elementId)

  override fun update(node: FeedbackTargetNode) {
    node.updateElementId(elementId)
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "feedbackTarget"
    properties["elementId"] = elementId
  }
}

private class FeedbackTargetNode(private var elementId: String) :
  Modifier.Node(), GlobalPositionAwareModifierNode, CompositionLocalConsumerModifierNode {

  private var lastBounds: Rect? = null

  fun updateElementId(newId: String) {
    if (elementId == newId) return
    elementId = newId
    val bounds = lastBounds ?: return
    currentValueOf(LocalFeedbackTargetRegistry)?.update(this, elementId, bounds)
  }

  override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
    if (!isAttached) return
    val bounds = coordinates.boundsInRoot()
    lastBounds = bounds
    currentValueOf(LocalFeedbackTargetRegistry)?.update(this, elementId, bounds)
  }

  override fun onDetach() {
    lastBounds = null
    currentValueOf(LocalFeedbackTargetRegistry)?.remove(this)
    super.onDetach()
  }
}
