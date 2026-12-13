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

import org.openforis.collectone.core.forms.model.NodePath
import org.openforis.collectone.core.forms.serialization.xml.XmlElement
import org.openforis.collectone.core.forms.serialization.xml.XmlParser
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.RecordInstance
import org.openforis.collectone.proto.forms.RecordMetadata
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.RecordNodeList
import org.openforis.collectone.proto.forms.RecordSchema
import org.openforis.collectone.proto.forms.TypedValueList

/**
 * Parses the XML of a submission instance into a `RecordInstance`: metadata and the record tree,
 * with scalar values typed by the form's schema or by their text.
 */
internal object RecordInstanceXmlDeserializer {
  private val METADATA_TAG_NAMES =
    setOf(
      "meta",
      "orx:meta",
      "instanceID",
      "orx:instanceID",
      "timeStart",
      "timeEnd",
      "start",
      "end",
      "today",
      "deviceID",
      "deviceid",
      "subscriberID",
      "subscriberid",
      "simSerial",
      "simserial",
      "phoneNumber",
      "phonenumber",
      "audit",
    )

  /**
   * Deserializes an XForms submission XML string into a [RecordInstance].
   *
   * @param xml The XML string representing the submission instance.
   * @param schema Optional [RecordSchema] to guide exact field typing (e.g. single-item repeats,
   *   multi-selects, string vs numeric).
   * @param formDef Optional [FormDef] from which schema and bindings can be resolved if [schema] is
   *   not explicitly passed.
   */
  fun deserialize(
    xml: String,
    schema: RecordSchema? = null,
    formDef: FormDef? = null,
  ): RecordInstance {
    val root = XmlParser.parse(xml)
    return deserializeFromElement(
      root,
      schema ?: formDef?.model?.primary_instance?.record_schema,
      formDef,
    )
  }

  /**
   * Deserializes an [XmlElement] representing the root `<data>` element into a [RecordInstance].
   */
  fun deserializeFromElement(
    root: XmlElement,
    schema: RecordSchema? = null,
    formDef: FormDef? = null,
  ): RecordInstance {
    val formId = root.attributes["id"] ?: formDef?.form_id ?: schema?.name ?: ""
    val formVersion = root.attributes["version"] ?: formDef?.version ?: ""
    val metadata = extractMetadata(root)
    val schemaFieldsByName = schema?.fields?.associateBy { it.name } ?: emptyMap()
    val bindingTypeByPath = buildBindingTypeMap(formDef)

    val dataNode =
      parseRecordNode(
        parentElement = root,
        currentPath = "/${root.name}",
        fieldDefs = schemaFieldsByName,
        bindingTypes = bindingTypeByPath,
        isRoot = true,
      )

    return RecordInstance(
      form_id = formId,
      form_version = formVersion,
      metadata = metadata,
      data_ = dataNode,
    )
  }

  private fun extractMetadata(root: XmlElement): RecordMetadata? {
    val metaElement = root.childElements.firstOrNull { it.localName == "meta" }
    val instanceId = findMetaText(metaElement, root, "instanceID")
    val startTimeStr = firstMetaText(metaElement, root, "timeStart", "start")
    val endTimeStr = firstMetaText(metaElement, root, "timeEnd", "end")
    val todayStr = findMetaText(metaElement, root, "today")
    val deviceId = firstMetaText(metaElement, root, "deviceID", "deviceid")
    val subscriberId = firstMetaText(metaElement, root, "subscriberID", "subscriberid")
    val simSerial = firstMetaText(metaElement, root, "simSerial", "simserial")
    val phoneNumber = firstMetaText(metaElement, root, "phoneNumber", "phonenumber")
    val auditUri = findMetaText(metaElement, root, "audit")

    val allValues =
      listOf(
        instanceId,
        startTimeStr,
        endTimeStr,
        todayStr,
        deviceId,
        subscriberId,
        simSerial,
        phoneNumber,
        auditUri,
      )
    if (allValues.all { it.isEmpty() }) return null

    return RecordMetadata(
      instance_id = instanceId,
      start_time =
        startTimeStr
          .takeIf { it.isNotEmpty() }
          ?.let { RecordInstanceScalarText.tryParseIsoInstant(it) },
      end_time =
        endTimeStr
          .takeIf { it.isNotEmpty() }
          ?.let { RecordInstanceScalarText.tryParseIsoInstant(it) },
      today =
        todayStr.takeIf { it.isNotEmpty() }?.let { RecordInstanceScalarText.tryParseDate(it) },
      device_id = deviceId,
      subscriber_id = subscriberId,
      sim_serial = simSerial,
      phone_number = phoneNumber,
      audit_file_uri = auditUri,
    )
  }

  private fun firstMetaText(
    metaElement: XmlElement?,
    root: XmlElement,
    primary: String,
    fallback: String,
  ): String =
    findMetaText(metaElement, root, primary).ifEmpty { findMetaText(metaElement, root, fallback) }

  private fun buildBindingTypeMap(formDef: FormDef?): Map<String, DataType> = buildMap {
    formDef?.model?.bindings?.forEach { binding ->
      if (binding.type != DataType.DATA_TYPE_UNSPECIFIED) {
        put(binding.field_path, binding.type)
        put(NodePath(binding.field_path).leafName, binding.type)
      }
    }
  }

  private fun findMetaText(metaElement: XmlElement?, root: XmlElement, localName: String): String {
    val metaMatch =
      metaElement?.childElements?.firstOrNull { it.localName.equals(localName, ignoreCase = true) }
    val rootMatch =
      root.childElements.firstOrNull { it.localName.equals(localName, ignoreCase = true) }
    return (metaMatch ?: rootMatch)?.textContent?.trim() ?: ""
  }

  private fun parseRecordNode(
    parentElement: XmlElement,
    currentPath: String,
    fieldDefs: Map<String, FieldDefinition>,
    bindingTypes: Map<String, DataType>,
    isRoot: Boolean,
  ): RecordNode {
    val childElements =
      parentElement.childElements.filter { child ->
        !isRoot || (child.name !in METADATA_TAG_NAMES && child.localName !in METADATA_TAG_NAMES)
      }
    val fieldsMap =
      childElements
        .groupBy { it.name }
        .mapValues { (fieldName, elements) ->
          parseFieldValue(fieldName, elements, currentPath, fieldDefs, bindingTypes)
        }
    return RecordNode(fields = fieldsMap)
  }

  private fun parseFieldValue(
    fieldName: String,
    elements: List<XmlElement>,
    currentPath: String,
    fieldDefs: Map<String, FieldDefinition>,
    bindingTypes: Map<String, DataType>,
  ): FieldValue {
    val childPath = "$currentPath/$fieldName"
    val fieldDef = fieldDefs[fieldName]
    val childFieldDefs = fieldDef?.fields?.associateBy { it.name } ?: emptyMap()
    val explicitType =
      fieldDef?.type?.takeIf { it != DataType.DATA_TYPE_UNSPECIFIED }
        ?: bindingTypes[childPath]
        ?: bindingTypes[fieldName]

    if (isRepeatGroup(elements, fieldDef)) {
      val repeatNodes =
        elements
          .filterNot { isTemplateElement(it) }
          .map { elem ->
            parseRecordNode(elem, childPath, childFieldDefs, bindingTypes, isRoot = false)
          }
      return FieldValue(repeat_value = RecordNodeList(nodes = repeatNodes))
    }

    val singleElem = elements.first()
    return if (isNestedGroup(singleElem, fieldDef)) {
      FieldValue(
        node_value =
          parseRecordNode(singleElem, childPath, childFieldDefs, bindingTypes, isRoot = false)
      )
    } else {
      parseScalarOrListFieldValue(singleElem, fieldDef, explicitType)
    }
  }

  private fun isRepeatGroup(elements: List<XmlElement>, fieldDef: FieldDefinition?): Boolean {
    val isRepeatedMessage =
      fieldDef?.is_repeated == true &&
        (fieldDef.type == DataType.TYPE_MESSAGE || fieldDef.fields.isNotEmpty())
    return elements.size > 1 ||
      isRepeatedMessage ||
      elements.any { it.attributes.containsKey("jr:template") }
  }

  private fun isTemplateElement(elem: XmlElement): Boolean =
    elem.attributes.containsKey("jr:template") || elem.attributes.containsKey("template")

  private fun isNestedGroup(elem: XmlElement, fieldDef: FieldDefinition?): Boolean =
    elem.children.any { it is XmlElement } ||
      fieldDef?.type == DataType.TYPE_MESSAGE ||
      fieldDef?.fields?.isNotEmpty() == true

  private fun parseScalarOrListFieldValue(
    elem: XmlElement,
    fieldDef: FieldDefinition?,
    explicitType: DataType?,
  ): FieldValue {
    val text = elem.textContent.trim()
    val isRepeatedScalar =
      fieldDef?.is_repeated == true || explicitType == DataType.TYPE_SELECT_MULTIPLE
    return if (isRepeatedScalar) {
      val items =
        if (text.isEmpty()) {
          emptyList()
        } else {
          text.split(RecordInstanceScalarText.WHITESPACE_REGEX).map { token ->
            RecordInstanceScalarText.parseScalarValue(token, explicitType)
          }
        }
      FieldValue(list_value = TypedValueList(values = items))
    } else {
      FieldValue(scalar_value = RecordInstanceScalarText.parseScalarValue(text, explicitType))
    }
  }
}
