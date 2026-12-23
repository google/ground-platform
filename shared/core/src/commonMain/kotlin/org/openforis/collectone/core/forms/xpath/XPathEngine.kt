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

import org.openforis.collectone.core.forms.xpath.ast.XPathParser
import org.openforis.collectone.core.forms.xpath.model.XPathValue
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.TypedValue

/**
 * Primary facade for compiling and evaluating XForms-compliant XPath expressions against ProtoForms
 * Protocol Buffer records (`openforis.collectone.v1.forms.RecordInstance` and
 * `openforis.collectone.v1.forms.FormDef`).
 */
public object XPathEngine {

  /**
   * Compiles an XPath expression string into an immutable [CompiledXPathExpression] AST with static
   * dependency metadata.
   *
   * @throws XPathSyntaxException if [expression] contains syntax errors.
   */
  public fun compile(expression: String): CompiledXPathExpression {
    val ast = XPathParser.parse(expression)
    return CompiledXPathExpression(expression, ast)
  }

  /** Evaluates [expression] against [context] and returns the rich [XPathValue] result. */
  public fun evaluate(expression: String, context: EvaluationContext): XPathValue =
    compile(expression).evaluate(context)

  /** Evaluates [expression] against [context] and coerces the result to a boolean. */
  public fun evaluateBoolean(expression: String, context: EvaluationContext): Boolean =
    compile(expression).evaluateBoolean(context)

  /** Evaluates [expression] against [context] and coerces the result to a number. */
  public fun evaluateNumber(expression: String, context: EvaluationContext): Double =
    compile(expression).evaluateNumber(context)

  /** Evaluates [expression] against [context] and formats the result as a string. */
  public fun evaluateString(expression: String, context: EvaluationContext): String =
    compile(expression).evaluateString(context)

  /**
   * Evaluates [expression] against [context] and converts the result into a protobuf [TypedValue]
   * matching [targetType].
   */
  public fun evaluateTypedValue(
    expression: String,
    context: EvaluationContext,
    targetType: DataType? = null,
  ): TypedValue? = compile(expression).evaluateTypedValue(context, targetType)

  /**
   * Evaluates [expression] against [context] and converts the result into a protobuf [FieldValue]
   * matching [targetType].
   */
  public fun evaluateFieldValue(
    expression: String,
    context: EvaluationContext,
    targetType: DataType? = null,
  ): FieldValue? = compile(expression).evaluateFieldValue(context, targetType)
}
