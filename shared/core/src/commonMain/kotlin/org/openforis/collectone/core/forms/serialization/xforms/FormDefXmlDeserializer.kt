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
import org.openforis.collectone.proto.forms.ActionDef
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.forms.PrimaryInstance
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.RecordSchema
import org.openforis.collectone.proto.forms.TranslationCatalog
import org.openforis.collectone.proto.forms.ViewDef

/** Deserializes XForms XML form definitions into [FormDef] protocol buffer models. */
internal object FormDefXmlDeserializer {
  /** Deserializes an XForms XML document string into a [FormDef] message. */
  fun deserialize(xml: String): FormDef {
    val root = XmlParser.parse(xml)
    val head = root.firstChildNamed("head")
    val body = root.firstChildNamed("body")

    val title = head?.firstChildNamed("title")?.textContent?.trim().orEmpty()
    val modelEl = head?.firstChildNamed("model")

    val instances = modelEl?.childrenNamed("instance").orEmpty()
    val primaryInstanceEl = findPrimaryInstance(instances)
    val header = parsePrimaryInstanceHeader(primaryInstanceEl?.childElements?.firstOrNull())

    val secondaryInstances =
      instances
        .filter { it !== primaryInstanceEl }
        .map { XFormsModelParser.parseSecondaryInstance(it) }

    val translationCatalog =
      modelEl?.firstChildNamed("itext")?.let { XFormsModelParser.parseTranslations(it) }
    val submissionConfig =
      modelEl?.firstChildNamed("submission")?.let { XFormsModelParser.parseSubmissionConfig(it) }

    val bindElements = modelEl?.childrenNamed("bind").orEmpty()
    val bindIdToNodeset = indexBindNodesets(bindElements)
    val modelNamespaces = XFormsModelParser.inScopeNamespaces(listOfNotNull(root, head, modelEl))
    val rawBindings = bindElements.map {
      XFormsModelParser.parseFieldBinding(it, header.rootName, modelNamespaces)
    }
    val modelActions = parseModelActions(modelEl, header.rootName, bindIdToNodeset)

    // Parse view hierarchy (<h:body>) first so we can infer Repeat/Select types and control
    // bindings (including `<upload max-pixels>` fallback when absent on `<bind>`).
    val rootNamespaces = XFormsModelParser.inScopeNamespaces(listOf(root))
    val parsedBody = parseBody(body, header.rootName, bindIdToNodeset, rootNamespaces)
    val bindings = upgradeBindingsFromBody(rawBindings = rawBindings, parsedBody = parsedBody)
    val bindingTypeMap = bindings.associate { it.field_path to it.type }
    val entities =
      XFormsModelParser.parseEntityDeclarations(header.rootEl?.firstChildNamed("meta"), bindings)
    val primaryInstance =
      buildPrimaryInstance(header, title, bindingTypeMap, parsedBody.repeatPaths)

    val rawXFormsVersion =
      modelEl?.let { XFormsModelParser.parseModelXFormsVersion(it, modelNamespaces) }.orEmpty()
    val xformsVersion =
      if (rawXFormsVersion == XFormsModelBuilder.DEFAULT_XFORMS_VERSION) "" else rawXFormsVersion
    val entitiesVersion =
      modelEl?.let { XFormsModelParser.parseModelEntitiesVersion(it, modelNamespaces) }.orEmpty()
    val modelForeignAttributes =
      modelEl
        ?.let {
          XFormsModelParser.extractForeignAttributes(
            element = it,
            namespaces = modelNamespaces,
            modeledUnprefixedAttrs = XFormsModelParser.MODELED_UNPREFIXED_MODEL_ATTRS,
          )
        }
        .orEmpty()

    val modelDef =
      ModelDef(
        primary_instance = primaryInstance,
        secondary_instances = secondaryInstances,
        bindings = bindings,
        translations = translationCatalog,
        actions = modelActions,
        entities = entities,
        submission = submissionConfig,
        xforms_version = xformsVersion,
        entities_version = entitiesVersion,
        foreign_attributes = modelForeignAttributes,
      )

    return FormDef(
      form_id = header.formId,
      title = title,
      version = header.version,
      default_language = resolveDefaultLanguage(translationCatalog),
      model = modelDef,
      view = parsedBody.viewDef,
    )
  }

  private fun findPrimaryInstance(instances: List<XmlElement>): XmlElement? =
    instances.firstOrNull { it.attr("src") == null && it.childElements.isNotEmpty() }
      ?: instances.firstOrNull()

  private fun parsePrimaryInstanceHeader(primaryRootEl: XmlElement?): PrimaryInstanceHeader {
    val rootName = primaryRootEl?.localName ?: "data"
    return PrimaryInstanceHeader(
      rootEl = primaryRootEl,
      rootName = rootName,
      formId = primaryRootEl?.attr("id") ?: rootName,
      version = firstAttr(primaryRootEl, "version", "orx:version"),
      smsPrefix = firstAttr(primaryRootEl, "prefix", "jr:prefix", "odk:prefix"),
      smsDelimiter = firstAttr(primaryRootEl, "delimiter", "jr:delimiter", "odk:delimiter"),
    )
  }

  private fun firstAttr(element: XmlElement?, vararg names: String): String =
    element?.let { el -> names.firstNotNullOfOrNull { el.attr(it) } }.orEmpty()

  private fun resolveDefaultLanguage(catalog: TranslationCatalog?): String {
    val languages = catalog?.languages.orEmpty()
    return languages.firstOrNull { it.is_default }?.language
      ?: languages.firstOrNull()?.language.orEmpty()
  }

  private fun indexBindNodesets(bindElements: List<XmlElement>): Map<String, String> = buildMap {
    for (bindEl in bindElements) {
      val id = bindEl.attr("id")
      val nodeset = bindEl.attr("nodeset") ?: bindEl.attr("ref")
      if (!id.isNullOrEmpty() && !nodeset.isNullOrEmpty()) {
        put(id, nodeset)
      }
    }
  }

  private fun parseModelActions(
    modelEl: XmlElement?,
    rootName: String,
    bindIdToNodeset: Map<String, String>,
  ): List<ActionDef> =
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
      }
      .orEmpty()

  private fun parseBody(
    bodyEl: XmlElement?,
    rootName: String,
    bindIdToNodeset: Map<String, String>,
    rootNamespaces: Map<String, String>,
  ): ParsedBody {
    val repeatPaths = mutableSetOf<String>()
    val selectOnePaths = mutableSetOf<String>()
    val selectMultiplePaths = mutableSetOf<String>()
    val uploadMaxPixels = mutableMapOf<String, Int>()
    val viewDef =
      bodyEl?.let {
        XFormsBodyParser.parseViewDef(
          bodyEl = it,
          rootName = rootName,
          bindIdToNodeset = bindIdToNodeset,
          repeatPaths = repeatPaths,
          selectOnePaths = selectOnePaths,
          selectMultiplePaths = selectMultiplePaths,
          uploadMaxPixels = uploadMaxPixels,
          inheritedNamespaces = rootNamespaces,
        )
      } ?: ViewDef()
    return ParsedBody(viewDef, repeatPaths, selectOnePaths, selectMultiplePaths, uploadMaxPixels)
  }

  // Upgrade binding types (e.g. select1 -> DATA_TYPE_SELECT_ONE, select ->
  // DATA_TYPE_SELECT_MULTIPLE) and
  // preserve `<upload>` `max-pixels` fallback when `<bind>` does not specify one.
  private fun upgradeBindingsFromBody(
    rawBindings: List<FieldBinding>,
    parsedBody: ParsedBody,
  ): List<FieldBinding> = rawBindings.map { binding ->
    val updatedType =
      when {
        !isUpgradeableSelectType(binding.type) -> binding.type
        binding.field_path in parsedBody.selectOnePaths -> DataType.DATA_TYPE_SELECT_ONE
        binding.field_path in parsedBody.selectMultiplePaths -> DataType.DATA_TYPE_SELECT_MULTIPLE
        else -> binding.type
      }
    val updatedMaxPixels =
      if (binding.max_pixels > 0) {
        binding.max_pixels
      } else {
        parsedBody.uploadMaxPixels[binding.field_path] ?: 0
      }
    binding.copy(type = updatedType, max_pixels = updatedMaxPixels)
  }

  private fun isUpgradeableSelectType(type: DataType): Boolean =
    type == DataType.DATA_TYPE_UNSPECIFIED || type == DataType.DATA_TYPE_STRING

  private fun buildPrimaryInstance(
    header: PrimaryInstanceHeader,
    title: String,
    bindingTypeMap: Map<String, DataType>,
    repeatPaths: Set<String>,
  ): PrimaryInstance {
    val parsedTree =
      if (header.rootEl != null) {
        XFormsModelParser.parsePrimaryInstanceTree(
          parentEl = header.rootEl,
          parentPath = "",
          bindingTypeMap = bindingTypeMap,
          repeatPaths = repeatPaths,
        )
      } else {
        XFormsModelParser.ParsedInstanceTree(schemaFields = emptyList(), defaultNode = RecordNode())
      }
    val recordSchema =
      RecordSchema(
        name = header.rootName,
        title = title,
        fields = parsedTree.schemaFields,
        sms_prefix = header.smsPrefix,
        sms_delimiter = header.smsDelimiter,
      )
    return PrimaryInstance(
      record_schema = recordSchema,
      default_values = parsedTree.defaultNode.takeIf { it.fields.isNotEmpty() },
    )
  }

  private data class PrimaryInstanceHeader(
    val rootEl: XmlElement?,
    val rootName: String,
    val formId: String,
    val version: String,
    val smsPrefix: String,
    val smsDelimiter: String,
  )

  private data class ParsedBody(
    val viewDef: ViewDef,
    val repeatPaths: Set<String>,
    val selectOnePaths: Set<String>,
    val selectMultiplePaths: Set<String>,
    val uploadMaxPixels: Map<String, Int>,
  )
}
