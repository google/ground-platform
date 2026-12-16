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
package org.openforis.collectone.core.forms.serialization.xforms

import org.openforis.collectone.core.forms.serialization.xml.XmlElement
import org.openforis.collectone.core.forms.serialization.xml.XmlParser
import org.openforis.collectone.core.forms.serialization.xml.XmlText
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.GroupDef
import org.openforis.collectone.proto.forms.IntentConfig
import org.openforis.collectone.proto.forms.ItemsetDef
import org.openforis.collectone.proto.forms.LabelDef
import org.openforis.collectone.proto.forms.RawXmlElement
import org.openforis.collectone.proto.forms.RepeatDef
import org.openforis.collectone.proto.forms.ViewComponent

/**
 * Builds the `<h:body>` of an XForms document from the view tree: groups, repeats, controls, their
 * labels, and itemsets.
 */
internal object XFormsBodyBuilder {
  internal fun buildBodyElement(
    formDef: FormDef,
    rootName: String,
    foreignNamespaces: XFormsModelBuilder.ForeignNamespaceDeclarations,
  ): XmlElement {
    val components = formDef.view?.components ?: emptyList()
    val bodyChildren = components.mapNotNull { comp ->
      buildComponentElement(comp, rootName, enclosingPath = "", foreignNamespaces)
    }
    return XmlElement(name = "h:body", children = bodyChildren)
  }

  private fun buildComponentElement(
    component: ViewComponent,
    rootName: String,
    enclosingPath: String,
    foreignNamespaces: XFormsModelBuilder.ForeignNamespaceDeclarations,
  ): XmlElement? =
    when {
      component.control != null ->
        buildControlElement(component.control, rootName, enclosingPath, foreignNamespaces)
      component.group != null ->
        buildGroupElement(component.group, rootName, enclosingPath, foreignNamespaces)
      component.repeat != null ->
        buildRepeatElement(component.repeat, rootName, enclosingPath, foreignNamespaces)
      component.raw_element != null -> buildRawElement(component.raw_element)
      else -> null
    }

  private fun buildRawElement(raw: RawXmlElement): XmlElement =
    if (raw.raw_xml.isNotBlank()) {
      XmlParser.parse(raw.raw_xml)
    } else {
      XmlElement(name = raw.tag_name.ifEmpty { "unknown" })
    }

  private fun buildGroupElement(
    group: GroupDef,
    rootName: String,
    enclosingPath: String,
    foreignNamespaces: XFormsModelBuilder.ForeignNamespaceDeclarations,
  ): XmlElement {
    val fullPath = resolveFullPath(group.field_ref, enclosingPath)
    val attrs = buildMap {
      if (fullPath.isNotEmpty()) put("ref", "/$rootName/$fullPath")
      if (group.appearance.isNotEmpty()) put("appearance", group.appearance)
      group.intent?.let { intent -> put("intent", formatIntentString(intent)) }
      for (attr in group.foreign_attributes) {
        put(foreignNamespaces.qualifiedName(attr), attr.value_)
      }
    }

    val nextEnclosing = if (fullPath.isNotEmpty()) fullPath else enclosingPath
    val children = buildList {
      group.label?.let { add(buildLabelElement("label", it)) }
      for (childComp in group.components) {
        buildComponentElement(childComp, rootName, nextEnclosing, foreignNamespaces)?.let {
          add(it)
        }
      }
    }

    return XmlElement(name = "group", attributes = attrs, children = children)
  }

  private fun buildRepeatElement(
    repeat: RepeatDef,
    rootName: String,
    enclosingPath: String,
    foreignNamespaces: XFormsModelBuilder.ForeignNamespaceDeclarations,
  ): XmlElement {
    val fullPath = resolveFullPath(repeat.field_ref, enclosingPath)
    val nodesetPath = "/$rootName/$fullPath"

    val repeatAttrs = buildMap {
      put("nodeset", nodesetPath)
      if (repeat.count_expression.isNotEmpty()) put("jr:count", repeat.count_expression)
      if (repeat.no_add_remove) put("jr:noAddRemove", "true()")
      if (repeat.appearance.isNotEmpty() && repeat.label == null) {
        put("appearance", repeat.appearance)
      }
      for (attr in repeat.foreign_attributes) {
        put(foreignNamespaces.qualifiedName(attr), attr.value_)
      }
    }

    val nextEnclosing = if (fullPath.isNotEmpty()) fullPath else enclosingPath
    val repeatChildren = buildList {
      for (action in repeat.actions) {
        add(XFormsModelBuilder.buildActionElement(action, rootName))
      }
      for (childComp in repeat.components) {
        buildComponentElement(childComp, rootName, nextEnclosing, foreignNamespaces)?.let {
          add(it)
        }
      }
    }

    val repeatEl = XmlElement(name = "repeat", attributes = repeatAttrs, children = repeatChildren)

    // Wrap in <group ref="..."> if label is present (standard XForms repeat pattern)
    return if (repeat.label != null) {
      val wrapperAttrs = buildMap {
        put("ref", nodesetPath)
        if (repeat.appearance.isNotEmpty()) put("appearance", repeat.appearance)
      }
      XmlElement(
        name = "group",
        attributes = wrapperAttrs,
        children = listOf(buildLabelElement("label", repeat.label), repeatEl),
      )
    } else {
      repeatEl
    }
  }

  // Flat field-by-field XML attribute and child emitter mirroring ControlDef.
  @Suppress("CyclomaticComplexMethod")
  private fun buildControlElement(
    control: ControlDef,
    rootName: String,
    enclosingPath: String,
    foreignNamespaces: XFormsModelBuilder.ForeignNamespaceDeclarations,
  ): XmlElement {
    val tagName =
      when (control.type) {
        ControlType.CONTROL_TYPE_INPUT -> "input"
        ControlType.CONTROL_TYPE_SELECT_ONE -> "select1"
        ControlType.CONTROL_TYPE_SELECT_MULTIPLE -> "select"
        ControlType.CONTROL_TYPE_RANK -> "odk:rank"
        ControlType.CONTROL_TYPE_RANGE -> "range"
        ControlType.CONTROL_TYPE_UPLOAD -> "upload"
        ControlType.CONTROL_TYPE_TRIGGER -> "trigger"
        else -> "input"
      }

    val fullPath = resolveFullPath(control.field_ref, enclosingPath)
    val attrs = buildMap {
      if (fullPath.isNotEmpty()) put("ref", "/$rootName/$fullPath")
      if (control.appearance.isNotEmpty()) put("appearance", control.appearance)
      if (control.media_type.isNotEmpty()) put("mediatype", control.media_type)
      control.range_config?.let { rc ->
        put("start", XFormsLiteralFormatter.formatDouble(rc.start))
        put("end", XFormsLiteralFormatter.formatDouble(rc.end))
        put("step", XFormsLiteralFormatter.formatDouble(rc.step))
        if (rc.tick_interval > 0.0) {
          put("odk:tick-interval", XFormsLiteralFormatter.formatDouble(rc.tick_interval))
        }
      }
      control.geo_config?.let { gc ->
        if (gc.accuracy_threshold_meters > 0.0) {
          put(
            "accuracyThreshold",
            XFormsLiteralFormatter.formatDouble(gc.accuracy_threshold_meters),
          )
        }
        if (gc.warning_threshold_meters > 0.0) {
          put(
            "unacceptableAccuracyThreshold",
            XFormsLiteralFormatter.formatDouble(gc.warning_threshold_meters),
          )
        }
        if (gc.allow_mock_accuracy) {
          put("allowMockAccuracy", "true")
        }
      }
      control.intent?.let { intent -> put("intent", formatIntentString(intent)) }
      for (attr in control.foreign_attributes) {
        put(foreignNamespaces.qualifiedName(attr), attr.value_)
      }
    }

    val children = buildList {
      control.label?.let { add(buildLabelElement("label", it)) }
      control.hint?.let { add(buildLabelElement("hint", it)) }

      for (choice in control.choices) {
        val itemChildren = buildList {
          choice.label?.let { add(buildLabelElement("label", it)) }
          add(XmlElement(name = "value", children = listOf(XmlText(choice.value_))))
        }
        add(XmlElement(name = "item", children = itemChildren))
      }

      control.itemset?.let { itemset -> add(buildItemsetElement(itemset)) }

      for (action in control.actions) {
        add(XFormsModelBuilder.buildActionElement(action, rootName))
      }
    }

    return XmlElement(name = tagName, attributes = attrs, children = children)
  }

  private fun buildLabelElement(tagName: String, labelDef: LabelDef): XmlElement {
    val attrs =
      if (labelDef.text_id.isNotEmpty()) {
        mapOf("ref" to "jr:itext('${labelDef.text_id}')")
      } else {
        emptyMap()
      }

    val children = buildList {
      if (labelDef.outputs.isEmpty()) {
        if (labelDef.text.isNotEmpty()) {
          add(XmlText(labelDef.text))
        }
      } else {
        // Reconstruct mixed content by replacing placeholders with <output value="..."/>
        var remaining = labelDef.text
        for (output in labelDef.outputs) {
          val idx = remaining.indexOf(output.placeholder_id)
          if (idx != -1) {
            val before = remaining.substring(0, idx)
            if (before.isNotEmpty()) {
              add(XmlText(before))
            }
            add(XmlElement(name = "output", attributes = mapOf("value" to output.value_expression)))
            remaining = remaining.substring(idx + output.placeholder_id.length)
          }
        }
        if (remaining.isNotEmpty()) {
          add(XmlText(remaining))
        }
      }
    }

    return XmlElement(name = tagName, attributes = attrs, children = children)
  }

  private fun buildItemsetElement(itemset: ItemsetDef): XmlElement {
    val itemPath = itemset.nodeset_path.ifEmpty { "root/item" }.removePrefix("/")
    val base = buildString {
      append("instance('").append(itemset.instance_id).append("')/").append(itemPath)
      if (itemset.nodeset_filter.isNotEmpty()) {
        append('[').append(itemset.nodeset_filter).append(']')
      }
    }
    val nodeset =
      if (itemset.randomize) {
        if (itemset.random_seed_expression.isNotEmpty()) {
          "randomize($base, ${itemset.random_seed_expression})"
        } else {
          "randomize($base)"
        }
      } else {
        base
      }

    val children =
      listOf(
        XmlElement(name = "value", attributes = mapOf("ref" to itemset.value_ref)),
        XmlElement(name = "label", attributes = mapOf("ref" to itemset.label_ref)),
      )
    return XmlElement(
      name = "itemset",
      attributes = mapOf("nodeset" to nodeset),
      children = children,
    )
  }

  private fun formatIntentString(intent: IntentConfig): String {
    if (intent.parameters.isEmpty()) return intent.intent_uri
    val paramsJoined = intent.parameters.entries.joinToString(", ") { (k, v) -> "$k=$v" }
    return "${intent.intent_uri}($paramsJoined)"
  }

  private fun resolveFullPath(fieldRef: String, enclosingPath: String): String {
    val clean = fieldRef.trim().removePrefix("/")
    return when {
      clean.isEmpty() -> enclosingPath
      enclosingPath.isEmpty() || clean.startsWith("$enclosingPath/") -> clean
      else -> "$enclosingPath/$clean"
    }
  }
}
