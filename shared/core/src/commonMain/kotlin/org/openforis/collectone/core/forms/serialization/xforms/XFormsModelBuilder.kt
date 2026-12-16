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
import org.openforis.collectone.core.forms.serialization.xml.XmlNode
import org.openforis.collectone.core.forms.serialization.xml.XmlText
import org.openforis.collectone.proto.forms.ActionDef
import org.openforis.collectone.proto.forms.ActionType
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.EntityDeclaration
import org.openforis.collectone.proto.forms.EventType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.ForeignAttribute
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.PreloadType
import org.openforis.collectone.proto.forms.SecondaryInstance
import org.openforis.collectone.proto.forms.SubmissionConfig
import org.openforis.collectone.proto.forms.TranslationCatalog

/**
 * Builds the `<h:head>` of an XForms document: the model's instances, itext translations,
 * submission element, binds, and actions.
 */
internal object XFormsModelBuilder {
  /**
   * Assigns the prefixes under which `FieldBinding.foreign_attributes` are re-emitted, and collects
   * the `xmlns:<prefix>` declarations they need on the root element.
   *
   * Each attribute keeps the prefix of its `qualified_name` when that prefix is free or already
   * bound to the same namespace URI (so each distinct prefix→URI pair is declared once). When the
   * prefix is already bound to a *different* URI (by a standard XForms declaration or an earlier
   * foreign attribute), the first binding wins and the later one is renamed deterministically to
   * the first of `<prefix>2`, `<prefix>3`, ... that is free or already bound to the same URI; an
   * empty or `xmlns` prefix uses the base `ns` (`ns1`, `ns2`, ...). Renaming preserves meaning
   * (Namespaces in XML 1.0, section 4: an attribute's expanded name is its namespace URI plus local
   * name), so the re-parsed `qualified_name` changes but the attribute does not; a second round
   * trip is stable.
   *
   * Attributes with an empty `namespace_uri` (undeclared prefix in the source document) and the
   * reserved `xml` prefix are emitted as written, without a declaration.
   */
  internal class ForeignNamespaceDeclarations(standardPrefixes: Map<String, String>) {
    private val boundPrefixes = LinkedHashMap(standardPrefixes)
    private val assignedPrefixes = mutableMapOf<Pair<String, String>, String>()

    /** Declarations added for foreign attributes (prefix → URI), in first-use order. */
    val addedDeclarations = LinkedHashMap<String, String>()

    /** Returns the qualified name under which [attr] is emitted. */
    fun qualifiedName(attr: ForeignAttribute): String {
      val uri = attr.namespace_uri
      val prefix = attr.qualified_name.substringBefore(':', missingDelimiterValue = "")
      if (uri.isEmpty() || prefix == "xml") return attr.qualified_name
      val localName = attr.qualified_name.substringAfter(':')
      val assigned = assignedPrefixes.getOrPut(prefix to uri) { assignPrefix(prefix, uri) }
      return "$assigned:$localName"
    }

    /** Declares [prefix] -> [uri] on the root element when [prefix] is not already bound. */
    fun declareNamespace(prefix: String, uri: String) {
      if (uri.isEmpty() || !isDeclarablePrefix(prefix)) return
      tryClaimPrefix(prefix, uri)
    }

    private fun isDeclarablePrefix(prefix: String): Boolean =
      prefix.isNotEmpty() && prefix != "xml" && prefix != "xmlns"

    private fun assignPrefix(prefix: String, uri: String): String {
      val usable = prefix.isNotEmpty() && prefix != "xmlns"
      if (usable) {
        tryClaimPrefix(prefix, uri)?.let {
          return it
        }
      }
      val base = if (usable) prefix else "ns"
      var suffix = if (usable) 2 else 1
      while (true) {
        tryClaimPrefix("$base$suffix", uri)?.let {
          return it
        }
        suffix++
      }
    }

    private fun tryClaimPrefix(candidate: String, uri: String): String? =
      when (boundPrefixes[candidate]) {
        uri -> candidate
        null -> declare(candidate, uri)
        else -> null
      }

    private fun declare(prefix: String, uri: String): String {
      boundPrefixes[prefix] = uri
      addedDeclarations[prefix] = uri
      return prefix
    }
  }

  internal fun buildHeadElement(
    formDef: FormDef,
    rootName: String,
    foreignNamespaces: ForeignNamespaceDeclarations,
  ): XmlElement {
    val titleEl =
      XmlElement(
        name = "h:title",
        children = if (formDef.title.isNotEmpty()) listOf(XmlText(formDef.title)) else emptyList(),
      )
    val modelEl = buildModelElement(formDef, rootName, foreignNamespaces)
    return XmlElement(name = "h:head", children = listOf(titleEl, modelEl))
  }

  private fun buildModelElement(
    formDef: FormDef,
    rootName: String,
    foreignNamespaces: ForeignNamespaceDeclarations,
  ): XmlElement {
    val model = formDef.model
    val modelChildren = buildList {
      // 1. Primary instance
      add(buildPrimaryInstanceElement(formDef, rootName))

      // 2. Secondary instances
      for (sec in model?.secondary_instances ?: emptyList()) {
        add(buildSecondaryInstanceElement(sec))
      }

      // 3. Translations (<itext>)
      model?.translations?.let { catalog ->
        if (catalog.languages.isNotEmpty()) {
          add(buildItextElement(catalog, formDef.default_language))
        }
      }

      // 4. Submission configuration (<submission>)
      model?.submission?.let { sub -> add(buildSubmissionElement(sub)) }

      // 5. Bindings (<bind>)
      for (binding in model?.bindings ?: emptyList()) {
        add(buildBindElement(binding, rootName, foreignNamespaces))
      }

      // 6. Model actions (<setvalue>, <odk:setgeopoint>)
      for (action in model?.actions ?: emptyList()) {
        add(buildActionElement(action, rootName))
      }
    }

    val modelAttrs = buildMap {
      put(
        "odk:xforms-version",
        model?.xforms_version?.ifEmpty { DEFAULT_XFORMS_VERSION } ?: DEFAULT_XFORMS_VERSION,
      )
      if (!model?.entities_version.isNullOrEmpty()) {
        put("entities:entities-version", model.entities_version)
      }
      for (attr in model?.foreign_attributes.orEmpty()) {
        put(foreignNamespaces.qualifiedName(attr), attr.value_)
      }
    }

    return XmlElement(name = "model", attributes = modelAttrs, children = modelChildren)
  }

  internal const val DEFAULT_XFORMS_VERSION = "1.0.0"

  private fun buildPrimaryInstanceElement(formDef: FormDef, rootName: String): XmlElement {
    val model = formDef.model
    val schema = model?.primary_instance?.record_schema
    val defaults = model?.primary_instance?.default_values

    val rootAttrs = buildMap {
      put("id", formDef.form_id.ifEmpty { rootName })
      if (formDef.version.isNotEmpty()) {
        put("version", formDef.version)
      }
      if (schema != null) {
        if (schema.sms_prefix.isNotEmpty()) {
          put("jr:prefix", schema.sms_prefix)
        }
        if (schema.sms_delimiter.isNotEmpty()) {
          put("jr:delimiter", schema.sms_delimiter)
        }
      }
    }

    val rootChildren = buildList {
      for (fieldDef in schema?.fields ?: emptyList()) {
        val defaultVal = defaults?.fields?.get(fieldDef.name)
        addAll(buildSchemaFieldElements(fieldDef, defaultVal))
      }

      // Build <meta> block if any meta bindings or entities exist
      val metaBindings =
        (model?.bindings ?: emptyList()).filter {
          it.field_path.startsWith("meta/") || it.field_path.startsWith("orx:meta/")
        }
      val entities = model?.entities ?: emptyList()
      if (metaBindings.isNotEmpty() || entities.isNotEmpty()) {
        add(buildMetaElement(metaBindings, entities))
      }
    }

    val dataRootEl = XmlElement(name = rootName, attributes = rootAttrs, children = rootChildren)
    return XmlElement(name = "instance", children = listOf(dataRootEl))
  }

  private fun buildSchemaFieldElements(
    fieldDef: FieldDefinition,
    defaultVal: FieldValue?,
  ): List<XmlElement> {
    if (fieldDef.is_repeated && fieldDef.type == DataType.DATA_TYPE_MESSAGE) {
      return buildList {
        // Emit jr:template="" node
        val templateChildren =
          fieldDef.fields.flatMap { childDef -> buildSchemaFieldElements(childDef, null) }
        add(
          XmlElement(
            name = fieldDef.name,
            attributes = mapOf("jr:template" to ""),
            children = templateChildren,
          )
        )
        // Emit any pre-populated default repeat nodes
        val repeatNodes = defaultVal?.repeat_value?.nodes ?: emptyList()
        for (node in repeatNodes) {
          val nodeChildren =
            fieldDef.fields.flatMap { childDef ->
              buildSchemaFieldElements(childDef, node.fields[childDef.name])
            }
          add(XmlElement(name = fieldDef.name, children = nodeChildren))
        }
      }
    } else if (fieldDef.type == DataType.DATA_TYPE_MESSAGE) {
      val nodeVal = defaultVal?.node_value
      val children =
        fieldDef.fields.flatMap { childDef ->
          buildSchemaFieldElements(childDef, nodeVal?.fields?.get(childDef.name))
        }
      return listOf(XmlElement(name = fieldDef.name, children = children))
    } else {
      val textStr = XFormsLiteralFormatter.formatFieldValue(defaultVal)
      val children = if (textStr.isNotEmpty()) listOf(XmlText(textStr)) else emptyList()
      return listOf(XmlElement(name = fieldDef.name, children = children))
    }
  }

  private fun buildMetaElement(
    metaBindings: List<FieldBinding>,
    entities: List<EntityDeclaration>,
  ): XmlElement {
    val metaChildren = mutableListOf<XmlNode>()
    metaChildren.addAll(buildMetaTagElements(metaBindings))
    for (entity in entities) {
      metaChildren.add(buildEntityElement(entity))
    }
    return XmlElement(name = "meta", children = metaChildren)
  }

  private fun buildMetaTagElements(metaBindings: List<FieldBinding>): List<XmlElement> {
    val elements = mutableListOf<XmlElement>()
    val addedTags = mutableSetOf<String>()
    for (binding in metaBindings) {
      val subName = binding.field_path.substringAfter("meta/")
      if (isStandardMetaTag(subName) && addedTags.add(subName)) {
        elements.add(XmlElement(name = subName))
      }
    }
    if ("instanceID" !in addedTags) {
      elements.add(0, XmlElement(name = "instanceID"))
    }
    return elements
  }

  private fun isStandardMetaTag(subName: String): Boolean =
    subName.isNotEmpty() && !subName.startsWith("entity") && !subName.startsWith("entities:entity")

  private fun buildEntityElement(entity: EntityDeclaration): XmlElement {
    val entityAttrs = buildMap {
      if (entity.dataset.isNotEmpty()) put("dataset", entity.dataset)
      if (entity.entity_id_expression.isNotEmpty()) put("id", entity.entity_id_expression)
      if (entity.create_condition.isNotEmpty()) put("create", entity.create_condition)
      if (entity.update_condition.isNotEmpty()) put("update", entity.update_condition)
      entity.sync_metadata?.let { sync ->
        if (sync.base_version_expression.isNotEmpty()) {
          put("baseVersion", sync.base_version_expression)
        }
        if (sync.trunk_version_expression.isNotEmpty()) {
          put("trunkVersion", sync.trunk_version_expression)
        }
        if (sync.branch_id_expression.isNotEmpty()) {
          put("branchId", sync.branch_id_expression)
        }
      }
    }
    val entityChildren =
      if (entity.label_expression.isNotEmpty()) {
        listOf(XmlElement(name = "label", children = listOf(XmlText(entity.label_expression))))
      } else {
        emptyList()
      }
    return XmlElement(name = "entity", attributes = entityAttrs, children = entityChildren)
  }

  private fun buildSecondaryInstanceElement(sec: SecondaryInstance): XmlElement {
    val attrs = buildMap {
      if (sec.id.isNotEmpty()) put("id", sec.id)
      if (sec.uri.isNotEmpty()) put("src", sec.uri)
    }
    val children =
      if (sec.rows.isNotEmpty() || sec.root_name.isNotEmpty()) {
        val rootTag = sec.root_name.ifEmpty { "root" }
        val itemTag = sec.item_name.ifEmpty { "item" }
        val itemElements =
          sec.rows.map { row ->
            val colElements =
              row.fields.map { (colName, fieldVal) ->
                val text = XFormsLiteralFormatter.formatFieldValue(fieldVal)
                XmlElement(
                  name = colName,
                  children = if (text.isNotEmpty()) listOf(XmlText(text)) else emptyList(),
                )
              }
            XmlElement(name = itemTag, children = colElements)
          }
        listOf(XmlElement(name = rootTag, children = itemElements))
      } else {
        emptyList()
      }
    return XmlElement(name = "instance", attributes = attrs, children = children)
  }

  // Flat field-by-field <itext> emitter mirroring LocalizedString and MediaRefs.
  @Suppress("CyclomaticComplexMethod")
  private fun buildItextElement(catalog: TranslationCatalog, defaultLang: String): XmlElement {
    val transElements =
      catalog.languages.map { lang ->
        val attrs = buildMap {
          put("lang", lang.language)
          if (lang.is_default || (defaultLang.isNotEmpty() && lang.language == defaultLang)) {
            put("default", "true()")
          }
        }

        val textElements =
          lang.strings.map { (textId, locStr) ->
            val valElements = buildList {
              val hasNoOtherForms =
                locStr.short_value.isEmpty() &&
                  locStr.guidance_value.isEmpty() &&
                  locStr.media == null
              if (locStr.value_.isNotEmpty() || hasNoOtherForms) {
                add(valueElement(locStr.value_))
              }
              if (locStr.short_value.isNotEmpty()) {
                add(valueElement(locStr.short_value, form = "short"))
              }
              if (locStr.guidance_value.isNotEmpty()) {
                add(valueElement(locStr.guidance_value, form = "guidance"))
              }
              locStr.media?.let { media ->
                if (media.image_uri.isNotEmpty()) add(valueElement(media.image_uri, form = "image"))
                if (media.big_image_uri.isNotEmpty()) {
                  add(valueElement(media.big_image_uri, form = "big-image"))
                }
                if (media.audio_uri.isNotEmpty()) add(valueElement(media.audio_uri, form = "audio"))
                if (media.video_uri.isNotEmpty()) add(valueElement(media.video_uri, form = "video"))
              }
            }
            XmlElement(name = "text", attributes = mapOf("id" to textId), children = valElements)
          }

        XmlElement(name = "translation", attributes = attrs, children = textElements)
      }
    return XmlElement(name = "itext", children = transElements)
  }

  private fun valueElement(text: String, form: String? = null): XmlElement =
    XmlElement(
      name = "value",
      attributes = if (form != null) mapOf("form" to form) else emptyMap(),
      children = listOf(XmlText(text)),
    )

  private fun buildSubmissionElement(sub: SubmissionConfig): XmlElement {
    val attrs = buildMap {
      if (sub.action_url.isNotEmpty()) put("action", sub.action_url)
      if (sub.method.isNotEmpty()) put("method", sub.method)
      if (sub.base64_rsa_public_key.isNotEmpty()) {
        put("base64RsaPublicKey", sub.base64_rsa_public_key)
      }
      if (sub.auto_send) put("orx:auto-send", "true")
      if (sub.auto_delete) put("orx:auto-delete", "true")
      if (sub.client_editable) put("odk:client-editable", "true")
    }
    return XmlElement(name = "submission", attributes = attrs)
  }

  // Flat field-by-field <bind> attribute emitter mirroring FieldBinding.
  @Suppress("CyclomaticComplexMethod")
  private fun buildBindElement(
    binding: FieldBinding,
    rootName: String,
    foreignNamespaces: ForeignNamespaceDeclarations,
  ): XmlElement {
    val cleanPath = binding.field_path.removePrefix("/")
    val attrs = buildMap {
      put("nodeset", "/$rootName/$cleanPath")

      val typeStr = mapDataTypeToXFormsType(binding.type)
      if (typeStr.isNotEmpty()) put("type", typeStr)

      if (binding.read_only_expression.isNotEmpty()) {
        put("readonly", binding.read_only_expression)
      } else if (binding.read_only) {
        put("readonly", "true()")
      }
      if (binding.required_expression.isNotEmpty()) put("required", binding.required_expression)
      if (binding.relevant_expression.isNotEmpty()) put("relevant", binding.relevant_expression)
      if (binding.constraint_expression.isNotEmpty()) {
        put("constraint", binding.constraint_expression)
      }
      if (binding.constraint_message.isNotEmpty()) {
        put("jr:constraintMsg", binding.constraint_message)
      }
      if (binding.required_message.isNotEmpty()) put("jr:requiredMsg", binding.required_message)
      if (binding.calculate_expression.isNotEmpty()) put("calculate", binding.calculate_expression)
      if (binding.preload != PreloadType.PRELOAD_TYPE_UNSPECIFIED) {
        put("jr:preload", mapPreloadTypeToString(binding.preload))
      }
      if (binding.preload_param.isNotEmpty()) put("jr:preloadParams", binding.preload_param)
      if (binding.max_pixels > 0) put("orx:max-pixels", binding.max_pixels.toString())
      if (binding.entity_saveto.isNotEmpty()) put("entities:saveto", binding.entity_saveto)
      if (binding.sms_tag.isNotEmpty()) put("jr:smsTag", binding.sms_tag)

      // Foreign-namespace attributes, after the modeled ones, in their original order. A foreign
      // attribute never replaces a modeled one (XML 1.0 section 3.1: attribute names are unique).
      for (attr in binding.foreign_attributes) {
        val name = foreignNamespaces.qualifiedName(attr)
        if (name !in this) put(name, attr.value_)
      }
    }

    return XmlElement(name = "bind", attributes = attrs)
  }

  internal fun buildActionElement(action: ActionDef, rootName: String): XmlElement {
    val eventStr = action.events.mapNotNull { mapEventTypeToString(it) }.joinToString(" ")
    val cleanTarget = action.target_field.removePrefix("/")
    val valueExpr = action.value_expression
    val attrs = buildMap {
      if (eventStr.isNotEmpty()) put("event", eventStr)
      put("ref", "/$rootName/$cleanTarget")
      if (action.type != ActionType.ACTION_TYPE_SET_GEOPOINT && !valueExpr.isNullOrEmpty()) {
        put("value", valueExpr)
      }
    }

    return when (action.type) {
      ActionType.ACTION_TYPE_SET_GEOPOINT ->
        XmlElement(name = "odk:setgeopoint", attributes = attrs)
      else -> {
        val children =
          if (valueExpr.isNullOrEmpty() && action.literal_value != null) {
            listOf(XmlText(XFormsLiteralFormatter.formatTypedValue(action.literal_value)))
          } else {
            emptyList()
          }
        XmlElement(name = "setvalue", attributes = attrs, children = children)
      }
    }
  }

  internal fun mapDataTypeToXFormsType(dataType: DataType): String =
    when (dataType) {
      DataType.DATA_TYPE_STRING -> "string"
      DataType.DATA_TYPE_INT32 -> "int"
      DataType.DATA_TYPE_INT64 -> "long"
      DataType.DATA_TYPE_DOUBLE -> "decimal"
      DataType.DATA_TYPE_BOOLEAN -> "boolean"
      DataType.DATA_TYPE_DATE -> "date"
      DataType.DATA_TYPE_TIME -> "time"
      DataType.DATA_TYPE_DATETIME -> "dateTime"
      DataType.DATA_TYPE_GEOPOINT -> "geopoint"
      DataType.DATA_TYPE_GEOTRACE -> "geotrace"
      DataType.DATA_TYPE_GEOSHAPE -> "geoshape"
      DataType.DATA_TYPE_BINARY -> "binary"
      DataType.DATA_TYPE_SELECT_ONE -> "string"
      DataType.DATA_TYPE_SELECT_MULTIPLE -> "string"
      else -> ""
    }

  private fun mapPreloadTypeToString(preload: PreloadType): String =
    when (preload) {
      PreloadType.PRELOAD_TYPE_TIMESTAMP -> "timestamp"
      PreloadType.PRELOAD_TYPE_DATE -> "date"
      PreloadType.PRELOAD_TYPE_TIME -> "time"
      PreloadType.PRELOAD_TYPE_UID -> "uid"
      PreloadType.PRELOAD_TYPE_PROPERTY -> "property"
      PreloadType.PRELOAD_TYPE_CONTEXT -> "context"
      else -> ""
    }

  private fun mapEventTypeToString(eventType: EventType): String? =
    when (eventType) {
      EventType.EVENT_TYPE_INSTANCE_FIRST_LOAD -> "odk-instance-first-load"
      EventType.EVENT_TYPE_INSTANCE_LOAD -> "odk-instance-load"
      EventType.EVENT_TYPE_VALUE_CHANGED -> "xforms-value-changed"
      EventType.EVENT_TYPE_REPEAT_INSERT -> "odk-new-repeat"
      else -> null
    }
}
