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
package org.openforis.collectone.core.forms.serialization.json

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.openforis.collectone.core.forms.model.NodePath
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.GeoShape
import org.openforis.collectone.proto.forms.GeoTrace
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.RecordNodeList
import org.openforis.collectone.proto.forms.RecordSchema
import org.openforis.collectone.proto.forms.TypedValue
import org.openforis.collectone.proto.forms.TypedValueList

/**
 * Decodes the JSON of a record instance into record nodes, field values, and typed values, guided
 * by the form's schema where the JSON is ambiguous.
 */
internal object ProtoJsonRecordDecoder {
  internal fun buildSchemaFieldMap(
    formDef: FormDef?,
    schema: RecordSchema?,
  ): Map<String, FieldDefinition> {
    val result = linkedMapOf<String, FieldDefinition>()
    schema?.fields?.forEach { result[it.name] = it }
    formDef?.model?.bindings?.forEach { binding ->
      if (binding.type != DataType.DATA_TYPE_UNSPECIFIED) {
        val leafName = NodePath(binding.field_path).leafName
        if (leafName.isNotEmpty() && !result.containsKey(leafName)) {
          result[leafName] = FieldDefinition(name = leafName, type = binding.type)
        }
      }
    }
    return result
  }

  private fun isLegacyFieldValueObject(obj: JsonObject): Boolean =
    obj.containsKey("scalarValue") ||
      obj.containsKey("scalar_value") ||
      obj.containsKey("listValue") ||
      obj.containsKey("list_value") ||
      obj.containsKey("nodeValue") ||
      obj.containsKey("node_value") ||
      obj.containsKey("repeatValue") ||
      obj.containsKey("repeat_value")

  private fun isLegacyFieldsContainer(obj: JsonObject): Boolean {
    if (obj.size != 1 || !obj.containsKey("fields")) return false
    return when (val raw = obj["fields"]) {
      is JsonArray ->
        raw.all { it is JsonObject && it.containsKey("key") && it.containsKey("value") }
      is JsonObject -> raw.values.all { it is JsonObject && isLegacyFieldValueObject(it) }
      else -> false
    }
  }

  internal fun decodeRecordNode(
    obj: JsonObject,
    schemaFields: Map<String, FieldDefinition> = emptyMap(),
  ): RecordNode {
    val fieldsMap = linkedMapOf<String, FieldValue>()
    if (isLegacyFieldsContainer(obj)) {
      when (val rawFields = obj["fields"]) {
        is JsonObject -> {
          rawFields.forEach { (key, valueEl) ->
            val fieldDef = schemaFields[key]
            decodeFieldValueElement(valueEl, fieldDef)?.let { fieldsMap[key] = it }
          }
        }
        is JsonArray -> {
          rawFields.forEach { entryEl ->
            val entry = entryEl as? JsonObject ?: return@forEach
            val key = entry.getProtoString("key")
            val valueEl = entry["value"] ?: return@forEach
            val fieldDef = schemaFields[key]
            decodeFieldValueElement(valueEl, fieldDef)?.let { fieldsMap[key] = it }
          }
        }
        else -> {}
      }
      return RecordNode(fields = fieldsMap)
    }

    obj.forEach { (key, valueEl) ->
      if (valueEl !is JsonNull) {
        val fieldDef = schemaFields[key]
        decodeFieldValueElement(valueEl, fieldDef)?.let { fieldsMap[key] = it }
      }
    }
    return RecordNode(fields = fieldsMap)
  }

  private fun decodeFieldValueElement(
    element: JsonElement,
    fieldDef: FieldDefinition? = null,
  ): FieldValue? {
    val expectedType =
      fieldDef?.type?.takeIf { it != DataType.DATA_TYPE_UNSPECIFIED && !fieldDef.is_repeated }
    return when (element) {
      is JsonPrimitive ->
        ProtoJsonTypedValueDecoder.decodeTypedValueElement(element, expectedType)?.let {
          FieldValue(scalar_value = it)
        }
      is JsonObject -> decodeObjectFieldValue(element, fieldDef, expectedType)
      is JsonArray -> decodeArrayFieldValue(element, fieldDef, expectedType)
    }
  }

  private fun decodeObjectFieldValue(
    element: JsonObject,
    fieldDef: FieldDefinition?,
    expectedType: DataType?,
  ): FieldValue? =
    when {
      isLegacyFieldValueObject(element) -> decodeLegacyFieldValue(element, fieldDef)
      ProtoJsonTypedValueDecoder.isTypedScalarObject(element) ->
        ProtoJsonTypedValueDecoder.decodeTypedValueElement(element, expectedType)?.let {
          FieldValue(scalar_value = it)
        }
      else -> {
        val childSchema = fieldDef?.fields?.associateBy { it.name } ?: emptyMap()
        FieldValue(node_value = decodeRecordNode(element, childSchema))
      }
    }

  private fun decodeArrayFieldValue(
    element: JsonArray,
    fieldDef: FieldDefinition?,
    expectedType: DataType?,
  ): FieldValue =
    when {
      element.isEmpty() ->
        if (fieldDef?.is_repeated == true && fieldDef.type == DataType.DATA_TYPE_MESSAGE) {
          FieldValue(repeat_value = RecordNodeList(nodes = emptyList()))
        } else {
          FieldValue(list_value = TypedValueList(values = emptyList()))
        }
      isGeoPointFieldArray(element, expectedType) ->
        FieldValue(
          scalar_value =
            TypedValue(geopoint_value = ProtoJsonTypedValueDecoder.decodeGeoPointArray(element))
        )
      ProtoJsonTypedValueDecoder.is2DCoordinateArray(element) ->
        decode2DGeoFieldValue(element, expectedType)
      element.all { it is JsonObject && !ProtoJsonTypedValueDecoder.isTypedScalarObject(it) } -> {
        val childSchema = fieldDef?.fields?.associateBy { it.name } ?: emptyMap()
        FieldValue(
          repeat_value =
            RecordNodeList(
              nodes =
                element.mapNotNull {
                  (it as? JsonObject)?.let { o -> decodeRecordNode(o, childSchema) }
                }
            )
        )
      }
      else ->
        FieldValue(
          list_value =
            TypedValueList(
              values = element.mapNotNull { ProtoJsonTypedValueDecoder.decodeTypedValueElement(it) }
            )
        )
    }

  private fun isGeoPointFieldArray(element: JsonArray, expectedType: DataType?): Boolean =
    expectedType == DataType.DATA_TYPE_GEOPOINT ||
      (expectedType != DataType.DATA_TYPE_SELECT_MULTIPLE &&
        ProtoJsonTypedValueDecoder.isGeoPointCoordinateArray(element))

  private fun decode2DGeoFieldValue(element: JsonArray, expectedType: DataType?): FieldValue {
    val pts = element.mapNotNull {
      (it as? JsonArray)?.let(ProtoJsonTypedValueDecoder::decodeGeoPointArray)
    }
    return when {
      expectedType == DataType.DATA_TYPE_GEOTRACE ->
        FieldValue(scalar_value = TypedValue(geotrace_value = GeoTrace(points = pts)))
      expectedType == DataType.DATA_TYPE_GEOSHAPE || (pts.size >= 4 && pts.first() == pts.last()) ->
        FieldValue(scalar_value = TypedValue(geoshape_value = GeoShape(points = pts)))
      else -> FieldValue(scalar_value = TypedValue(geotrace_value = GeoTrace(points = pts)))
    }
  }

  private fun decodeLegacyFieldValue(
    obj: JsonObject,
    fieldDef: FieldDefinition? = null,
  ): FieldValue {
    val childSchema = fieldDef?.fields?.associateBy { it.name } ?: emptyMap()
    return FieldValue(
      scalar_value =
        obj.getProtoElement("scalar_value")?.let {
          ProtoJsonTypedValueDecoder.decodeTypedValueElement(it, fieldDef?.type)
        },
      list_value = obj.getProtoObject("list_value")?.let { decodeTypedValueList(it) },
      node_value = obj.getProtoObject("node_value")?.let { decodeRecordNode(it, childSchema) },
      repeat_value =
        obj.getProtoObject("repeat_value")?.let {
          RecordNodeList(
            nodes = it.getProtoObjects("nodes").map { n -> decodeRecordNode(n, childSchema) }
          )
        },
    )
  }

  private fun decodeTypedValueList(obj: JsonObject): TypedValueList =
    TypedValueList(
      values =
        (obj.getProtoElement("values") as? JsonArray)?.mapNotNull {
          ProtoJsonTypedValueDecoder.decodeTypedValueElement(it)
        } ?: emptyList()
    )
}
