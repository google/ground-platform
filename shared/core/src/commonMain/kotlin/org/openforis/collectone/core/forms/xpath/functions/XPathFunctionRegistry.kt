/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.core.forms.xpath.functions

import org.openforis.collectone.core.forms.xpath.EvaluationContext
import org.openforis.collectone.core.forms.xpath.XPathEvaluationException
import org.openforis.collectone.core.forms.xpath.XPathFunctionIssue
import org.openforis.collectone.core.forms.xpath.ast.XPathExpr
import org.openforis.collectone.core.forms.xpath.model.XPathValue

/** Registry and implementation of all standard XPath 1.0 and XForms functions. */
internal object XPathFunctionRegistry {

  private val lazyArityRanges: Map<String, IntRange> =
    mapOf("if" to 3..3, "once" to 1..1, "coalesce" to 1..Int.MAX_VALUE)

  /** Eagerly evaluated functions by name, merged from the per-family tables. */
  private val eagerFunctions: Map<String, EagerFunctionSpec> =
    mergeFunctionTables(
      StringFunctions.table,
      CryptoFunctions.table,
      LookupFunctions.table,
      BooleanFunctions.table,
      NumericFunctions.table,
      NodeSetFunctions.table,
      DateTimeFunctions.table,
      SelectFunctions.table,
      GeoFunctions.table,
    )

  /** All registered function names (both lazy control-flow and eager family functions). */
  val registeredFunctionNames: Set<String> = eagerFunctions.keys + lazyArityRanges.keys

  /** Validates a function call's [name] and [argCount] without evaluating arguments. */
  fun validateCall(name: String, argCount: Int): XPathFunctionIssue? {
    val expectedRange = lazyArityRanges[name] ?: eagerFunctions[name]?.arity
    return when {
      expectedRange == null -> XPathFunctionIssue.UnknownFunction(name, argCount)
      argCount !in expectedRange ->
        XPathFunctionIssue.InvalidArity(name, argCount, formatArityRange(expectedRange))
      else -> null
    }
  }

  /** Evaluates a function call expression [name] with raw AST [args] in [context]. */
  fun invoke(
    name: String,
    args: List<XPathExpr>,
    context: EvaluationContext,
    evaluator: ExpressionEvaluator,
  ): XPathValue =
    when (name) {
      "if" -> evaluateIf(args, context, evaluator)
      "once" -> evaluateOnce(args, context, evaluator)
      "coalesce" -> evaluateCoalesce(args, context, evaluator)
      else -> {
        val evaluatedArgs = args.map { evaluator.evaluate(it, context) }
        invokeEager(name, evaluatedArgs, context)
      }
    }

  private fun evaluateIf(
    args: List<XPathExpr>,
    context: EvaluationContext,
    evaluator: ExpressionEvaluator,
  ): XPathValue {
    checkArgCount("if", args, 3..3)
    val cond = evaluator.evaluate(args[0], context).toBoolean()
    return if (cond) evaluator.evaluate(args[1], context) else evaluator.evaluate(args[2], context)
  }

  private fun evaluateOnce(
    args: List<XPathExpr>,
    context: EvaluationContext,
    evaluator: ExpressionEvaluator,
  ): XPathValue {
    checkArgCount("once", args, 1..1)
    val currentVal = context.contextNode.extractValue()
    return if (!currentVal.isEmptyValue()) currentVal else evaluator.evaluate(args[0], context)
  }

  private fun evaluateCoalesce(
    args: List<XPathExpr>,
    context: EvaluationContext,
    evaluator: ExpressionEvaluator,
  ): XPathValue {
    // ODK XForms §6.1 specifies 2 args; extended to 1+ args evaluated lazily left-to-right.
    checkArgCount("coalesce", args, 1..Int.MAX_VALUE)
    for (arg in args) {
      val v = evaluator.evaluate(arg, context)
      if (!v.isEmptyValue()) return v
    }
    return XPathValue.Str("")
  }

  private fun invokeEager(
    name: String,
    args: List<XPathValue>,
    context: EvaluationContext,
  ): XPathValue {
    val spec =
      eagerFunctions[name] ?: throw XPathEvaluationException("Unknown XPath function '$name()'")
    checkEagerArgCount(name, args, spec.arity)
    return spec.body.invoke(EagerCall(name, args, context))
  }

  private fun checkArgCount(name: String, args: List<XPathExpr>, range: IntRange) {
    if (args.size !in range) {
      throw XPathEvaluationException("Function '$name' expects $range arguments, got ${args.size}")
    }
  }
}
