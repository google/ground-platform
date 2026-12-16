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
import org.openforis.collectone.core.forms.serialization.MODELED_XFORMS_NAMESPACES
import org.openforis.collectone.core.forms.serialization.ODK_ENTITIES_NAMESPACE
import org.openforis.collectone.core.forms.serialization.ODK_XFORMS_NAMESPACE
import org.openforis.collectone.core.forms.serialization.XML_NAMESPACE
import org.openforis.collectone.core.forms.serialization.xml.XmlElement
import org.openforis.collectone.proto.forms.ActionDef
import org.openforis.collectone.proto.forms.ActionType
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.EntityDeclaration
import org.openforis.collectone.proto.forms.EntityPropertyMapping
import org.openforis.collectone.proto.forms.EntitySyncMetadata
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.ForeignAttribute
import org.openforis.collectone.proto.forms.LanguageTranslation
import org.openforis.collectone.proto.forms.LocalizedString
import org.openforis.collectone.proto.forms.MediaRef
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.RecordNodeList
import org.openforis.collectone.proto.forms.SecondaryInstance
import org.openforis.collectone.proto.forms.SubmissionConfig
import org.openforis.collectone.proto.forms.TranslationCatalog
import org.openforis.collectone.proto.forms.TypedValue
import org.openforis.collectone.proto.forms.TypedValueList

/**
 * Parses the `<model>` of an XForms document: instances, bindings, itext translations, actions,
 * entity declarations, and the submission element.
 */
internal object XFormsModelParser {
  internal data class ParsedInstanceTree(
    val schemaFields: List<FieldDefinition>,
    val defaultNode: RecordNode,
  )

  internal fun parseSecondaryInstance(el: XmlElement): SecondaryInstance {
    val id = el.attr("id") ?: ""
    val src = el.attr("src") ?: ""
    val rootEl = el.childElements.firstOrNull() ?: return SecondaryInstance(id = id, uri = src)
    val itemElements = rootEl.childElements
    if (itemElements.isEmpty()) {
      return SecondaryInstance(
        id = id,
        uri = src,
        root_name = if (rootEl.localName == "root") "" else rootEl.localName,
      )
    }
    val hasNestedColumns = itemElements.any { it.childElements.isNotEmpty() }
    return if (hasNestedColumns) {
      val firstItemName = itemElements.first().localName
      val rows = itemElements.mapNotNull { itemEl ->
        if (itemEl.childElements.isEmpty()) {
          null
        } else {
          RecordNode(
            fields =
              itemEl.childElements.associate { colEl ->
                colEl.localName to
                  FieldValue(scalar_value = TypedValue(string_value = colEl.textContent.trim()))
              }
          )
        }
      }
      SecondaryInstance(
        id = id,
        uri = src,
        root_name = if (rootEl.localName == "root") "" else rootEl.localName,
        item_name = if (firstItemName == "item") "" else firstItemName,
        rows = rows,
      )
    } else {
      val singleRow =
        RecordNode(
          fields =
            itemElements.associate { colEl ->
              colEl.localName to
                FieldValue(scalar_value = TypedValue(string_value = colEl.textContent.trim()))
            }
        )
      SecondaryInstance(
        id = id,
        uri = src,
        root_name = if (rootEl.localName == "root") "" else rootEl.localName,
        rows = listOf(singleRow),
      )
    }
  }

  internal fun parseTranslations(itextEl: XmlElement): TranslationCatalog =
    TranslationCatalog(
      languages = itextEl.childrenNamed("translation").map(::parseLanguageTranslation)
    )

  private fun parseLanguageTranslation(transEl: XmlElement): LanguageTranslation {
    val lang = transEl.attr("lang") ?: ""
    val isDefault =
      transEl.attr("default")?.let { it == "true()" || it == "true" || it == "" } ?: false
    val strings = buildMap {
      for (textEl in transEl.childrenNamed("text")) {
        val textId = textEl.attr("id") ?: continue
        put(textId, parseLocalizedString(textEl))
      }
    }
    return LanguageTranslation(language = lang, is_default = isDefault, strings = strings)
  }

  private fun parseLocalizedString(textEl: XmlElement): LocalizedString {
    val valuesByForm =
      textEl.childrenNamed("value").associate { valEl ->
        (valEl.attr("form") ?: "") to valEl.textContent.trim()
      }
    val imageUri = valuesByForm["image"] ?: ""
    val bigImageUri = valuesByForm["big-image"] ?: ""
    val audioUri = valuesByForm["audio"] ?: ""
    val videoUri = valuesByForm["video"] ?: ""
    val media =
      if (listOf(imageUri, bigImageUri, audioUri, videoUri).any { it.isNotEmpty() }) {
        MediaRef(
          image_uri = imageUri,
          big_image_uri = bigImageUri,
          audio_uri = audioUri,
          video_uri = videoUri,
        )
      } else null
    return LocalizedString(
      value_ = valuesByForm[""] ?: "",
      short_value = valuesByForm["short"] ?: "",
      guidance_value = valuesByForm["guidance"] ?: "",
      media = media,
    )
  }

  internal fun parseSubmissionConfig(subEl: XmlElement): SubmissionConfig {
    val actionUrl = subEl.attr("action") ?: ""
    val method = subEl.attr("method") ?: ""
    val base64Key = subEl.attr("base64RsaPublicKey") ?: ""
    val autoSend =
      XFormsParseRules.parseBoolAttr(subEl.attr("auto-send") ?: subEl.attr("orx:auto-send"))
    val autoDelete =
      XFormsParseRules.parseBoolAttr(subEl.attr("auto-delete") ?: subEl.attr("orx:auto-delete"))
    val clientEditable =
      XFormsParseRules.parseBoolAttr(
        subEl.attr("client-editable") ?: subEl.attr("odk:client-editable")
      )

    return SubmissionConfig(
      action_url = actionUrl,
      method = method,
      base64_rsa_public_key = base64Key,
      auto_send = autoSend,
      auto_delete = autoDelete,
      client_editable = clientEditable,
    )
  }

  internal fun parseFieldBinding(
    rawBindEl: XmlElement,
    rootName: String,
    inheritedNamespaces: Map<String, String>,
  ): FieldBinding {
    val foreignAttributes =
      extractForeignAttributes(
        rawBindEl,
        inheritedNamespaces + inScopeNamespaces(listOf(rawBindEl)),
      )
    // Hide foreign attributes from the modeled lookups below: XmlElement.attr() falls back to
    // matching by local name, so e.g. `acme:required` would otherwise be read as `required`.
    val foreignNames = foreignAttributes.map { it.qualified_name }.toSet()
    val bindEl =
      rawBindEl.copy(attributes = rawBindEl.attributes.filterKeys { it !in foreignNames })
    val rawNodeset = bindEl.firstAttr("nodeset", "ref")
    val rawReadOnly = bindEl.attr("readonly")?.trim().orEmpty()
    val readOnly = XFormsParseRules.parseBoolExpr(rawReadOnly)
    val readOnlyExpr =
      if (
        !readOnly && rawReadOnly.isNotEmpty() && !XFormsParseRules.isStaticFalseExpr(rawReadOnly)
      ) {
        rawReadOnly
      } else {
        ""
      }

    return FieldBinding(
      field_path = XFormsParseRules.stripRootPrefix(rawNodeset, rootName),
      type = XFormsParseRules.mapXFormsTypeToDataType(bindEl.firstAttr("type")),
      read_only = readOnly,
      read_only_expression = readOnlyExpr,
      relevant_expression = bindEl.firstAttr("relevant"),
      calculate_expression = bindEl.firstAttr("calculate"),
      constraint_expression = bindEl.firstAttr("constraint"),
      required_expression = bindEl.firstAttr("required"),
      constraint_message = bindEl.firstAttr("constraintMsg", "jr:constraintMsg"),
      required_message = bindEl.firstAttr("requiredMsg", "jr:requiredMsg"),
      sms_tag = bindEl.firstAttr("smsTag", "jr:smsTag", "tag", "jr:tag", "odk:tag"),
      entity_saveto = bindEl.firstAttr("saveto", "entities:saveto"),
      max_pixels = bindEl.firstAttr("max-pixels", "orx:max-pixels").toIntOrNull() ?: 0,
      preload = XFormsParseRules.mapPreloadType(bindEl.firstAttr("preload", "jr:preload")),
      preload_param = bindEl.firstAttr("preloadParams", "jr:preloadParams"),
      foreign_attributes = foreignAttributes,
    )
  }

  private fun XmlElement.firstAttr(vararg names: String): String =
    names.firstNotNullOfOrNull { attr(it) } ?: ""

  /**
   * Collects the `xmlns:<prefix>` declarations on [path] (outermost element first), with inner
   * declarations overriding outer ones (Namespaces in XML 1.0, section 6.1: scoping).
   */
  internal fun inScopeNamespaces(path: List<XmlElement>): Map<String, String> = buildMap {
    for (el in path) {
      for ((name, value) in el.attributes) {
        if (name.startsWith("xmlns:")) put(name.removePrefix("xmlns:"), value)
      }
    }
  }

  /**
   * Unprefixed `<bind>` attributes consumed directly by ProtoForms (`indexBindNodesets` and
   * [parseFieldBinding]). Any other unprefixed attribute on `<bind>` (for example `saveIncomplete`)
   * is preserved in `FieldBinding.foreign_attributes` with an empty `namespace_uri`.
   */
  private val MODELED_UNPREFIXED_BIND_ATTRS: Set<String> =
    setOf(
      "id",
      "nodeset",
      "ref",
      "type",
      "readonly",
      "relevant",
      "calculate",
      "constraint",
      "required",
      "constraintMsg",
      "requiredMsg",
      "smsTag",
      "tag",
      "saveto",
      "max-pixels",
      "preload",
      "preloadParams",
    )

  /**
   * Unprefixed `<model>` attributes consumed directly by ProtoForms (`xforms_version` and
   * `entities_version`).
   */
  internal val MODELED_UNPREFIXED_MODEL_ATTRS: Set<String> =
    setOf("xforms-version", "entities-version")

  internal fun parseModelVersionAttr(
    modelEl: XmlElement,
    namespaces: Map<String, String>,
    targetNamespace: String,
    localName: String,
  ): String {
    var namespacedValue: String? = null
    var unprefixedValue: String? = null
    for ((name, value) in modelEl.attributes) {
      if (name.substringAfter(':') != localName) continue
      val prefix = name.substringBefore(':', missingDelimiterValue = "")
      if (prefix.isEmpty()) {
        unprefixedValue = value
      } else {
        val uri = namespaces[prefix] ?: CONVENTIONAL_XFORMS_PREFIXES[prefix] ?: ""
        if (uri == targetNamespace) {
          namespacedValue = value
        }
      }
    }
    return (namespacedValue ?: unprefixedValue)?.trim().orEmpty()
  }

  internal fun parseModelXFormsVersion(
    modelEl: XmlElement,
    namespaces: Map<String, String>,
  ): String =
    parseModelVersionAttr(
      modelEl = modelEl,
      namespaces = namespaces,
      targetNamespace = ODK_XFORMS_NAMESPACE,
      localName = "xforms-version",
    )

  internal fun parseModelEntitiesVersion(
    modelEl: XmlElement,
    namespaces: Map<String, String>,
  ): String =
    parseModelVersionAttr(
      modelEl = modelEl,
      namespaces = namespaces,
      targetNamespace = ODK_ENTITIES_NAMESPACE,
      localName = "entities-version",
    )

  /**
   * Returns [element]'s unmodeled attributes in document order so they round-trip as
   * `foreign_attributes` (e.g. `collectone:concept`, see
   * `docs/technical/model/library/01-concepts.md`, "Linking Form Fields", and unprefixed unknown
   * attributes such as `saveIncomplete` or `rows`).
   *
   * Not preserved here:
   * - Modeled unprefixed attributes in [modeledUnprefixedAttrs], which are read into typed fields.
   * - Namespace declarations (`xmlns`, `xmlns:*`). The serializer re-declares the namespaces it
   *   needs on the root element.
   * - Attributes in [MODELED_XFORMS_NAMESPACES] (XForms, `jr`, `odk`, `orx`, `entities`, `h`, `ev`,
   *   `xsd`), including ones the parser doesn't read: those namespaces are part of the ODK XForms
   *   surface that ProtoForms owns.
   * - Undeclared [CONVENTIONAL_XFORMS_PREFIXES] (e.g. `jr:` without `xmlns:jr`), treated as their
   *   conventional namespace.
   *
   * Unprefixed unknown attributes (Namespaces in XML 1.0, section 6.2: in no namespace) and any
   * other prefix without an in-scope declaration are preserved with an empty `namespace_uri` and
   * re-emitted as written, without a declaration.
   */
  internal fun extractForeignAttributes(
    element: XmlElement,
    namespaces: Map<String, String>,
    modeledUnprefixedAttrs: Set<String> = MODELED_UNPREFIXED_BIND_ATTRS,
  ): List<ForeignAttribute> =
    element.attributes.entries.mapNotNull { (name, value) ->
      toForeignAttribute(name, value, namespaces, modeledUnprefixedAttrs)
    }

  private fun toForeignAttribute(
    name: String,
    value: String,
    namespaces: Map<String, String>,
    modeledUnprefixedAttrs: Set<String>,
  ): ForeignAttribute? {
    if (name == "xmlns" || name.startsWith("xmlns:")) return null
    val prefix = name.substringBefore(':', missingDelimiterValue = "")
    val namespaceUri =
      when (prefix) {
        "" -> ""
        "xml" -> XML_NAMESPACE
        else -> namespaces[prefix] ?: CONVENTIONAL_XFORMS_PREFIXES[prefix] ?: ""
      }
    val isModeled =
      (prefix.isEmpty() && name in modeledUnprefixedAttrs) ||
        namespaceUri in MODELED_XFORMS_NAMESPACES
    return if (isModeled) {
      null
    } else {
      ForeignAttribute(namespace_uri = namespaceUri, qualified_name = name, value_ = value)
    }
  }

  internal fun parseActionDef(
    actionEl: XmlElement,
    rootName: String,
    enclosingPath: String = "",
    bindIdToNodeset: Map<String, String> = emptyMap(),
  ): ActionDef {
    val eventStr = actionEl.attr("event") ?: actionEl.attr("ev:event") ?: ""
    val events =
      eventStr
        .split(XFormsParseRules.WHITESPACE_REGEX)
        .filter { it.isNotEmpty() }
        .mapNotNull { XFormsParseRules.mapEventType(it) }
    val rawRef =
      actionEl.attr("ref")
        ?: actionEl.attr("target")
        ?: actionEl.attr("bind")?.let { bindIdToNodeset[it] }
        ?: ""
    val targetField = XFormsParseRules.resolveNodeFullPath(rawRef, rootName, enclosingPath)

    return when (actionEl.localName) {
      "setgeopoint" ->
        ActionDef(
          events = events,
          type = ActionType.ACTION_TYPE_SET_GEOPOINT,
          target_field = targetField,
        )
      else -> {
        val valueExpr = actionEl.attr("value") ?: ""
        val textVal = actionEl.textContent
        val literal =
          if (valueExpr.isEmpty() && textVal.isNotEmpty()) {
            TypedValue(string_value = textVal)
          } else {
            null
          }
        ActionDef(
          events = events,
          type = ActionType.ACTION_TYPE_SET_VALUE,
          target_field = targetField,
          value_expression = if (literal != null) null else valueExpr.ifEmpty { null },
          literal_value = literal,
        )
      }
    }
  }

  internal fun parseEntityDeclarations(
    metaEl: XmlElement?,
    bindings: List<FieldBinding>,
  ): List<EntityDeclaration> {
    val entityEl = metaEl?.firstChildNamed("entity") ?: return emptyList()
    val dataset = entityEl.attr("dataset") ?: ""
    val idExpr = entityEl.attr("id") ?: ""
    val createCond = entityEl.attr("create") ?: ""
    val updateCond = entityEl.attr("update") ?: ""
    val baseVer = entityEl.attr("baseVersion") ?: ""
    val trunkVer = entityEl.attr("trunkVersion") ?: ""
    val branchId = entityEl.attr("branchId") ?: ""
    val labelExpr = entityEl.firstChildNamed("label")?.textContent?.trim() ?: ""

    val syncMeta =
      if (baseVer.isNotEmpty() || trunkVer.isNotEmpty() || branchId.isNotEmpty()) {
        EntitySyncMetadata(
          base_version_expression = baseVer,
          trunk_version_expression = trunkVer,
          branch_id_expression = branchId,
        )
      } else {
        null
      }

    val mappings =
      bindings
        .filter { it.entity_saveto.isNotEmpty() }
        .map {
          EntityPropertyMapping(
            entity_property = it.entity_saveto,
            source_field_path = it.field_path,
          )
        }

    return listOf(
      EntityDeclaration(
        dataset = dataset,
        entity_id_expression = idExpr,
        label_expression = labelExpr,
        create_condition = createCond,
        update_condition = updateCond,
        sync_metadata = syncMeta,
        property_mappings = mappings,
      )
    )
  }

  internal fun parsePrimaryInstanceTree(
    parentEl: XmlElement,
    parentPath: String,
    bindingTypeMap: Map<String, DataType>,
    repeatPaths: Set<String>,
  ): ParsedInstanceTree {
    val fields = mutableListOf<FieldDefinition>()
    val defaultMap = linkedMapOf<String, FieldValue>()

    // Group child elements by localName to handle repeated elements and template nodes
    val groupedChildren =
      parentEl.childElements.filter { it.localName != "meta" }.groupBy { it.localName }

    for ((fieldName, elements) in groupedChildren) {
      val currentPath = if (parentPath.isEmpty()) fieldName else "$parentPath/$fieldName"
      val hasTemplate = elements.any(::isTemplateElement)
      val isRepeat = hasTemplate || elements.size > 1 || currentPath in repeatPaths
      val hasNestedElements = elements.any { it.childElements.isNotEmpty() }
      val boundType = bindingTypeMap[currentPath] ?: DataType.DATA_TYPE_UNSPECIFIED

      val (fieldDef, defaultVal) =
        if (hasNestedElements || (isRepeat && boundType == DataType.DATA_TYPE_UNSPECIFIED)) {
          parseCompositePrimaryField(
            fieldName,
            currentPath,
            elements,
            hasTemplate,
            isRepeat,
            bindingTypeMap,
            repeatPaths,
          )
        } else {
          parseScalarPrimaryField(fieldName, elements, boundType, isRepeat)
        }
      fields.add(fieldDef)
      if (defaultVal != null) defaultMap[fieldName] = defaultVal
    }

    return ParsedInstanceTree(schemaFields = fields, defaultNode = RecordNode(fields = defaultMap))
  }

  private fun isTemplateElement(el: XmlElement): Boolean =
    el.attr("template") != null || el.attr("jr:template") != null

  private fun parseCompositePrimaryField(
    fieldName: String,
    currentPath: String,
    elements: List<XmlElement>,
    hasTemplate: Boolean,
    isRepeat: Boolean,
    bindingTypeMap: Map<String, DataType>,
    repeatPaths: Set<String>,
  ): Pair<FieldDefinition, FieldValue?> {
    // Merge schema across all occurrences of this group/repeat
    val nestedFieldsMap = linkedMapOf<String, FieldDefinition>()
    val repeatNodes = mutableListOf<RecordNode>()
    val keepEmptyNode = hasTemplate || elements.size > 1

    for (el in elements) {
      val childParsed = parsePrimaryInstanceTree(el, currentPath, bindingTypeMap, repeatPaths)
      for (cd in childParsed.schemaFields) {
        nestedFieldsMap.putIfAbsentCompat(cd.name, cd)
      }
      if (
        !isTemplateElement(el) && (keepEmptyNode || childParsed.defaultNode.fields.isNotEmpty())
      ) {
        repeatNodes.add(childParsed.defaultNode)
      }
    }

    val fieldDef =
      FieldDefinition(
        name = fieldName,
        type = DataType.DATA_TYPE_MESSAGE,
        is_repeated = isRepeat,
        fields = nestedFieldsMap.values.toList(),
      )
    val defaultVal =
      when {
        repeatNodes.isEmpty() -> null
        isRepeat -> FieldValue(repeat_value = RecordNodeList(nodes = repeatNodes))
        else -> FieldValue(node_value = repeatNodes.first())
      }
    return fieldDef to defaultVal
  }

  private fun parseScalarPrimaryField(
    fieldName: String,
    elements: List<XmlElement>,
    boundType: DataType,
    isRepeat: Boolean,
  ): Pair<FieldDefinition, FieldValue?> {
    val effectiveType =
      if (boundType != DataType.DATA_TYPE_UNSPECIFIED) boundType else DataType.DATA_TYPE_STRING
    val fieldDef = FieldDefinition(name = fieldName, type = effectiveType, is_repeated = isRepeat)
    val firstText = elements.firstOrNull { !isTemplateElement(it) }?.textContent?.trim() ?: ""
    val defaultVal =
      when {
        firstText.isEmpty() -> null
        effectiveType == DataType.DATA_TYPE_SELECT_MULTIPLE -> {
          val listValues =
            firstText
              .split(XFormsParseRules.WHITESPACE_REGEX)
              .filter { it.isNotEmpty() }
              .map { TypedValue(string_value = it) }
          FieldValue(list_value = TypedValueList(values = listValues))
        }
        else ->
          FieldValue(scalar_value = XFormsLiteralParser.parseTypedLiteral(firstText, effectiveType))
      }
    return fieldDef to defaultVal
  }

  private fun <K, V> MutableMap<K, V>.putIfAbsentCompat(key: K, value: V) {
    if (key !in this) this[key] = value
  }
}
