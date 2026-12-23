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

import org.openforis.collectone.core.forms.xpath.ast.LocationStep
import org.openforis.collectone.core.forms.xpath.ast.XPathExpr
import org.openforis.collectone.core.forms.xpath.functions.XPathFunctionRegistry

/** Static function-call issue found when validating a compiled XPath expression AST. */
public sealed interface XPathFunctionIssue {
  /** Called function name. */
  public val name: String

  /** Number of arguments passed at the call site. */
  public val argCount: Int

  /** Function name is not registered in the XPath 1.0 / ODK XForms library. */
  public data class UnknownFunction(override val name: String, override val argCount: Int) :
    XPathFunctionIssue

  /** Function is registered, but [argCount] does not satisfy [expected]. */
  public data class InvalidArity(
    override val name: String,
    override val argCount: Int,
    val expected: String,
  ) : XPathFunctionIssue
}

/**
 * Compile-time validator checking that every function call in an [XPathExpr] AST targets a known
 * XPath 1.0 / ODK XForms function with a valid argument count.
 *
 * Kept opt-in (separate from [XPathEngine.compile]) so imported forms using custom or unknown
 * extension functions still parse and defer unknown-function failures to runtime evaluation.
 */
public object XPathFunctionValidator {

  /** Returns all unknown-function and invalid-arity issues in [expression], in traversal order. */
  public fun validate(expression: CompiledXPathExpression): List<XPathFunctionIssue> =
    validate(expression.ast)

  /** Returns all unknown-function and invalid-arity issues in [expr], in traversal order. */
  public fun validate(expr: XPathExpr): List<XPathFunctionIssue> {
    val issues = mutableListOf<XPathFunctionIssue>()
    visit(expr, issues)
    return issues
  }

  private fun visit(expr: XPathExpr, issues: MutableList<XPathFunctionIssue>) {
    when (expr) {
      is XPathExpr.LiteralNumber,
      is XPathExpr.LiteralString,
      is XPathExpr.VariableReferenceExpr -> Unit
      is XPathExpr.UnaryMinusExpr -> visit(expr.operand, issues)
      is XPathExpr.BinaryExpr -> {
        visit(expr.left, issues)
        visit(expr.right, issues)
      }
      is XPathExpr.FunctionCallExpr -> {
        XPathFunctionRegistry.validateCall(expr.name, expr.args.size)?.let(issues::add)
        expr.args.forEach { visit(it, issues) }
      }
      is XPathExpr.LocationPathExpr -> visitSteps(expr.steps, issues)
      is XPathExpr.FilterPathExpr -> {
        visit(expr.base, issues)
        expr.predicates.forEach { visit(it, issues) }
        visitSteps(expr.trailingSteps, issues)
      }
    }
  }

  private fun visitSteps(steps: List<LocationStep>, issues: MutableList<XPathFunctionIssue>) {
    for (step in steps) {
      step.predicates.forEach { visit(it, issues) }
    }
  }
}
