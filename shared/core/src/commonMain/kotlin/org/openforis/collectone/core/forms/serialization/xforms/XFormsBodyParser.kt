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

import org.openforis.collectone.core.forms.serialization.CONVENTIONAL_XFORMS_PREFIXES
import org.openforis.collectone.core.forms.serialization.JAVAROSA_NAMESPACE
import org.openforis.collectone.core.forms.serialization.ODK_XFORMS_NAMESPACE
import org.openforis.collectone.core.forms.serialization.OPENROSA_XFORMS_NAMESPACE
import org.openforis.collectone.core.forms.serialization.XHTML_NAMESPACE
import org.openforis.collectone.core.forms.serialization.XML_EVENTS_NAMESPACE
import org.openforis.collectone.core.forms.serialization.xml.XmlElement
import org.openforis.collectone.core.forms.serialization.xml.XmlText
import org.openforis.collectone.core.forms.serialization.xml.XmlWriter
import org.openforis.collectone.proto.forms.ActionDef
import org.openforis.collectone.proto.forms.ChoiceItem
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.ForeignAttribute
import org.openforis.collectone.proto.forms.GeoConfig
import org.openforis.collectone.proto.forms.IntentConfig
import org.openforis.collectone.proto.forms.LabelDef
import org.openforis.collectone.proto.forms.OutputFragment
import org.openforis.collectone.proto.forms.RangeConfig
import org.openforis.collectone.proto.forms.RawXmlElement
import org.openforis.collectone.proto.forms.ViewComponent
import org.openforis.collectone.proto.forms.ViewDef

/**
 * Parses the `<h:body>` of an XForms document into the view: controls, their labels, and itemsets.
 * Any other element, including `<group>` and `<repeat>`, is kept as a raw element.
 */
internal object XFormsBodyParser {
  internal fun parseViewDef(
    bodyEl: XmlElement,
    rootName: String,
    bindIdToNodeset: Map<String, String>,
    selectOnePaths: MutableSet<String>,
    selectMultiplePaths: MutableSet<String>,
    uploadMaxPixels: MutableMap<String, Int> = mutableMapOf(),
    inheritedNamespaces: Map<String, String> = emptyMap(),
  ): ViewDef {
    val parser =
      DocumentBodyParser(
        rootName = rootName,
        bindIdToNodeset = bindIdToNodeset,
        selectOnePaths = selectOnePaths,
        selectMultiplePaths = selectMultiplePaths,
        uploadMaxPixels = uploadMaxPixels,
      )
    return ViewDef(
      components =
        parser.parseViewComponents(
          containerEl = bodyEl,
          enclosingPath = "",
          inheritedNamespaces = inheritedNamespaces,
        )
    )
  }

  private class DocumentBodyParser(
    private val rootName: String,
    private val bindIdToNodeset: Map<String, String>,
    private val selectOnePaths: MutableSet<String>,
    private val selectMultiplePaths: MutableSet<String>,
    private val uploadMaxPixels: MutableMap<String, Int>,
  ) {
    fun parseViewComponents(
      containerEl: XmlElement,
      enclosingPath: String,
      inheritedNamespaces: Map<String, String>,
    ): List<ViewComponent> {
      val containerNamespaces =
        inheritedNamespaces + XFormsModelParser.inScopeNamespaces(listOf(containerEl))
      return containerEl.childElements.map { child ->
        when (child.localName) {
          in CONTROL_TAGS ->
            ViewComponent(control = parseControlDef(child, enclosingPath, containerNamespaces))
          else -> ViewComponent(raw_element = parseRawXmlElement(child, containerNamespaces))
        }
      }
    }

    private fun parseControlDef(
      rawControlEl: XmlElement,
      enclosingPath: String,
      inheritedNamespaces: Map<String, String>,
    ): ControlDef {
      val controlNamespaces =
        inheritedNamespaces + XFormsModelParser.inScopeNamespaces(listOf(rawControlEl))
      val modeledAttrs = modeledControlAttrsFor(rawControlEl.localName)
      val foreignAttributes =
        XFormsModelParser.extractForeignAttributes(
          element = rawControlEl,
          namespaces = controlNamespaces,
          modeledUnprefixedAttrs = modeledAttrs,
        )
      val controlEl = stripForeignAttributes(rawControlEl, foreignAttributes)
      val fullPath =
        XFormsParseRules.resolveNodeFullPath(resolveRawRef(controlEl), rootName, enclosingPath)
      val controlType = resolveControlType(controlEl.localName, fullPath)
      if (
        controlType == ControlType.CONTROL_UPLOAD &&
          fullPath.isNotEmpty() &&
          fullPath !in uploadMaxPixels
      ) {
        parseUploadMaxPixels(rawControlEl, inheritedNamespaces)?.let {
          uploadMaxPixels[fullPath] = it
        }
      }
      return ControlDef(
        field_ref = XFormsParseRules.relativizePath(fullPath, enclosingPath),
        type = controlType,
        label = controlEl.firstChildNamed("label")?.let { parseLabelDef(it) },
        hint = controlEl.firstChildNamed("hint")?.let { parseLabelDef(it) },
        appearance = controlEl.attr("appearance").orEmpty(),
        choices = parseChoices(controlEl),
        itemset =
          controlEl.firstChildNamed("itemset")?.let { XFormsItemsetParser.parseItemsetDef(it) },
        range_config =
          if (controlType == ControlType.CONTROL_RANGE) parseRangeConfig(controlEl) else null,
        media_type = controlEl.attr("mediatype").orEmpty(),
        intent = parseOptionalIntent(controlEl),
        actions = parseNestedActions(controlEl, enclosingPath),
        geo_config = parseGeoConfig(controlEl),
        foreign_attributes = foreignAttributes,
      )
    }

    private fun resolveControlType(localName: String, fullPath: String): ControlType {
      val type =
        when (localName) {
          "input" -> ControlType.CONTROL_INPUT
          "select1" -> ControlType.CONTROL_SELECT_ONE
          "select" -> ControlType.CONTROL_SELECT_MULTIPLE
          "rank" -> ControlType.CONTROL_RANK
          "range" -> ControlType.CONTROL_RANGE
          "upload" -> ControlType.CONTROL_UPLOAD
          "trigger" -> ControlType.CONTROL_TRIGGER
          else -> ControlType.CONTROL_TYPE_UNSPECIFIED
        }
      if (fullPath.isNotEmpty()) {
        when (type) {
          ControlType.CONTROL_SELECT_ONE -> selectOnePaths.add(fullPath)
          ControlType.CONTROL_SELECT_MULTIPLE,
          ControlType.CONTROL_RANK -> selectMultiplePaths.add(fullPath)
          else -> Unit
        }
      }
      return type
    }

    private fun resolveRawRef(element: XmlElement): String =
      element.attr("ref")
        ?: element.attr("nodeset")
        ?: element.attr("bind")?.let { bindIdToNodeset[it] }.orEmpty()

    private fun parseNestedActions(
      containerEl: XmlElement,
      enclosingPath: String,
    ): List<ActionDef> =
      containerEl.childElements
        .filter { it.localName == "setvalue" || it.localName == "setgeopoint" }
        .map {
          XFormsModelParser.parseActionDef(
            actionEl = it,
            rootName = rootName,
            enclosingPath = enclosingPath,
            bindIdToNodeset = bindIdToNodeset,
          )
        }
  }

  private val CONTROL_TAGS =
    setOf("input", "select1", "select", "rank", "range", "upload", "trigger")

  private val MODELED_UNPREFIXED_CONTROL_BASE_ATTRS =
    setOf(
      "ref",
      "nodeset",
      "bind",
      "appearance",
      "intent",
      "accuracyThreshold",
      "unacceptableAccuracyThreshold",
      "allowMockAccuracy",
    )

  private val MODELED_UNPREFIXED_RANGE_ATTRS =
    MODELED_UNPREFIXED_CONTROL_BASE_ATTRS + setOf("start", "end", "step", "tick-interval")

  private val MODELED_UNPREFIXED_UPLOAD_ATTRS =
    MODELED_UNPREFIXED_CONTROL_BASE_ATTRS + setOf("mediatype", "max-pixels")

  private val STANDARD_DOC_PREFIXES =
    mapOf(
      "h" to XHTML_NAMESPACE,
      "jr" to JAVAROSA_NAMESPACE,
      "orx" to OPENROSA_XFORMS_NAMESPACE,
      "odk" to ODK_XFORMS_NAMESPACE,
      "ev" to XML_EVENTS_NAMESPACE,
    )

  private fun modeledControlAttrsFor(localName: String): Set<String> =
    when (localName) {
      "range" -> MODELED_UNPREFIXED_RANGE_ATTRS
      "upload" -> MODELED_UNPREFIXED_UPLOAD_ATTRS
      else -> MODELED_UNPREFIXED_CONTROL_BASE_ATTRS
    }

  private fun stripForeignAttributes(
    element: XmlElement,
    foreignAttributes: List<ForeignAttribute>,
  ): XmlElement {
    if (foreignAttributes.isEmpty()) return element
    val foreignNames = foreignAttributes.map { it.qualified_name }.toSet()
    return element.copy(attributes = element.attributes.filterKeys { it !in foreignNames })
  }

  private fun parseRawXmlElement(
    element: XmlElement,
    inheritedNamespaces: Map<String, String>,
  ): RawXmlElement {
    val normalized = normalizeElementOnlyWhitespace(element)
    val rawXml = XmlWriter(prettyPrint = false, includeDeclaration = false).writeElement(normalized)
    val usedNamespaces = collectInheritedNamespaces(normalized, inheritedNamespaces)
    return RawXmlElement(
      tag_name = normalized.name,
      raw_xml = rawXml,
      namespaces = usedNamespaces,
    )
  }

  private fun normalizeElementOnlyWhitespace(element: XmlElement): XmlElement {
    val hasNonBlankText = element.children.any { it is XmlText && it.text.isNotBlank() }
    val hasElements = element.childElements.isNotEmpty()
    val normalizedChildren =
      element.children.mapNotNull { child ->
        when (child) {
          is XmlText -> if (hasNonBlankText || !hasElements) child else null
          is XmlElement -> normalizeElementOnlyWhitespace(child)
        }
      }
    return element.copy(children = normalizedChildren)
  }

  private fun collectInheritedNamespaces(
    root: XmlElement,
    inheritedNamespaces: Map<String, String>,
  ): Map<String, String> = buildMap {
    fun visit(el: XmlElement, localPrefixes: Set<String>) {
      val declaredHere =
        el.attributes.keys
          .filter { it.startsWith("xmlns:") }
          .map { it.removePrefix("xmlns:") }
          .toSet()
      val inSubtree = localPrefixes + declaredHere
      fun recordPrefix(qualifiedName: String) {
        val prefix = qualifiedName.substringBefore(':', missingDelimiterValue = "")
        if (!isTrackablePrefix(prefix) || prefix in inSubtree) return
        val uri = inheritedNamespaces[prefix] ?: return
        if (STANDARD_DOC_PREFIXES[prefix] != uri) {
          put(prefix, uri)
        }
      }
      recordPrefix(el.name)
      for (attrName in el.attributes.keys) {
        if (attrName != "xmlns" && !attrName.startsWith("xmlns:")) {
          recordPrefix(attrName)
        }
      }
      for (child in el.childElements) {
        visit(child, inSubtree)
      }
    }
    visit(root, emptySet())
  }

  private fun isTrackablePrefix(prefix: String): Boolean =
    prefix.isNotEmpty() && prefix != "xml" && prefix != "xmlns"

  /**
   * Reads a positive `max-pixels` attribute from an `<upload>` control when authored in the
   * OpenRosa (`orx:`), ODK (`odk:`), or unprefixed namespace, so it can populate
   * `FieldBinding.max_pixels` if the corresponding `<bind>` does not declare one. Foreign-namespace
   * attributes with the same local name are ignored.
   */
  private fun parseUploadMaxPixels(controlEl: XmlElement, namespaces: Map<String, String>): Int? {
    val elNamespaces = namespaces + XFormsModelParser.inScopeNamespaces(listOf(controlEl))
    var orxValue: String? = null
    var odkValue: String? = null
    var unprefixedValue: String? = null
    for ((name, value) in controlEl.attributes) {
      if (name.substringAfter(':') != "max-pixels") continue
      val prefix = name.substringBefore(':', missingDelimiterValue = "")
      if (prefix.isEmpty()) {
        unprefixedValue = value
      } else {
        when (elNamespaces[prefix] ?: CONVENTIONAL_XFORMS_PREFIXES[prefix] ?: "") {
          OPENROSA_XFORMS_NAMESPACE -> orxValue = value
          ODK_XFORMS_NAMESPACE -> odkValue = value
        }
      }
    }
    return (orxValue ?: odkValue ?: unprefixedValue)?.trim()?.toIntOrNull()?.takeIf { it > 0 }
  }

  private fun parseChoices(controlEl: XmlElement): List<ChoiceItem> =
    controlEl.childrenNamed("item").map { itemEl ->
      ChoiceItem(
        value_ = itemEl.firstChildNamed("value")?.textContent?.trim().orEmpty(),
        label = itemEl.firstChildNamed("label")?.let { parseLabelDef(it) },
      )
    }

  private fun parseRangeConfig(controlEl: XmlElement): RangeConfig =
    RangeConfig(
      start = controlEl.attr("start")?.toDoubleOrNull() ?: 0.0,
      end = controlEl.attr("end")?.toDoubleOrNull() ?: 0.0,
      step = controlEl.attr("step")?.toDoubleOrNull() ?: 0.0,
      tick_interval =
        (controlEl.attr("tick-interval") ?: controlEl.attr("odk:tick-interval"))?.toDoubleOrNull()
          ?: 0.0,
    )

  private fun parseGeoConfig(controlEl: XmlElement): GeoConfig? {
    val accThresh = controlEl.attr("accuracyThreshold")?.toDoubleOrNull()
    val warnThresh = controlEl.attr("unacceptableAccuracyThreshold")?.toDoubleOrNull()
    val allowMock = controlEl.attr("allowMockAccuracy")
    if (accThresh == null && warnThresh == null && allowMock == null) return null
    return GeoConfig(
      accuracy_threshold_meters = accThresh ?: 0.0,
      warning_threshold_meters = warnThresh ?: 0.0,
      allow_mock_accuracy = XFormsParseRules.parseBoolAttr(allowMock),
    )
  }

  private fun parseOptionalIntent(element: XmlElement): IntentConfig? {
    val intentStr = element.attr("intent").orEmpty()
    return if (intentStr.isNotEmpty()) parseIntentString(intentStr) else null
  }

  private fun parseLabelDef(labelEl: XmlElement): LabelDef {
    val refAttr = labelEl.attr("ref") ?: ""
    val textId =
      if (refAttr.startsWith("jr:itext(")) {
        refAttr.substringAfter("jr:itext(").substringBeforeLast(")").trim('\'', '"', ' ')
      } else {
        ""
      }

    val outputs = mutableListOf<OutputFragment>()
    val textBuilder = StringBuilder()

    for (child in labelEl.children) {
      when (child) {
        is XmlText -> textBuilder.append(child.text)
        is XmlElement -> {
          if (child.localName == "output") {
            val rawExpr = child.attr("value") ?: ""
            val placeholder = "{${outputs.size}}"
            textBuilder.append(placeholder)
            outputs.add(OutputFragment(placeholder_id = placeholder, value_expression = rawExpr))
          } else {
            textBuilder.append(child.textContent)
          }
        }
      }
    }

    return LabelDef(text = textBuilder.toString().trim(), text_id = textId, outputs = outputs)
  }

  private fun parseIntentString(intentStr: String): IntentConfig {
    val parenStart = intentStr.indexOf('(')
    val parenEnd = intentStr.lastIndexOf(')')
    if (parenStart == -1 || parenEnd <= parenStart) {
      return IntentConfig(intent_uri = intentStr.trim())
    }
    val uri = intentStr.substring(0, parenStart).trim()
    val paramsPart = intentStr.substring(parenStart + 1, parenEnd)
    val params = buildMap {
      for (pair in paramsPart.split(',')) {
        val eqIdx = pair.indexOf('=')
        if (eqIdx != -1) {
          put(pair.substring(0, eqIdx).trim(), pair.substring(eqIdx + 1).trim())
        }
      }
    }
    return IntentConfig(intent_uri = uri, parameters = params)
  }
}
