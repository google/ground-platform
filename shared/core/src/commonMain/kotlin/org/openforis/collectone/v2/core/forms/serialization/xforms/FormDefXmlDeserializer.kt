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
package org.openforis.collectone.v2.core.forms.serialization.xforms

import openforis.collectone.v1.forms.DataType
import openforis.collectone.v1.forms.FormDef
import openforis.collectone.v1.forms.ModelDef
import openforis.collectone.v1.forms.PrimaryInstance
import openforis.collectone.v1.forms.RecordNode
import openforis.collectone.v1.forms.RecordSchema
import openforis.collectone.v1.forms.ViewDef
import org.openforis.collectone.v2.core.forms.serialization.xml.XmlParser

/** Deserializes XForms XML form definitions into [FormDef] protocol buffer models. */
internal object FormDefXmlDeserializer {
  /** Deserializes an XForms XML document string into a [FormDef] message. */
  fun deserialize(xml: String): FormDef {
    val root = XmlParser.parse(xml)
    val head = root.firstChildNamed("head")
    val body = root.firstChildNamed("body")

    val title = head?.firstChildNamed("title")?.textContent?.trim() ?: ""
    val modelEl = head?.firstChildNamed("model")

    // Identify primary instance and secondary instances
    val instances = modelEl?.childrenNamed("instance") ?: emptyList()
    val primaryInstanceEl =
      instances.firstOrNull { it.attr("src") == null && it.childElements.isNotEmpty() }
        ?: instances.firstOrNull()
    val primaryRootEl = primaryInstanceEl?.childElements?.firstOrNull()

    val rootName = primaryRootEl?.localName ?: "data"
    val formId = primaryRootEl?.attr("id") ?: rootName
    val version = primaryRootEl?.attr("version") ?: primaryRootEl?.attr("orx:version") ?: ""
    val smsPrefix =
      primaryRootEl?.attr("prefix")
        ?: primaryRootEl?.attr("jr:prefix")
        ?: primaryRootEl?.attr("odk:prefix")
        ?: ""
    val smsDelimiter =
      primaryRootEl?.attr("delimiter")
        ?: primaryRootEl?.attr("jr:delimiter")
        ?: primaryRootEl?.attr("odk:delimiter")
        ?: ""

    // Secondary instances
    val secondaryInstances =
      instances
        .filter { it !== primaryInstanceEl }
        .map { XFormsModelParser.parseSecondaryInstance(it) }

    // Translations (<itext>)
    val itextEl = modelEl?.firstChildNamed("itext")
    val translationCatalog = itextEl?.let { XFormsModelParser.parseTranslations(it) }
    val defaultLanguage =
      translationCatalog?.languages?.firstOrNull { it.is_default }?.language
        ?: translationCatalog?.languages?.firstOrNull()?.language
        ?: ""

    // Submission config (<submission>)
    val submissionEl = modelEl?.firstChildNamed("submission")
    val submissionConfig = submissionEl?.let { XFormsModelParser.parseSubmissionConfig(it) }

    // Bindings (<bind>)
    val bindElements = modelEl?.childrenNamed("bind") ?: emptyList()
    val bindIdToNodeset = buildMap {
      for (b in bindElements) {
        val id = b.attr("id")
        val ns = b.attr("nodeset") ?: b.attr("ref")
        if (!id.isNullOrEmpty() && !ns.isNullOrEmpty()) {
          put(id, ns)
        }
      }
    }
    val modelNamespaces = XFormsModelParser.inScopeNamespaces(listOfNotNull(root, head, modelEl))
    val rawBindings = bindElements.map {
      XFormsModelParser.parseFieldBinding(it, rootName, modelNamespaces)
    }

    // Model-level actions (<setvalue>, <odk:setgeopoint>)
    val modelActions =
      modelEl
        ?.childElements
        ?.filter { it.localName == "setvalue" || it.localName == "setgeopoint" }
        ?.map {
          XFormsModelParser.parseActionDef(
            actionEl = it,
            rootName = rootName,
            enclosingPath = "",
            bindIdToNodeset = bindIdToNodeset,
          )
        } ?: emptyList()

    // Parse view hierarchy (<h:body>) first so we can infer Repeat/Select types and control
    // bindings
    val repeatPaths = mutableSetOf<String>()
    val selectOnePaths = mutableSetOf<String>()
    val selectMultiplePaths = mutableSetOf<String>()

    val viewDef =
      body?.let {
        XFormsBodyParser.parseViewDef(
          bodyEl = it,
          rootName = rootName,
          bindIdToNodeset = bindIdToNodeset,
          repeatPaths = repeatPaths,
          selectOnePaths = selectOnePaths,
          selectMultiplePaths = selectMultiplePaths,
        )
      } ?: ViewDef()

    // Upgrade binding types based on UI controls (e.g. select1 -> TYPE_SELECT_ONE, select ->
    // TYPE_SELECT_MULTIPLE)
    val bindings = rawBindings.map { binding ->
      val updatedType =
        when {
          binding.field_path in selectOnePaths &&
            (binding.type == DataType.DATA_TYPE_UNSPECIFIED ||
              binding.type == DataType.TYPE_STRING) -> DataType.TYPE_SELECT_ONE
          binding.field_path in selectMultiplePaths &&
            (binding.type == DataType.DATA_TYPE_UNSPECIFIED ||
              binding.type == DataType.TYPE_STRING) -> DataType.TYPE_SELECT_MULTIPLE
          else -> binding.type
        }
      binding.copy(type = updatedType)
    }

    val bindingTypeMap = bindings.associate { it.field_path to it.type }

    // Extract entities from <meta><entity .../></meta> and binding saveto attributes
    val metaEl = primaryRootEl?.firstChildNamed("meta")
    val entities = XFormsModelParser.parseEntityDeclarations(metaEl, bindings)

    // Build RecordSchema and default values from primary instance tree + bindings
    val parsedTree =
      if (primaryRootEl != null) {
        XFormsModelParser.parsePrimaryInstanceTree(
          parentEl = primaryRootEl,
          parentPath = "",
          bindingTypeMap = bindingTypeMap,
          repeatPaths = repeatPaths,
        )
      } else {
        XFormsModelParser.ParsedInstanceTree(schemaFields = emptyList(), defaultNode = RecordNode())
      }

    val recordSchema =
      RecordSchema(
        name = rootName,
        title = title,
        fields = parsedTree.schemaFields,
        sms_prefix = smsPrefix,
        sms_delimiter = smsDelimiter,
      )

    val primaryInstance =
      PrimaryInstance(
        record_schema = recordSchema,
        default_values =
          if (parsedTree.defaultNode.fields.isNotEmpty()) parsedTree.defaultNode else null,
      )

    val modelDef =
      ModelDef(
        primary_instance = primaryInstance,
        secondary_instances = secondaryInstances,
        bindings = bindings,
        translations = translationCatalog,
        actions = modelActions,
        entities = entities,
        submission = submissionConfig,
      )

    return FormDef(
      form_id = formId,
      title = title,
      version = version,
      default_language = defaultLanguage,
      model = modelDef,
      view = viewDef,
    )
  }
}
