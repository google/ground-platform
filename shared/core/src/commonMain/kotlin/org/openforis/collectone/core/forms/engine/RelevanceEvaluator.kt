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

import org.openforis.collectone.core.forms.model.NodePath
import org.openforis.collectone.proto.forms.RecordInstance
import org.openforis.collectone.proto.forms.RecordMetadata
import org.openforis.collectone.proto.forms.RecordNode

/**
 * Evaluates `relevant` expressions top-down, so a node is relevant only when its parent is (XForms
 * 1.0 section 6.1.4: relevance is inherited).
 */
internal class RelevanceEvaluator(private val pass: EvaluationPass) {

  /**
   * Returns the relevance of every schema node, keyed by canonical path, evaluating expressions
   * against [currentPrunedNode] (the record without values that were non-relevant on the previous
   * convergence pass).
   */
  fun evaluate(
    currentPrunedNode: RecordNode,
    metadata: RecordMetadata,
    baseRecord: RecordInstance,
  ): LinkedHashMap<String, Boolean> {
    val compiled = pass.compiled
    val relevancyMap = linkedMapOf<String, Boolean>()
    val rootCanonicalPath = NodePath.of(compiled.rootName)
    relevancyMap[rootCanonicalPath.value] = true

    val tempRecord = baseRecord.copy(metadata = metadata, data_ = currentPrunedNode)
    val baseEvalCtx = pass.evaluationContext(tempRecord)

    // Collect all relative paths from schema and bindings, ordered top-down by segment depth
    val allRelativePaths =
      (compiled.schemaByRelativePath.keys + compiled.bindingsByRelativePath.keys)
        .filter { it.isNotEmpty() }
        .distinct()
        .sortedBy { NodePath(it).depth }

    for (relPath in allRelativePaths) {
      val canonicalPath = pass.canonicalPath(relPath)
      val parentCanonical =
        RecordPaths.parentCanonicalPath(NodePath(canonicalPath), rootCanonicalPath).value
      val relExpr = compiled.bindingsByRelativePath[relPath]?.relevantExpr
      relevancyMap[canonicalPath] =
        (relevancyMap[parentCanonical] ?: true) &&
          (relExpr == null ||
            relExpr.evaluateBoolean(positionContextAtPath(baseEvalCtx, canonicalPath)))
    }

    return relevancyMap
  }
}
