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

import openforis.collectone.v1.forms.DataType
import openforis.collectone.v1.forms.FieldDefinition
import openforis.collectone.v1.forms.FieldValue
import openforis.collectone.v1.forms.FormDef
import openforis.collectone.v1.forms.RecordInstance
import openforis.collectone.v1.forms.RecordMetadata
import openforis.collectone.v1.forms.RecordNode
import openforis.collectone.v1.forms.RecordNodeList
import openforis.collectone.v1.forms.RecordSchema
import openforis.collectone.v1.forms.TypedValueList
import org.openforis.collectone.core.forms.serialization.xml.XmlElement
import org.openforis.collectone.core.forms.serialization.xml.XmlParser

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

    // Extract metadata from <meta> child and/or top-level preload nodes
    val metaElement = root.childElements.firstOrNull { it.localName == "meta" }

    val instanceId = findMetaText(metaElement, root, "instanceID")
    val startTimeStr =
      findMetaText(metaElement, root, "timeStart").ifEmpty {
        findMetaText(metaElement, root, "start")
      }
    val endTimeStr =
      findMetaText(metaElement, root, "timeEnd").ifEmpty { findMetaText(metaElement, root, "end") }
    val todayStr = findMetaText(metaElement, root, "today")
    val deviceId =
      findMetaText(metaElement, root, "deviceID").ifEmpty {
        findMetaText(metaElement, root, "deviceid")
      }
    val subscriberId =
      findMetaText(metaElement, root, "subscriberID").ifEmpty {
        findMetaText(metaElement, root, "subscriberid")
      }
    val simSerial =
      findMetaText(metaElement, root, "simSerial").ifEmpty {
        findMetaText(metaElement, root, "simserial")
      }
    val phoneNumber =
      findMetaText(metaElement, root, "phoneNumber").ifEmpty {
        findMetaText(metaElement, root, "phonenumber")
      }
    val auditUri = findMetaText(metaElement, root, "audit")

    val metadata =
      if (
        instanceId.isNotEmpty() ||
          startTimeStr.isNotEmpty() ||
          endTimeStr.isNotEmpty() ||
          todayStr.isNotEmpty() ||
          deviceId.isNotEmpty() ||
          subscriberId.isNotEmpty() ||
          simSerial.isNotEmpty() ||
          phoneNumber.isNotEmpty() ||
          auditUri.isNotEmpty()
      ) {
        RecordMetadata(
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
      } else {
        null
      }

    // Build field definitions map from schema and bindings
    val schemaFieldsByName = schema?.fields?.associateBy { it.name } ?: emptyMap()
    val bindingTypeByPath = buildMap {
      formDef?.model?.bindings?.forEach { binding ->
        if (binding.type != DataType.DATA_TYPE_UNSPECIFIED) {
          put(binding.field_path, binding.type)
          put(binding.field_path.substringAfterLast('/'), binding.type)
        }
      }
    }

    val rootPath = "/${root.name}"
    val dataNode =
      parseRecordNode(
        parentElement = root,
        currentPath = rootPath,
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

    val groupedChildren = childElements.groupBy { it.name }

    val fieldsMap = groupedChildren.mapValues { (fieldName, elements) ->
      val childPath = "$currentPath/$fieldName"
      val fieldDef = fieldDefs[fieldName]
      val childFieldDefs = fieldDef?.fields?.associateBy { it.name } ?: emptyMap()
      val explicitType =
        fieldDef?.type?.takeIf { it != DataType.DATA_TYPE_UNSPECIFIED }
          ?: bindingTypes[childPath]
          ?: bindingTypes[fieldName]

      val isRepeatGroup =
        elements.size > 1 ||
          (fieldDef?.is_repeated == true &&
            (fieldDef.type == DataType.TYPE_MESSAGE || fieldDef.fields.isNotEmpty())) ||
          elements.any { it.attributes.containsKey("jr:template") }

      if (isRepeatGroup) {
        val repeatNodes =
          elements
            .filter {
              !it.attributes.containsKey("jr:template") && !it.attributes.containsKey("template")
            }
            .map { elem ->
              parseRecordNode(
                parentElement = elem,
                currentPath = childPath,
                fieldDefs = childFieldDefs,
                bindingTypes = bindingTypes,
                isRoot = false,
              )
            }
        FieldValue(repeat_value = RecordNodeList(nodes = repeatNodes))
      } else {
        val singleElem = elements.first()
        val hasElementChildren = singleElem.children.any { it is XmlElement }
        val isGroup =
          hasElementChildren ||
            fieldDef?.type == DataType.TYPE_MESSAGE ||
            fieldDef?.fields?.isNotEmpty() == true

        if (isGroup) {
          val nestedNode =
            parseRecordNode(
              parentElement = singleElem,
              currentPath = childPath,
              fieldDefs = childFieldDefs,
              bindingTypes = bindingTypes,
              isRoot = false,
            )
          FieldValue(node_value = nestedNode)
        } else {
          val text = singleElem.textContent.trim()
          val isRepeatedScalar =
            fieldDef?.is_repeated == true || explicitType == DataType.TYPE_SELECT_MULTIPLE
          if (isRepeatedScalar) {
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
    }

    return RecordNode(fields = fieldsMap)
  }
}
