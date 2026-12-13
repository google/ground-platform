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
import org.openforis.collectone.core.forms.xpath.model.XPathValue
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.TranslationCatalog

/**
 * Immutable evaluation context passed during XPath expression evaluation.
 *
 * Encapsulates the primary instance virtual tree, active context node (`.`), active question node
 * (`current()`), repeat position/size, secondary lookup dataset provider, translations, and
 * deterministic clock/PRNG hooks for testing.
 */
public data class EvaluationContext(
  /** Virtual document root node of the primary instance (`/`). */
  val rootNode: XPathNode,
  /** Current context node (`.`). Defaults to the primary instance element node (`/data`). */
  val contextNode: XPathNode =
    if (rootNode is XPathNode.DocumentRootNode) rootNode.instanceElementNode else rootNode,
  /**
   * The node representing the question/binding currently being evaluated. Returned by the XForms
   * `current()` function inside filter predicates (e.g. `instance('cities')/root/item[state =
   * current()/../state]`).
   */
  val currentQuestionNode: XPathNode = contextNode,
  /**
   * 1-based position index of [contextNode] within the active evaluation node-set (`position()`).
   */
  val contextPosition: Int = contextNode.repeatIndex,
  /** Total size of the active evaluation node-set (`last()`). */
  val contextSize: Int = contextNode.siblingRepeatCount,
  /** Provider for secondary instances (`instance('id')` and `pulldata()`). */
  val secondaryInstanceProvider: SecondaryInstanceProvider = SecondaryInstanceProvider.EMPTY,
  /** Optional form definition providing choice labels (`jr:choice-name`) and translations. */
  val formDef: FormDef? = null,
  /** Optional explicit translation catalog (defaults to `formDef.model.translations`). */
  val translations: TranslationCatalog? = formDef?.model?.translations,
  /**
   * Active BCP-47 language tag or language name for `jr:itext()` (defaults to
   * `formDef.default_language`).
   */
  val activeLanguage: String? = formDef?.default_language,
  /** Named variables accessible via `$var` or `${var}`. */
  val variables: Map<String, XPathValue> = emptyMap(),
  /**
   * Supplier for current UTC epoch milliseconds (`today()` and `now()`). Defaults to the fixed
   * [DEFAULT_EPOCH_MILLIS] (2026-09-17T00:00:00Z) for deterministic tests.
   */
  val clockEpochMillis: () -> Long = { DEFAULT_EPOCH_MILLIS },
  /**
   * Offset in milliseconds of the local time zone from UTC at a UTC epoch-millisecond instant, so
   * `today()` is the local calendar day. Defaults to UTC.
   */
  val utcOffsetMillis: (epochMillis: Long) -> Long = { 0L },
  /** Optional deterministic seed for `random()` and `uuid()`. */
  val randomSeed: Long? = null,
) {

  /** Creates a child context for evaluating a step or predicate on [newNode]. */
  public fun withContextNode(
    newNode: XPathNode,
    position: Int = newNode.repeatIndex,
    size: Int = newNode.siblingRepeatCount,
  ): EvaluationContext = copy(contextNode = newNode, contextPosition = position, contextSize = size)

  public companion object {
    // Default epoch millis: 2026-09-17T00:00:00Z (can be overridden by platform clock)
    public const val DEFAULT_EPOCH_MILLIS: Long = 1789603200000L
  }
}
