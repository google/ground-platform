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

import openforis.collectone.v1.forms.ActionDef
import openforis.collectone.v1.forms.ActionType
import openforis.collectone.v1.forms.DataType
import openforis.collectone.v1.forms.EntityDeclaration
import openforis.collectone.v1.forms.EntityPropertyMapping
import openforis.collectone.v1.forms.EntitySyncMetadata
import openforis.collectone.v1.forms.FieldBinding
import openforis.collectone.v1.forms.FieldDefinition
import openforis.collectone.v1.forms.FieldValue
import openforis.collectone.v1.forms.ForeignAttribute
import openforis.collectone.v1.forms.LanguageTranslation
import openforis.collectone.v1.forms.LocalizedString
import openforis.collectone.v1.forms.MediaRef
import openforis.collectone.v1.forms.RecordNode
import openforis.collectone.v1.forms.RecordNodeList
import openforis.collectone.v1.forms.SecondaryInstance
import openforis.collectone.v1.forms.SubmissionConfig
import openforis.collectone.v1.forms.TranslationCatalog
import openforis.collectone.v1.forms.TypedValue
import openforis.collectone.v1.forms.TypedValueList
import org.openforis.collectone.core.forms.serialization.CONVENTIONAL_XFORMS_PREFIXES
import org.openforis.collectone.core.forms.serialization.MODELED_XFORMS_NAMESPACES
import org.openforis.collectone.core.forms.serialization.XML_NAMESPACE
import org.openforis.collectone.core.forms.serialization.xml.XmlElement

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

  internal fun parseTranslations(itextEl: XmlElement): TranslationCatalog {
    val languages =
      itextEl.childrenNamed("translation").map { transEl ->
        val lang = transEl.attr("lang") ?: ""
        val isDefault =
          transEl.attr("default")?.let { it == "true()" || it == "true" || it == "" } ?: false
        val strings = buildMap {
          for (textEl in transEl.childrenNamed("text")) {
            val textId = textEl.attr("id") ?: continue
            val valuesByForm =
              textEl.childrenNamed("value").associate { valEl ->
                (valEl.attr("form") ?: "") to valEl.textContent.trim()
              }
            val defaultVal = valuesByForm[""] ?: ""
            val shortVal = valuesByForm["short"] ?: ""
            val guidanceVal = valuesByForm["guidance"] ?: ""
            val imageUri = valuesByForm["image"] ?: ""
            val bigImageUri = valuesByForm["big-image"] ?: ""
            val audioUri = valuesByForm["audio"] ?: ""
            val videoUri = valuesByForm["video"] ?: ""

            val hasMedia =
              imageUri.isNotEmpty() ||
                bigImageUri.isNotEmpty() ||
                audioUri.isNotEmpty() ||
                videoUri.isNotEmpty()
            val media =
              if (hasMedia) {
                MediaRef(
                  image_uri = imageUri,
                  big_image_uri = bigImageUri,
                  audio_uri = audioUri,
                  video_uri = videoUri,
                )
              } else {
                null
              }

            put(
              textId,
              LocalizedString(
                value_ = defaultVal,
                short_value = shortVal,
                guidance_value = guidanceVal,
                media = media,
              ),
            )
          }
        }

        LanguageTranslation(language = lang, is_default = isDefault, strings = strings)
      }
    return TranslationCatalog(languages = languages)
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
    val rawNodeset = bindEl.attr("nodeset") ?: bindEl.attr("ref") ?: ""
    val fieldPath = XFormsParseRules.stripRootPrefix(rawNodeset, rootName)
    val typeStr = bindEl.attr("type") ?: ""
    val dataType = XFormsParseRules.mapXFormsTypeToDataType(typeStr)
    val rawReadOnly = bindEl.attr("readonly")?.trim() ?: ""
    val readOnly = XFormsParseRules.parseBoolExpr(rawReadOnly)
    val readOnlyExpr =
      if (
        !readOnly && rawReadOnly.isNotEmpty() && !XFormsParseRules.isStaticFalseExpr(rawReadOnly)
      ) {
        rawReadOnly
      } else {
        ""
      }
    val relevantExpr = bindEl.attr("relevant") ?: ""
    val calculateExpr = bindEl.attr("calculate") ?: ""
    val constraintExpr = bindEl.attr("constraint") ?: ""
    val requiredExpr = bindEl.attr("required") ?: ""
    val constraintMsg = bindEl.attr("constraintMsg") ?: bindEl.attr("jr:constraintMsg") ?: ""
    val requiredMsg = bindEl.attr("requiredMsg") ?: bindEl.attr("jr:requiredMsg") ?: ""
    val smsTag =
      bindEl.attr("smsTag")
        ?: bindEl.attr("jr:smsTag")
        ?: bindEl.attr("tag")
        ?: bindEl.attr("jr:tag")
        ?: bindEl.attr("odk:tag")
        ?: ""
    val entitySaveTo = bindEl.attr("saveto") ?: bindEl.attr("entities:saveto") ?: ""
    val maxPixels = (bindEl.attr("max-pixels") ?: bindEl.attr("orx:max-pixels"))?.toIntOrNull() ?: 0
    val preloadStr = bindEl.attr("preload") ?: bindEl.attr("jr:preload") ?: ""
    val preloadType = XFormsParseRules.mapPreloadType(preloadStr)
    val preloadParam = bindEl.attr("preloadParams") ?: bindEl.attr("jr:preloadParams") ?: ""

    return FieldBinding(
      field_path = fieldPath,
      type = dataType,
      read_only = readOnly,
      read_only_expression = readOnlyExpr,
      relevant_expression = relevantExpr,
      calculate_expression = calculateExpr,
      constraint_expression = constraintExpr,
      required_expression = requiredExpr,
      constraint_message = constraintMsg,
      required_message = requiredMsg,
      sms_tag = smsTag,
      entity_saveto = entitySaveTo,
      max_pixels = maxPixels,
      preload = preloadType,
      preload_param = preloadParam,
      foreign_attributes = foreignAttributes,
    )
  }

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
   * Returns [bindEl]'s unmodeled attributes in document order so they round-trip as
   * `FieldBinding.foreign_attributes` (e.g. `collectone:concept`, see
   * `docs/technical/model/library/01-concepts.md`, "Linking Form Fields", and unprefixed unknown
   * attributes such as `saveIncomplete`).
   *
   * Not preserved here:
   * - Modeled unprefixed attributes in [MODELED_UNPREFIXED_BIND_ATTRS] (`nodeset`, `type`,
   *   `required`, ...), which are read into typed `FieldBinding` fields.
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
  private fun extractForeignAttributes(
    bindEl: XmlElement,
    namespaces: Map<String, String>,
  ): List<ForeignAttribute> =
    bindEl.attributes.entries.mapNotNull { (name, value) ->
      toForeignAttribute(name, value, namespaces)
    }

  private fun toForeignAttribute(
    name: String,
    value: String,
    namespaces: Map<String, String>,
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
      (prefix.isEmpty() && name in MODELED_UNPREFIXED_BIND_ATTRS) ||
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
          type = ActionType.ACTION_SET_GEOPOINT,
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
          type = ActionType.ACTION_SET_VALUE,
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
      val hasTemplate = elements.any {
        it.attr("template") != null || it.attr("jr:template") != null
      }
      val isRepeat = hasTemplate || elements.size > 1 || currentPath in repeatPaths
      val hasNestedElements = elements.any { it.childElements.isNotEmpty() }
      val boundType = bindingTypeMap[currentPath] ?: DataType.DATA_TYPE_UNSPECIFIED

      if (hasNestedElements || (isRepeat && boundType == DataType.DATA_TYPE_UNSPECIFIED)) {
        // Merge schema across all occurrences of this group/repeat
        val nestedFieldsMap = linkedMapOf<String, FieldDefinition>()
        val repeatNodes = mutableListOf<RecordNode>()

        for (el in elements) {
          val isTemplateNode = el.attr("template") != null || el.attr("jr:template") != null
          val childParsed =
            parsePrimaryInstanceTree(
              parentEl = el,
              parentPath = currentPath,
              bindingTypeMap = bindingTypeMap,
              repeatPaths = repeatPaths,
            )
          for (cd in childParsed.schemaFields) {
            if (cd.name !in nestedFieldsMap) {
              nestedFieldsMap[cd.name] = cd
            }
          }
          if (
            !isTemplateNode &&
              (hasTemplate || elements.size > 1 || childParsed.defaultNode.fields.isNotEmpty())
          ) {
            repeatNodes.add(childParsed.defaultNode)
          }
        }

        fields.add(
          FieldDefinition(
            name = fieldName,
            type = DataType.TYPE_MESSAGE,
            is_repeated = isRepeat,
            fields = nestedFieldsMap.values.toList(),
          )
        )

        if (isRepeat && repeatNodes.isNotEmpty()) {
          defaultMap[fieldName] = FieldValue(repeat_value = RecordNodeList(nodes = repeatNodes))
        } else if (!isRepeat && repeatNodes.isNotEmpty()) {
          defaultMap[fieldName] = FieldValue(node_value = repeatNodes.first())
        }
      } else {
        val effectiveType =
          if (boundType != DataType.DATA_TYPE_UNSPECIFIED) {
            boundType
          } else {
            DataType.TYPE_STRING
          }

        fields.add(FieldDefinition(name = fieldName, type = effectiveType, is_repeated = isRepeat))

        val nonTemplateEls = elements.filter {
          it.attr("template") == null && it.attr("jr:template") == null
        }
        val firstText = nonTemplateEls.firstOrNull()?.textContent?.trim() ?: ""
        if (firstText.isNotEmpty()) {
          if (effectiveType == DataType.TYPE_SELECT_MULTIPLE) {
            val listValues =
              firstText
                .split(XFormsParseRules.WHITESPACE_REGEX)
                .filter { it.isNotEmpty() }
                .map { TypedValue(string_value = it) }
            defaultMap[fieldName] = FieldValue(list_value = TypedValueList(values = listValues))
          } else {
            val typedVal = XFormsLiteralParser.parseTypedLiteral(firstText, effectiveType)
            defaultMap[fieldName] = FieldValue(scalar_value = typedVal)
          }
        }
      }
    }

    return ParsedInstanceTree(schemaFields = fields, defaultNode = RecordNode(fields = defaultMap))
  }
}
