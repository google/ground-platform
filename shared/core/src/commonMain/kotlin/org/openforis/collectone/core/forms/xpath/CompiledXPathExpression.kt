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

import org.openforis.collectone.core.forms.xpath.ast.DependencyAnalyzer
import org.openforis.collectone.core.forms.xpath.ast.XPathDependency
import org.openforis.collectone.core.forms.xpath.ast.XPathExpr
import org.openforis.collectone.core.forms.xpath.eval.XPathEvaluator
import org.openforis.collectone.core.forms.xpath.model.XPathValue
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.TypedValue

/**
 * A compiled, immutable XPath expression ready for repeated evaluation across form instances and
 * reactive recalculation cycles.
 */
public class CompiledXPathExpression
internal constructor(public val source: String, public val ast: XPathExpr) {
  private val evaluator = XPathEvaluator()

  /**
   * Static set of field, secondary instance, and repeat context dependencies referenced by this
   * expression. Used by reactive form DAGs to schedule recalculations on field edits.
   */
  public val dependencies: Set<XPathDependency> by lazy {
    DependencyAnalyzer.extractDependencies(ast)
  }

  /**
   * Checks every function call in [ast] against the registered XPath 1.0 / ODK XForms function
   * names and arity rules.
   */
  public fun validateFunctions(): List<XPathFunctionIssue> = XPathFunctionValidator.validate(ast)

  /** Evaluates this expression against [context] and returns the raw [XPathValue] ADT result. */
  public fun evaluate(context: EvaluationContext): XPathValue = evaluator.evaluate(ast, context)

  /**
   * Evaluates this expression and coerces the result to a boolean (`relevant`, `constraint`,
   * `required`).
   */
  public fun evaluateBoolean(context: EvaluationContext): Boolean = evaluate(context).toBoolean()

  /**
   * Evaluates this expression and coerces the result to a double-precision number (`repeat_count`).
   */
  public fun evaluateNumber(context: EvaluationContext): Double = evaluate(context).toNumber()

  /** Evaluates this expression and formats the result as a canonical XPath string (`output`). */
  public fun evaluateString(context: EvaluationContext): String = evaluate(context).toXPathString()

  /**
   * Evaluates this expression and converts the result into a strongly-typed protobuf [TypedValue]
   * suitable for writing to a field binding (`calculate_expression`).
   */
  public fun evaluateTypedValue(
    context: EvaluationContext,
    targetType: DataType? = null,
  ): TypedValue? = evaluate(context).toTypedValue(targetType)

  /**
   * Evaluates this expression and converts the result into a protobuf [FieldValue] (supporting both
   * scalar values and multi-select lists).
   */
  public fun evaluateFieldValue(
    context: EvaluationContext,
    targetType: DataType? = null,
  ): FieldValue? = evaluate(context).toFieldValue(targetType)

  override fun toString(): String = "CompiledXPathExpression($source)"
}
