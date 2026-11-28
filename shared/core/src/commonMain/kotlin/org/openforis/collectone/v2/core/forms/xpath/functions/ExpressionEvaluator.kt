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
package org.openforis.collectone.v2.core.forms.xpath.functions

import org.openforis.collectone.v2.core.forms.xpath.EvaluationContext
import org.openforis.collectone.v2.core.forms.xpath.ast.XPathExpr
import org.openforis.collectone.v2.core.forms.xpath.model.XPathValue

/**
 * Evaluates an XPath expression in a context. The functions that decide which of their arguments to
 * evaluate (`if()`, `coalesce()`, `once()`, `indexed-repeat()`) receive their arguments unevaluated
 * and evaluate them through this, so the function registry needs no evaluator of its own.
 */
internal fun interface ExpressionEvaluator {
  fun evaluate(expr: XPathExpr, context: EvaluationContext): XPathValue
}
