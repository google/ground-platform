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

import org.openforis.collectone.core.forms.serialization.JAVAROSA_NAMESPACE
import org.openforis.collectone.core.forms.serialization.ODK_ENTITIES_NAMESPACE
import org.openforis.collectone.core.forms.serialization.ODK_XFORMS_NAMESPACE
import org.openforis.collectone.core.forms.serialization.OPENROSA_XFORMS_NAMESPACE
import org.openforis.collectone.core.forms.serialization.XFORMS_NAMESPACE
import org.openforis.collectone.core.forms.serialization.XHTML_NAMESPACE
import org.openforis.collectone.core.forms.serialization.XML_EVENTS_NAMESPACE
import org.openforis.collectone.core.forms.serialization.xml.XmlElement
import org.openforis.collectone.core.forms.serialization.xml.XmlWriter
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.ViewComponent

/** Serializes [FormDef] protocol buffer models into XForms XML documents. */
internal object FormDefXmlSerializer {
  /** Serializes [formDef] into a complete XForms XML document string. */
  fun serialize(formDef: FormDef, prettyPrint: Boolean = true): String {
    val rootElement = serializeToElement(formDef)
    return XmlWriter(prettyPrint = prettyPrint, includeDeclaration = true).writeElement(rootElement)
  }

  internal fun serializeToElement(formDef: FormDef): XmlElement {
    val model = formDef.model
    val schema = model?.primary_instance?.record_schema
    val rootName = schema?.name?.takeIf { it.isNotEmpty() } ?: "data"
    val hasEntities =
      (model?.entities?.isNotEmpty() == true) ||
        (model?.bindings?.any { it.entity_saveto.isNotEmpty() } == true) ||
        (model?.entities_version?.isNotEmpty() == true)

    val standardPrefixes = buildMap {
      put("h", XHTML_NAMESPACE)
      put("jr", JAVAROSA_NAMESPACE)
      put("orx", OPENROSA_XFORMS_NAMESPACE)
      put("odk", ODK_XFORMS_NAMESPACE)
      put("ev", XML_EVENTS_NAMESPACE)
      if (hasEntities) {
        put("entities", ODK_ENTITIES_NAMESPACE)
      }
    }
    val foreignNamespaces = XFormsModelBuilder.ForeignNamespaceDeclarations(standardPrefixes)
    // Assign prefixes up front so the root element can declare them before the head/body are built.
    model?.foreign_attributes?.forEach { foreignNamespaces.qualifiedName(it) }
    model?.bindings?.forEach { binding ->
      binding.foreign_attributes.forEach { foreignNamespaces.qualifiedName(it) }
    }
    collectViewForeignNamespaces(formDef.view?.components.orEmpty(), foreignNamespaces)

    val rootAttrs = buildMap {
      put("xmlns", XFORMS_NAMESPACE)
      for ((prefix, uri) in standardPrefixes) put("xmlns:$prefix", uri)
      for ((prefix, uri) in foreignNamespaces.addedDeclarations) put("xmlns:$prefix", uri)
    }

    val headEl = XFormsModelBuilder.buildHeadElement(formDef, rootName, foreignNamespaces)
    val bodyEl = XFormsBodyBuilder.buildBodyElement(formDef, rootName, foreignNamespaces)

    return XmlElement(name = "h:html", attributes = rootAttrs, children = listOf(headEl, bodyEl))
  }

  private fun collectViewForeignNamespaces(
    components: List<ViewComponent>,
    foreignNamespaces: XFormsModelBuilder.ForeignNamespaceDeclarations,
  ) {
    for (component in components) {
      component.control?.foreign_attributes?.forEach { foreignNamespaces.qualifiedName(it) }
      component.group?.let { group ->
        group.foreign_attributes.forEach { foreignNamespaces.qualifiedName(it) }
        collectViewForeignNamespaces(group.components, foreignNamespaces)
      }
      component.repeat?.let { repeat ->
        repeat.foreign_attributes.forEach { foreignNamespaces.qualifiedName(it) }
        collectViewForeignNamespaces(repeat.components, foreignNamespaces)
      }
      component.raw_element?.namespaces?.forEach { (prefix, uri) ->
        foreignNamespaces.declareNamespace(prefix, uri)
      }
    }
  }
}
