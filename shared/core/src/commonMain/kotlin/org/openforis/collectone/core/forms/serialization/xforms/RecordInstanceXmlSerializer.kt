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
import org.openforis.collectone.core.forms.serialization.xml.XmlText
import org.openforis.collectone.core.forms.serialization.xml.XmlWriter
import org.openforis.collectone.proto.forms.RecordInstance
import org.openforis.collectone.proto.forms.RecordNode

/**
 * Serializes and deserializes XForms submission instance XML (`<data id="...">...</data>`) to and
 * from `openforis.collectone.v1.forms.RecordInstance`.
 */
internal object RecordInstanceXmlSerializer {
  /** Serializes a [RecordInstance] into an XForms submission XML string. */
  fun serialize(
    record: RecordInstance,
    rootElementName: String = "data",
    prettyPrint: Boolean = true,
  ): String {
    val rootElement = serializeToElement(record, rootElementName)
    return XmlWriter(prettyPrint = prettyPrint, includeDeclaration = true).writeElement(rootElement)
  }

  /** Serializes a [RecordInstance] into an [XmlElement] representing the root `<data>` element. */
  // Flat field-by-field XML emitter mirroring RecordMetadata proto fields.
  @Suppress("CyclomaticComplexMethod")
  fun serializeToElement(record: RecordInstance, rootElementName: String = "data"): XmlElement {
    val attrs = buildMap {
      if (record.form_id.isNotEmpty()) {
        put("id", record.form_id)
      }
      if (record.form_version.isNotEmpty()) {
        put("version", record.form_version)
      }
    }

    val children = buildList {
      // Emit <meta> block if metadata is present
      record.metadata?.let { meta ->
        val metaChildren = buildList {
          if (meta.instance_id.isNotEmpty()) {
            add(textElement("instanceID", meta.instance_id))
          }
          meta.start_time?.let {
            add(textElement("timeStart", RecordInstanceScalarText.formatIsoInstant(it)))
          }
          meta.end_time?.let {
            add(textElement("timeEnd", RecordInstanceScalarText.formatIsoInstant(it)))
          }
          meta.today?.let { add(textElement("today", RecordInstanceScalarText.formatDate(it))) }
          if (meta.device_id.isNotEmpty()) {
            add(textElement("deviceID", meta.device_id))
          }
          if (meta.subscriber_id.isNotEmpty()) {
            add(textElement("subscriberID", meta.subscriber_id))
          }
          if (meta.sim_serial.isNotEmpty()) {
            add(textElement("simSerial", meta.sim_serial))
          }
          if (meta.phone_number.isNotEmpty()) {
            add(textElement("phoneNumber", meta.phone_number))
          }
          if (meta.audit_file_uri.isNotEmpty()) {
            add(textElement("audit", meta.audit_file_uri))
          }
        }
        if (metaChildren.isNotEmpty()) {
          add(XmlElement(name = "meta", children = metaChildren))
        }
      }

      // Emit data fields from RecordNode
      record.data_?.let { rootNode -> addAll(serializeRecordNodeChildren(rootNode)) }
    }

    return XmlElement(name = rootElementName, attributes = attrs, children = children)
  }

  private fun textElement(name: String, text: String): XmlElement =
    XmlElement(name = name, children = if (text.isEmpty()) emptyList() else listOf(XmlText(text)))

  private fun serializeRecordNodeChildren(node: RecordNode): List<XmlElement> = buildList {
    for ((fieldName, fieldValue) in node.fields) {
      when {
        fieldValue.scalar_value != null -> {
          val text = RecordInstanceScalarText.formatScalarValue(fieldValue.scalar_value)
          add(textElement(fieldName, text))
        }
        fieldValue.list_value != null -> {
          val joined =
            fieldValue.list_value.values.joinToString(" ") {
              RecordInstanceScalarText.formatScalarValue(it)
            }
          add(textElement(fieldName, joined))
        }
        fieldValue.node_value != null -> {
          val groupChildren = serializeRecordNodeChildren(fieldValue.node_value)
          add(XmlElement(name = fieldName, children = groupChildren))
        }
        fieldValue.repeat_value != null -> {
          for (repeatItem in fieldValue.repeat_value.nodes) {
            val itemChildren = serializeRecordNodeChildren(repeatItem)
            add(XmlElement(name = fieldName, children = itemChildren))
          }
        }
      }
    }
  }
}
