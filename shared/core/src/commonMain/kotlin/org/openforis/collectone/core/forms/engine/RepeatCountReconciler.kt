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

import kotlin.math.roundToInt
import org.openforis.collectone.core.forms.model.NodePath
import org.openforis.collectone.core.forms.xpath.CompiledXPathExpression
import org.openforis.collectone.core.forms.xpath.model.XPathNode
import org.openforis.collectone.proto.forms.RecordInstance
import org.openforis.collectone.proto.forms.RecordMetadata
import org.openforis.collectone.proto.forms.RecordNode

/** The record after [RepeatCountReconciler] ran, plus each repeat's evaluated `jr:count`. */
internal data class RepeatReconciliationResult(
  val updatedRawNode: RecordNode,
  val updatedMetadata: RecordMetadata,
  /** Target instance count keyed by the repeat's canonical path. */
  val evaluatedCounts: Map<String, Int>,
)

/** The most instances a count-controlled repeat (`jr:count`) is grown to. */
internal const val MAX_REPEAT_COUNT = 1_000

/**
 * Keeps count-controlled repeats (`jr:count`, [org.openforis.collectone.proto.forms.RepeatDef]
 * `count_expression`) at their evaluated size: appends default instances, firing their
 * `odk-new-repeat` actions, or truncates surplus ones.
 */
internal class RepeatCountReconciler(private val pass: EvaluationPass) {

  private val actionExecutor = ActionExecutor(pass)

  /**
   * Evaluates every repeat's count against [prunedNode] (the record without non-relevant values)
   * and resizes the matching repeats in [rawNode].
   */
  fun reconcile(
    rawNode: RecordNode,
    prunedNode: RecordNode,
    metadata: RecordMetadata,
    baseRecord: RecordInstance,
  ): RepeatReconciliationResult {
    val compiled = pass.compiled
    var currentRaw = rawNode
    var currentMeta = metadata
    val evaluatedCounts = mutableMapOf<String, Int>()

    for ((relRepeatPath, repeatDef) in compiled.repeatDefsByRelativePath) {
      val countExpr = compiled.compileExpression(repeatDef.count_expression) ?: continue
      // Expand parent paths if this repeat is nested inside another repeat.
      val relRepeatNodePath = NodePath(relRepeatPath)
      val parentRelPath = relRepeatNodePath.parent?.value.orEmpty()
      val repeatName = relRepeatNodePath.leafName
      val parentCanonicalPaths =
        expandConcretePathsForRelativePath(
          rootNode = currentRaw,
          rootName = compiled.rootName,
          relativePath = parentRelPath,
        )

      for (parentCanonical in parentCanonicalPaths) {
        val repeatCanonicalPath = NodePath(parentCanonical).child(repeatName).value
        val targetCount =
          evaluateTargetCount(
            countExpr = countExpr,
            repeatName = repeatName,
            parentCanonical = parentCanonical,
            prunedNode = prunedNode,
            metadata = currentMeta,
            baseRecord = baseRecord,
          )
        evaluatedCounts[repeatCanonicalPath] = targetCount

        val resized =
          resizeRepeat(
            rawNode = currentRaw,
            metadata = currentMeta,
            repeatCanonicalPath = repeatCanonicalPath,
            relRepeatPath = relRepeatPath,
            targetCount = targetCount,
          )
        currentRaw = resized.node
        currentMeta = resized.metadata ?: currentMeta
      }
    }

    return RepeatReconciliationResult(currentRaw, currentMeta, evaluatedCounts)
  }

  private fun evaluateTargetCount(
    countExpr: CompiledXPathExpression,
    repeatName: String,
    parentCanonical: String,
    prunedNode: RecordNode,
    metadata: RecordMetadata,
    baseRecord: RecordInstance,
  ): Int {
    val tempRecord = baseRecord.copy(metadata = metadata, data_ = prunedNode)
    val parentCtx = pass.evaluationContext(tempRecord, parentCanonical)
    val parentNode = parentCtx.contextNode
    val repeatContextNode =
      XPathNode.SecondaryInstanceNode(
        name = repeatName,
        parent = parentNode,
        childrenProvider = { _, nameFilter ->
          if (nameFilter == null) parentNode.children() else parentNode.children(nameFilter)
        },
      )
    val evalCtx =
      parentCtx.copy(contextNode = repeatContextNode, currentQuestionNode = repeatContextNode)
    val countDouble = countExpr.evaluateNumber(evalCtx)
    // Capped: a form whose count is huge would otherwise run the device out of memory.
    return if (countDouble.isNaN()) 0 else countDouble.roundToInt().coerceIn(0, MAX_REPEAT_COUNT)
  }

  private fun resizeRepeat(
    rawNode: RecordNode,
    metadata: RecordMetadata,
    repeatCanonicalPath: String,
    relRepeatPath: String,
    targetCount: Int,
  ): RecordUpdate {
    val existing =
      RecordMutator.getRepeatInstances(
        rootNode = rawNode,
        rootAliases = pass.compiled.rootAliases,
        repeatCanonicalPath = repeatCanonicalPath,
      )
    return when {
      existing.size < targetCount ->
        appendRepeatInstances(
          pass = pass,
          rawNode = rawNode,
          metadata = metadata,
          repeatCanonicalPath = repeatCanonicalPath,
          relRepeatPath = relRepeatPath,
          count = targetCount - existing.size,
          existingInstances = existing,
          actionExecutor = actionExecutor,
        )
      existing.size > targetCount ->
        RecordUpdate(
          node =
            RecordMutator.setRepeatInstances(
              rootNode = rawNode,
              rootAliases = pass.compiled.rootAliases,
              repeatCanonicalPath = repeatCanonicalPath,
              instances = existing.take(targetCount),
            ),
          metadata = metadata,
        )
      else -> RecordUpdate(rawNode, metadata)
    }
  }
}

/**
 * Appends [count] default instances to the repeat at [repeatCanonicalPath] (schema path
 * [relRepeatPath]) and fires its `EVENT_REPEAT_INSERT` (`odk-new-repeat`) actions for each newly
 * added 1-based instance.
 */
internal fun appendRepeatInstances(
  pass: EvaluationPass,
  rawNode: RecordNode,
  metadata: RecordMetadata?,
  repeatCanonicalPath: String,
  relRepeatPath: String,
  count: Int = 1,
  existingInstances: List<RecordNode> =
    RecordMutator.getRepeatInstances(
      rootNode = rawNode,
      rootAliases = pass.compiled.rootAliases,
      repeatCanonicalPath = repeatCanonicalPath,
    ),
  actionExecutor: ActionExecutor = ActionExecutor(pass),
): RecordUpdate {
  if (count <= 0) return RecordUpdate(rawNode, metadata)
  val compiled = pass.compiled
  val repeatSchema = compiled.schemaByRelativePath[relRepeatPath]
  val startIndex = existingInstances.size + 1
  val endIndex = existingInstances.size + count
  val updatedInstances =
    buildList(endIndex) {
      addAll(existingInstances)
      repeat(count) { add(RecordTemplates.buildDefaultRepeatItemNode(repeatSchema)) }
    }
  var currentRaw =
    RecordMutator.setRepeatInstances(
      rootNode = rawNode,
      rootAliases = compiled.rootAliases,
      repeatCanonicalPath = repeatCanonicalPath,
      instances = updatedInstances,
    )
  var currentMeta = metadata
  val repeatActions = compiled.repeatInsertActionsByRepeatPath[relRepeatPath].orEmpty()
  if (repeatActions.isNotEmpty()) {
    for (newIdx in startIndex..endIndex) {
      val afterActions =
        actionExecutor.execute(
          actions = repeatActions,
          rawNode = currentRaw,
          metadata = currentMeta,
          contextCanonicalPath = NodePath(repeatCanonicalPath).indexed(newIdx).value,
        )
      currentRaw = afterActions.node
      currentMeta = afterActions.metadata ?: currentMeta
    }
  }
  return RecordUpdate(currentRaw, currentMeta)
}
