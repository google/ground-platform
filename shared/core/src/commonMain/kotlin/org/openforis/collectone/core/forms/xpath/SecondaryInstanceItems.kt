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
package org.openforis.collectone.core.forms.xpath

import org.openforis.collectone.core.forms.xpath.model.XPathNode

/**
 * Shared traversal and field-extraction helpers for secondary instance items used by both XPath
 * lookup functions (`jr:choice-name()`, `pulldata()`) and form-engine itemset resolution.
 */
internal object SecondaryInstanceItems {
  private const val ITEXT_PREFIX = "jr:itext("

  /**
   * Returns the standard `root/item` children under [root], falling back to direct `item` nodes.
   */
  fun defaultItems(root: XPathNode): List<XPathNode> =
    root.children("root").flatMap { it.children("item") }.ifEmpty { root.children("item") }

  /**
   * Resolves candidate item nodes under [root] along slash-separated [nodesetPath], or via
   * [defaultItems] when [nodesetPath] is empty. When [fallbackToDefaultItems] is true and a
   * non-empty [nodesetPath] matches no nodes, falls back to [defaultItems].
   */
  fun resolveItems(
    root: XPathNode,
    nodesetPath: String,
    fallbackToDefaultItems: Boolean,
  ): List<XPathNode> {
    if (nodesetPath.isEmpty()) return defaultItems(root)
    var current = listOf(root)
    for (segment in nodesetPath.split('/').filter { it.isNotEmpty() }) {
      current = current.flatMap { it.children(segment) }
    }
    return if (fallbackToDefaultItems) current.ifEmpty { defaultItems(root) } else current
  }

  /** Returns the XPath string value of the first child named [childName] under [itemNode]. */
  fun childText(itemNode: XPathNode, childName: String): String? =
    itemNode.children(childName).firstOrNull()?.extractValue()?.toXPathString()

  /** Unwraps `jr:itext(<arg>)` and returns the trimmed inner expression, or `null` otherwise. */
  fun unwrapItextCall(ref: String): String? =
    if (ref.startsWith(ITEXT_PREFIX) && ref.endsWith(")")) {
      ref.removePrefix(ITEXT_PREFIX).removeSuffix(")").trim()
    } else {
      null
    }
}
