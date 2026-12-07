/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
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

import openforis.collectone.v1.forms.ControlDef
import openforis.collectone.v1.forms.ItemsetDef
import openforis.collectone.v1.forms.ViewComponent
import org.openforis.collectone.core.forms.xpath.EvaluationContext
import org.openforis.collectone.core.forms.xpath.SecondaryInstanceItems
import org.openforis.collectone.core.forms.xpath.model.XPathValue

/** ODK functions that look values up in secondary instances and translations. */
internal object LookupFunctions {

  val table: Map<String, EagerXPathFunction> = xpathFunctionTable {
    define("pulldata") {
      checkEagerArgCount(name, args, 4..4)
      val instanceId = args[0].toXPathString()
      val returnField = args[1].toXPathString()
      val keyField = args[2].toXPathString()
      val keyVal = args[3].toXPathString()
      evaluatePullData(instanceId, returnField, keyField, keyVal, context)
    }
    define("jr:itext") {
      checkEagerArgCount(name, args, 1..1)
      val textId = args[0].toXPathString()
      XPathValue.Str(resolveItext(textId, context))
    }
    define("jr:choice-name") {
      checkEagerArgCount(name, args, 2..2)
      evaluateChoiceName(args[0], args[1], context)
    }
  }

  private fun evaluatePullData(
    instanceId: String,
    returnField: String,
    keyField: String,
    keyVal: String,
    context: EvaluationContext,
  ): XPathValue {
    // 1. Try O(1) indexed equality pushdown on SecondaryInstanceProvider
    val pushdownRows =
      context.secondaryInstanceProvider.lookupByEquality(instanceId, keyField, keyVal)
    if (pushdownRows != null) {
      val firstRow = pushdownRows.firstOrNull() ?: return XPathValue.Str("")
      val cell = firstRow[returnField] ?: return XPathValue.Str("")
      return XPathValue.fromTypedValue(cell)
    }

    // 2. Fallback: traverse virtual XPathNode tree
    val root =
      context.secondaryInstanceProvider.resolveRoot(instanceId) ?: return XPathValue.Str("")
    for (item in SecondaryInstanceItems.defaultItems(root)) {
      if (SecondaryInstanceItems.childText(item, keyField) == keyVal) {
        val retChild = item.children(returnField).firstOrNull()
        return retChild?.extractValue() ?: XPathValue.Str("")
      }
    }
    return XPathValue.Str("")
  }

  private fun resolveItext(textId: String, context: EvaluationContext): String {
    val catalog = context.translations ?: return textId
    val languages = catalog.languages
    if (languages.isEmpty()) return textId

    val activeLang =
      languages.find { it.language.equals(context.activeLanguage, ignoreCase = true) }
        ?: languages.find { it.is_default }
        ?: languages.first()

    return activeLang.strings[textId]?.value_ ?: ""
  }

  private fun evaluateChoiceName(
    arg0: XPathValue,
    arg1: XPathValue,
    context: EvaluationContext,
  ): XPathValue {
    // Supports both JavaRosa/XForms signature: jr:choice-name(choice_val, 'field_path')
    // and ProtoForms doc signature: jr:choice-name(node_target, choice_val)
    val controls = collectControls(context.formDef?.view?.components.orEmpty())
    val (choiceVal, fieldPath) = resolveChoiceNameArgs(arg0, arg1, controls)
    val targetFieldName = fieldPath.substringAfterLast('/')
    val matchingControl = controls.find {
      it.field_ref == fieldPath || it.field_ref.substringAfterLast('/') == targetFieldName
    }
    val resolved = matchingControl?.let { control ->
      resolveStaticChoiceLabel(control, choiceVal, context)
        ?: control.itemset?.let { resolveItemsetChoiceLabel(it, choiceVal, context) }
    }
    return XPathValue.Str(resolved ?: choiceVal)
  }

  private fun collectControls(components: List<ViewComponent>): List<ControlDef> = buildList {
    fun visit(items: List<ViewComponent>) {
      for (comp in items) {
        comp.control?.let { add(it) }
        comp.group?.let { visit(it.components) }
        comp.repeat?.let { visit(it.components) }
      }
    }
    visit(components)
  }

  private fun resolveChoiceNameArgs(
    arg0: XPathValue,
    arg1: XPathValue,
    controls: List<ControlDef>,
  ): Pair<String, String> {
    val s1 = arg1.toXPathString().trim()
    if (arg0 is XPathValue.NodeSet && arg0.nodes.isNotEmpty()) {
      return if (isPathLike(s1)) {
        arg0.toXPathString().trim() to s1
      } else {
        s1 to arg0.nodes.first().name
      }
    }
    val s0 = arg0.toXPathString().trim()
    return when {
      isPathLike(s1) -> s0 to s1
      isPathLike(s0) -> s1 to s0
      controls.any { matchesControlRef(it, s1) } && controls.none { matchesControlRef(it, s0) } ->
        s0 to s1
      else -> s1 to s0
    }
  }

  private fun isPathLike(value: String): Boolean =
    value.startsWith("/") || value.startsWith(".") || value.contains("/")

  private fun matchesControlRef(control: ControlDef, candidate: String): Boolean =
    control.field_ref == candidate || control.field_ref.substringAfterLast('/') == candidate

  private fun resolveStaticChoiceLabel(
    control: ControlDef,
    choiceVal: String,
    context: EvaluationContext,
  ): String? {
    val label = control.choices.find { it.value_ == choiceVal }?.label ?: return null
    val itextVal =
      if (label.text_id.isNotEmpty()) {
        resolveItext(label.text_id, context).takeIf { it.isNotEmpty() }
      } else {
        null
      }
    return itextVal ?: label.text.takeIf { it.isNotEmpty() }
  }

  private fun resolveItemsetChoiceLabel(
    itemset: ItemsetDef,
    choiceVal: String,
    context: EvaluationContext,
  ): String? {
    if (itemset.instance_id.isEmpty() || choiceVal.isEmpty()) return null
    val valCol = itemset.value_ref.ifEmpty { "name" }
    val rawLabelRef = itemset.label_ref.ifEmpty { "label" }
    val labelCol = SecondaryInstanceItems.unwrapItextCall(rawLabelRef) ?: rawLabelRef
    val rawLabelVal = lookupItemsetLabelValue(itemset, valCol, labelCol, choiceVal, context)
    if (rawLabelVal.isNullOrEmpty()) return null
    return resolveItext(rawLabelVal, context).ifEmpty { rawLabelVal }
  }

  private fun lookupItemsetLabelValue(
    itemset: ItemsetDef,
    valCol: String,
    labelCol: String,
    choiceVal: String,
    context: EvaluationContext,
  ): String? {
    val pushdownRows =
      context.secondaryInstanceProvider.lookupByEquality(itemset.instance_id, valCol, choiceVal)
    if (pushdownRows != null) {
      return pushdownRows.firstOrNull()?.get(labelCol)?.let {
        XPathValue.fromTypedValue(it).toXPathString()
      }
    }
    val root = context.secondaryInstanceProvider.resolveRoot(itemset.instance_id) ?: return null
    val allItems =
      SecondaryInstanceItems.resolveItems(
        root = root,
        nodesetPath = itemset.nodeset_path,
        fallbackToDefaultItems = false,
      )
    val matchNode = allItems.find { SecondaryInstanceItems.childText(it, valCol) == choiceVal }
    return matchNode?.let { SecondaryInstanceItems.childText(it, labelCol) }
  }
}
