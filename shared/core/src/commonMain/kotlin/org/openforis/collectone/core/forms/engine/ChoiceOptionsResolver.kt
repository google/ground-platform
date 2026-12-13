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

import kotlin.math.roundToLong
import kotlin.random.Random
import org.openforis.collectone.core.forms.model.ResolvedChoiceOption
import org.openforis.collectone.core.forms.model.ResolvedLabel
import org.openforis.collectone.core.forms.xpath.EvaluationContext
import org.openforis.collectone.core.forms.xpath.SecondaryInstanceItems
import org.openforis.collectone.core.forms.xpath.model.XPathNode
import org.openforis.collectone.core.forms.xpath.model.XPathValue
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ItemsetDef

/**
 * Lists the choices of a select control: its static `<item>`s, or the rows of an `itemset` over a
 * secondary instance, filtered by the nodeset predicate and optionally shuffled
 * (`randomize="true()"`).
 */
internal class ChoiceOptionsResolver(
  private val pass: EvaluationPass,
  private val labels: LabelResolver,
) {

  private val compiled = pass.compiled
  private val activeLanguage = pass.activeLanguage
  private val environment = pass.environment

  /** Resolves the options of [control], evaluating itemset expressions at [controlContext]. */
  fun resolve(control: ControlDef, controlContext: EvaluationContext): List<ResolvedChoiceOption> {
    val itemset = control.itemset
    if (itemset != null && itemset.instance_id.isNotEmpty()) {
      return evaluateItemsetOptions(
        itemset = itemset,
        controlContext = controlContext,
      )
    }

    // Static choices from ControlDef.choices
    return control.choices.map { item ->
      val label = labels.resolve(item.label, controlContext) ?: ResolvedLabel(text = item.value_)
      val parentVal =
        item.parent_value.ifEmpty {
          item.properties["parent_value"] ?: item.properties["parent"] ?: ""
        }
      ResolvedChoiceOption(
        value = item.value_,
        label = label,
        properties = item.properties,
        parentValue = parentVal,
      )
    }
  }

  private fun evaluateItemsetOptions(
    itemset: ItemsetDef,
    controlContext: EvaluationContext,
  ): List<ResolvedChoiceOption> {
    val instanceRoot =
      controlContext.secondaryInstanceProvider.resolveRoot(itemset.instance_id)
        ?: return emptyList()
    val allItems =
      SecondaryInstanceItems.resolveItems(
        root = instanceRoot,
        nodesetPath = itemset.nodeset_path,
        fallbackToDefaultItems = true,
      )
    val filteredItems = filterItemsetNodes(allItems, itemset.nodeset_filter, controlContext)
    val options = filteredItems.map { toChoiceOption(it, itemset, controlContext) }
    if (!itemset.randomize || options.size <= 1) {
      return options
    }
    val seed = resolveRandomSeed(itemset.random_seed_expression, controlContext)
    return shuffleOptionsDeterministically(options, seed)
  }

  private fun filterItemsetNodes(
    allItems: List<XPathNode>,
    filterExpression: String,
    controlContext: EvaluationContext,
  ): List<XPathNode> {
    val filterExpr = compiled.compileExpression(filterExpression) ?: return allItems
    val total = allItems.size
    return allItems.filterIndexed { idx, candidateNode ->
      val itemEvalCtx =
        controlContext.copy(
          contextNode = candidateNode,
          currentQuestionNode = controlContext.contextNode,
          contextPosition = idx + 1,
          contextSize = total,
        )
      filterExpr.evaluateBoolean(itemEvalCtx)
    }
  }

  private fun toChoiceOption(
    itemNode: XPathNode,
    itemset: ItemsetDef,
    controlContext: EvaluationContext,
  ): ResolvedChoiceOption {
    val valStr =
      if (itemset.value_ref.isNotEmpty()) {
        SecondaryInstanceItems.childText(itemNode, itemset.value_ref).orEmpty()
      } else {
        itemNode.extractValue().toXPathString()
      }
    val rawLabelRef = resolveItemLabelRef(itemNode, itemset.label_ref, valStr, controlContext)
    return ResolvedChoiceOption(
      value = valStr,
      label = resolveLocalizedLabel(rawLabelRef),
      properties = extractItemProperties(itemNode),
    )
  }

  private fun resolveItemLabelRef(
    itemNode: XPathNode,
    labelRef: String,
    fallbackValue: String,
    controlContext: EvaluationContext,
  ): String {
    if (labelRef.isEmpty()) return fallbackValue
    val itextArg = SecondaryInstanceItems.unwrapItextCall(labelRef)
    return if (itextArg != null) {
      // ODK XForms spec, "Itemsets": in `<label ref="jr:itext(itextId)"/>` the argument is
      // evaluated relative to each item and yields an itext id (pyxform emits this for media
      // choices). Resolve only the argument here so the translation lookup below keeps the
      // entry's media (e.g. choice images); evaluating the whole call would return the
      // already-resolved text and drop them.
      val argExpr = compiled.compileExpression(itextArg)
      val itemCtx = controlContext.withContextNode(itemNode)
      argExpr?.evaluateString(itemCtx)?.takeIf { it.isNotEmpty() } ?: fallbackValue
    } else {
      SecondaryInstanceItems.childText(itemNode, labelRef) ?: fallbackValue
    }
  }

  private fun resolveLocalizedLabel(rawLabelRef: String): ResolvedLabel {
    val localizedEntry =
      lookupLocalizedString(compiled.formDef.model?.translations, activeLanguage, rawLabelRef)
        ?: return ResolvedLabel(text = rawLabelRef)
    return ResolvedLabel(
      text = localizedEntry.value_.ifEmpty { rawLabelRef },
      shortText = localizedEntry.short_value.takeIf { it.isNotEmpty() },
      guidanceText = localizedEntry.guidance_value.takeIf { it.isNotEmpty() },
      media = localizedEntry.media,
    )
  }

  private fun extractItemProperties(itemNode: XPathNode): Map<String, String> =
    if (itemNode is XPathNode.SecondaryInstanceNode) {
      itemNode.rowAttributes.mapValues { (_, tv) -> XPathValue.fromTypedValue(tv).toXPathString() }
    } else {
      emptyMap()
    }

  private fun resolveRandomSeed(seedExpression: String, controlContext: EvaluationContext): Long? {
    val seedExpr = compiled.compileExpression(seedExpression) ?: return environment.randomSeed
    val num = seedExpr.evaluateNumber(controlContext)
    return if (!num.isNaN()) num.roundToLong()
    else seedExpr.evaluateString(controlContext).hashCode().toLong()
  }

  private fun shuffleOptionsDeterministically(
    options: List<ResolvedChoiceOption>,
    seed: Long?,
  ): List<ResolvedChoiceOption> {
    val list = options.toMutableList()
    val rng = if (seed != null) Random(seed) else Random.Default
    for (i in list.lastIndex downTo 1) {
      val j = rng.nextInt(i + 1)
      val tmp = list[i]
      list[i] = list[j]
      list[j] = tmp
    }
    return list
  }
}
