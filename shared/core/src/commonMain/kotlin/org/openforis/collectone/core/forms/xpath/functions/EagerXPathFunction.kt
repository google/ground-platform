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
package org.openforis.collectone.core.forms.xpath.functions

import org.openforis.collectone.core.forms.xpath.EvaluationContext
import org.openforis.collectone.core.forms.xpath.XPathEvaluationException
import org.openforis.collectone.core.forms.xpath.model.XPathValue

/** A call to an eagerly evaluated XPath function: its [name], evaluated [args] and [context]. */
internal class EagerCall(
  val name: String,
  val args: List<XPathValue>,
  val context: EvaluationContext,
)

/** Implementation of an XPath function whose arguments are all evaluated before the call. */
internal typealias EagerXPathFunction = EagerCall.() -> XPathValue

/** An eagerly evaluated XPath function paired with its accepted argument-count [arity] range. */
internal class EagerFunctionSpec(val arity: IntRange, val body: EagerXPathFunction)

/** Collects the functions of one family, rejecting names defined twice. */
internal class XPathFunctionTableBuilder {
  private val functions = LinkedHashMap<String, EagerFunctionSpec>()

  /** Registers [body] with accepted argument count [arity] under every name in [names]. */
  fun define(
    vararg names: String,
    arity: IntRange = 0..Int.MAX_VALUE,
    body: EagerXPathFunction,
  ) {
    val spec = EagerFunctionSpec(arity, body)
    for (name in names) {
      require(name !in functions) { "XPath function '$name()' is defined twice" }
      functions[name] = spec
    }
  }

  fun build(): Map<String, EagerFunctionSpec> = functions.toMap()
}

/** Builds a name-to-specification table for one family of XPath functions. */
internal fun xpathFunctionTable(
  build: XPathFunctionTableBuilder.() -> Unit
): Map<String, EagerFunctionSpec> = XPathFunctionTableBuilder().apply(build).build()

/** Merges per-family tables, rejecting a name that two families both define. */
internal fun mergeFunctionTables(
  vararg tables: Map<String, EagerFunctionSpec>
): Map<String, EagerFunctionSpec> {
  val merged = LinkedHashMap<String, EagerFunctionSpec>()
  for (table in tables) {
    for ((name, spec) in table) {
      require(name !in merged) { "XPath function '$name()' is defined by two families" }
      merged[name] = spec
    }
  }
  return merged
}

/**
 * Throws [XPathEvaluationException] unless [name] was called with a number of [args] in [range].
 */
internal fun checkEagerArgCount(name: String, args: List<XPathValue>, range: IntRange) {
  if (args.size !in range) {
    throw XPathEvaluationException("Function '$name' expects $range arguments, got ${args.size}")
  }
}

/** Formats an [IntRange] arity for diagnostic messages. */
internal fun formatArityRange(range: IntRange): String =
  when {
    range.last == Int.MAX_VALUE -> "at least ${range.first}"
    range.first == range.last -> "${range.first}"
    else -> "${range.first}..${range.last}"
  }
