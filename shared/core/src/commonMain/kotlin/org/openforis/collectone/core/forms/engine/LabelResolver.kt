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
package org.openforis.collectone.core.forms.engine

import org.openforis.collectone.core.forms.model.ResolvedLabel
import org.openforis.collectone.core.forms.xpath.EvaluationContext
import org.openforis.collectone.proto.forms.LabelDef

/** Resolves [LabelDef]s into display text, interpolating their `<output>` values. */
internal class LabelResolver(private val compiled: CompiledForm) {

  /** Resolves [labelDef] at [evalContext], or returns null when it has nothing to show. */
  fun resolve(labelDef: LabelDef?, evalContext: EvaluationContext): ResolvedLabel? {
    if (labelDef == null) return null
    if (labelDef.text.isEmpty() && labelDef.outputs.isEmpty()) return null
    return ResolvedLabel(text = interpolateOutputs(labelDef.text, labelDef, evalContext))
  }

  private fun interpolateOutputs(
    template: String,
    labelDef: LabelDef,
    evalContext: EvaluationContext,
  ): String {
    var result = template
    for ((idx, fragment) in labelDef.outputs.withIndex()) {
      val expr = compiled.compileExpression(fragment.value_expression) ?: continue
      val evaluatedStr = expr.evaluateString(evalContext)
      val pid = fragment.placeholder_id
      if (pid.isNotEmpty()) {
        result = result.replace("\${$pid}", evaluatedStr).replace("{$pid}", evaluatedStr)
        if (pid.startsWith("{") || pid.startsWith("$")) {
          result = result.replace(pid, evaluatedStr)
        }
      }
      result = result.replace("{$idx}", evaluatedStr)
    }
    return result
  }
}
