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
package org.openforis.collectone.core.forms.serialization

import org.openforis.collectone.core.forms.serialization.xml.XmlElement
import org.openforis.collectone.core.forms.serialization.xml.XmlParser
import org.openforis.collectone.core.forms.serialization.xml.XmlText

/**
 * Compares two XML documents by content rather than by text, for tests that check what an XML ->
 * proto -> XML round trip keeps of its input.
 *
 * Both documents are canonicalized first, so differences that carry no information are not
 * reported:
 * - **Namespace prefixes.** Element and attribute names are resolved against the `xmlns`
 *   declarations in scope and rewritten with one prefix per namespace ([CANONICAL_PREFIXES]; the
 *   XForms namespace gets none). The declarations themselves are not compared.
 * - **Attribute order.** Attributes are compared by name.
 * - **Whitespace.** Runs of whitespace in text are collapsed, and whitespace-only text between
 *   elements is dropped.
 * - **Sibling order of unrelated elements** is compared only among the children both documents
 *   have, so a missing child is reported once, as missing, and not again as a reordering.
 *
 * Children are matched by name plus an identifying attribute ([IDENTIFYING_ATTRIBUTES], e.g.
 * `bind[nodeset=/data/age]`), and by position among same-named siblings when there is none
 * (`item[2]`).
 *
 * Each difference is one line:
 * - `- path` an element or attribute of the first document that the second lacks (a loss). A
 *   missing element stands for its whole subtree.
 * - `+ path` an element or attribute only the second document has (an addition).
 * - `~ path: "a" -> "b"` an attribute value, text, or child order that changed.
 */
internal object XmlFidelityDiff {

  /** Returns the differences between [inputXml] and [outputXml], in document order of the input. */
  fun diff(inputXml: String, outputXml: String): List<String> {
    val input = canonicalize(XmlParser.parse(inputXml), emptyMap())
    val output = canonicalize(XmlParser.parse(outputXml), emptyMap())
    val differences = mutableListOf<String>()
    if (input.name != output.name) {
      differences += "~ root element: \"${input.name}\" -> \"${output.name}\""
    }
    collectDifferences(input, output, "/${input.name}", differences)
    return differences
  }

  private class CanonicalElement(
    val name: String,
    val attributes: Map<String, String>,
    val text: String,
    val children: Map<String, CanonicalElement>,
  )

  private fun collectDifferences(
    input: CanonicalElement,
    output: CanonicalElement,
    path: String,
    differences: MutableList<String>,
  ) {
    for ((name, value) in input.attributes) {
      val outputValue = output.attributes[name]
      when {
        outputValue == null -> differences += "- $path/@$name=\"$value\""
        outputValue != value -> differences += "~ $path/@$name: \"$value\" -> \"$outputValue\""
      }
    }
    for ((name, value) in output.attributes) {
      if (name !in input.attributes) {
        differences += "+ $path/@$name=\"$value\""
      }
    }
    if (input.text != output.text) {
      differences += "~ $path/text(): \"${input.text}\" -> \"${output.text}\""
    }
    for ((key, child) in input.children) {
      val outputChild = output.children[key]
      if (outputChild == null) {
        differences += "- $path/$key"
      } else {
        collectDifferences(child, outputChild, "$path/$key", differences)
      }
    }
    for (key in output.children.keys) {
      if (key !in input.children) {
        differences += "+ $path/$key"
      }
    }
    val inputOrder = input.children.keys.filter { it in output.children }
    val outputOrder = output.children.keys.filter { it in input.children }
    if (inputOrder != outputOrder) {
      differences += "~ $path child order: $inputOrder -> $outputOrder"
    }
  }

  private fun canonicalize(
    element: XmlElement,
    inheritedNamespaces: Map<String, String>,
  ): CanonicalElement {
    val namespaces = inheritedNamespaces + declaredNamespaces(element)
    val attributes =
      element.attributes
        .filterKeys { it != "xmlns" && !it.startsWith("xmlns:") }
        .mapKeys { (name, _) -> canonicalName(name, namespaces, isAttribute = true) }
        .toList()
        .sortedBy { it.first }
        .toMap()

    val children = linkedMapOf<String, CanonicalElement>()
    val occurrences = mutableMapOf<String, Int>()
    for (child in element.childElements) {
      val canonicalChild = canonicalize(child, namespaces)
      val baseKey = canonicalChild.name + identifyingSuffix(canonicalChild)
      val occurrence = (occurrences[baseKey] ?: 0) + 1
      occurrences[baseKey] = occurrence
      // Number repeated siblings from the second on, so the common single case stays readable.
      val key = if (occurrence == 1) baseKey else "$baseKey[$occurrence]"
      children[key] = canonicalChild
    }

    return CanonicalElement(
      name = canonicalName(element.name, namespaces, isAttribute = false),
      attributes = attributes,
      text = canonicalText(element, namespaces),
      children = children,
    )
  }

  private fun declaredNamespaces(element: XmlElement): Map<String, String> = buildMap {
    for ((name, value) in element.attributes) {
      when {
        name == "xmlns" -> put("", value)
        name.startsWith("xmlns:") -> put(name.removePrefix("xmlns:"), value)
      }
    }
  }

  /**
   * Rewrites a qualified name with the canonical prefix of its namespace. Namespaces in XML 1.0,
   * section 6.2: an unprefixed element takes the default namespace, an unprefixed attribute takes
   * none. A prefix with no declaration in scope is kept as written.
   */
  private fun canonicalName(
    qualifiedName: String,
    namespaces: Map<String, String>,
    isAttribute: Boolean,
  ): String {
    val prefix = qualifiedName.substringBefore(':', missingDelimiterValue = "")
    val localName = qualifiedName.substringAfter(':')
    val namespace = if (prefix.isEmpty() && isAttribute) null else namespaces[prefix]
    val canonicalPrefix = namespace?.let { CANONICAL_PREFIXES[it] }
    return when {
      prefix.isEmpty() && isAttribute -> localName
      namespace == null -> qualifiedName
      canonicalPrefix == null -> "{$namespace}$localName"
      canonicalPrefix.isEmpty() -> localName
      else -> "$canonicalPrefix:$localName"
    }
  }

  private fun identifyingSuffix(element: CanonicalElement): String {
    val name = IDENTIFYING_ATTRIBUTES.firstOrNull { it in element.attributes } ?: return ""
    return "[$name=${element.attributes.getValue(name)}]"
  }

  /**
   * The element's own text with whitespace collapsed. In mixed content (`<label>Hi <output/>!
   * </label>`) each child element is shown as `{name}` so its position in the text is compared.
   */
  private fun canonicalText(element: XmlElement, namespaces: Map<String, String>): String {
    if (element.children.none { it is XmlText && it.text.isNotBlank() }) {
      return ""
    }
    return element.children
      .joinToString("") { child ->
        when (child) {
          is XmlText -> child.text
          is XmlElement -> "{${canonicalName(child.name, namespaces, isAttribute = false)}}"
        }
      }
      .replace(WHITESPACE, " ")
      .trim()
  }

  private val WHITESPACE = Regex("\\s+")

  /** Attributes that identify an element among its siblings, in order of preference. */
  private val IDENTIFYING_ATTRIBUTES = listOf("nodeset", "ref", "id", "lang", "form")

  /** One prefix per namespace the fixtures use; the XForms namespace is written unprefixed. */
  private val CANONICAL_PREFIXES =
    mapOf(
      XFORMS_NAMESPACE to "",
      XHTML_NAMESPACE to "h",
      JAVAROSA_NAMESPACE to "jr",
      OPENROSA_XFORMS_NAMESPACE to "orx",
      ODK_XFORMS_NAMESPACE to "odk",
      ODK_ENTITIES_NAMESPACE to "entities",
      XML_EVENTS_NAMESPACE to "ev",
      XML_SCHEMA_NAMESPACE to "xsd",
      COLLECT_ONE_XFORMS_NAMESPACE to COLLECT_ONE_XFORMS_PREFIX,
    )
}
