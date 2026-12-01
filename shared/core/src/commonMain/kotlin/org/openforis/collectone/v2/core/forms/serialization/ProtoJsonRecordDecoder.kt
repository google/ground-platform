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
package org.openforis.collectone.v2.core.forms.serialization

import com.google.type.Date
import com.google.type.TimeOfDay
import com.squareup.wire.Instant
import com.squareup.wire.ofEpochSecond
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.encodeUtf8
import openforis.collectone.v1.forms.DataType
import openforis.collectone.v1.forms.FieldDefinition
import openforis.collectone.v1.forms.FieldValue
import openforis.collectone.v1.forms.FormDef
import openforis.collectone.v1.forms.GeoPoint
import openforis.collectone.v1.forms.GeoShape
import openforis.collectone.v1.forms.GeoTrace
import openforis.collectone.v1.forms.RecordNode
import openforis.collectone.v1.forms.RecordNodeList
import openforis.collectone.v1.forms.RecordSchema
import openforis.collectone.v1.forms.TypedValue
import openforis.collectone.v1.forms.TypedValueList
import org.openforis.collectone.v2.core.forms.serialization.json.getProtoElement
import org.openforis.collectone.v2.core.forms.xpath.model.TemporalUtils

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
        val leafName = binding.field_path.trim('/').substringAfterLast('/')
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
        decodeTypedValueElement(element, expectedType)?.let { FieldValue(scalar_value = it) }
      is JsonObject -> {
        if (isLegacyFieldValueObject(element)) {
          decodeLegacyFieldValue(element, fieldDef)
        } else if (isTypedScalarObject(element)) {
          decodeTypedValueElement(element, expectedType)?.let { FieldValue(scalar_value = it) }
        } else {
          val childSchema = fieldDef?.fields?.associateBy { it.name } ?: emptyMap()
          FieldValue(node_value = decodeRecordNode(element, childSchema))
        }
      }
      is JsonArray -> {
        if (element.isEmpty()) {
          if (fieldDef?.is_repeated == true && fieldDef.type == DataType.TYPE_MESSAGE) {
            FieldValue(repeat_value = RecordNodeList(nodes = emptyList()))
          } else {
            FieldValue(list_value = TypedValueList(values = emptyList()))
          }
        } else if (
          expectedType == DataType.TYPE_GEOPOINT ||
            (expectedType != DataType.TYPE_SELECT_MULTIPLE && isGeoPointCoordinateArray(element))
        ) {
          FieldValue(scalar_value = TypedValue(geopoint_value = decodeGeoPointArray(element)))
        } else if (is2DCoordinateArray(element)) {
          val pts = element.mapNotNull { (it as? JsonArray)?.let(::decodeGeoPointArray) }
          when {
            expectedType == DataType.TYPE_GEOTRACE ->
              FieldValue(scalar_value = TypedValue(geotrace_value = GeoTrace(points = pts)))
            expectedType == DataType.TYPE_GEOSHAPE ->
              FieldValue(scalar_value = TypedValue(geoshape_value = GeoShape(points = pts)))
            pts.size >= 4 && pts.first() == pts.last() ->
              FieldValue(scalar_value = TypedValue(geoshape_value = GeoShape(points = pts)))
            else -> FieldValue(scalar_value = TypedValue(geotrace_value = GeoTrace(points = pts)))
          }
        } else if (element.all { it is JsonObject && !isTypedScalarObject(it) }) {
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
        } else {
          FieldValue(
            list_value = TypedValueList(values = element.mapNotNull { decodeTypedValueElement(it) })
          )
        }
      }
    }
  }

  private fun decodeLegacyFieldValue(
    obj: JsonObject,
    fieldDef: FieldDefinition? = null,
  ): FieldValue {
    val childSchema = fieldDef?.fields?.associateBy { it.name } ?: emptyMap()
    return FieldValue(
      scalar_value =
        obj.getProtoElement("scalar_value")?.let { decodeTypedValueElement(it, fieldDef?.type) },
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
        (obj.getProtoElement("values") as? JsonArray)?.mapNotNull { decodeTypedValueElement(it) }
          ?: emptyList()
    )

  private val TYPED_SCALAR_OBJECT_KEYS =
    setOf(
      "string",
      "stringValue",
      "string_value",
      "int32",
      "int32Value",
      "int32_value",
      "int64",
      "int64Value",
      "int64_value",
      "double",
      "doubleValue",
      "double_value",
      "bool",
      "boolValue",
      "bool_value",
      "date",
      "dateValue",
      "date_value",
      "time",
      "timeValue",
      "time_value",
      "timestamp",
      "timestampValue",
      "timestamp_value",
      "geopoint",
      "geopointValue",
      "geopoint_value",
      "binary",
      "base64",
      "binaryValue",
      "binary_value",
      "geotrace",
      "geotraceValue",
      "geotrace_value",
      "geoshape",
      "geoshapeValue",
      "geoshape_value",
    )

  private fun isTypedScalarObject(obj: JsonObject): Boolean {
    if (obj.size == 1 && obj.keys.first() in TYPED_SCALAR_OBJECT_KEYS) return true
    if (obj.containsKey("latitude") && obj.containsKey("longitude") && obj.size in 2..4) return true
    return false
  }

  private fun isGeoPointCoordinateArray(arr: JsonArray): Boolean =
    arr.size in 2..4 &&
      arr.all { el -> el is JsonPrimitive && !el.isString && el.doubleOrNull != null }

  private fun is2DCoordinateArray(arr: JsonArray): Boolean =
    arr.isNotEmpty() && arr.all { el -> el is JsonArray && isGeoPointCoordinateArray(el) }

  internal fun decodeTypedValueElement(
    element: JsonElement,
    expectedType: DataType? = null,
  ): TypedValue? =
    when (element) {
      is JsonPrimitive -> decodePrimitiveTypedValue(element, expectedType)
      is JsonArray -> {
        if (isGeoPointCoordinateArray(element)) {
          TypedValue(geopoint_value = decodeGeoPointArray(element))
        } else if (is2DCoordinateArray(element)) {
          val pts = element.mapNotNull { (it as? JsonArray)?.let(::decodeGeoPointArray) }
          if (
            expectedType == DataType.TYPE_GEOSHAPE ||
              (expectedType != DataType.TYPE_GEOTRACE && pts.size >= 4 && pts.first() == pts.last())
          ) {
            TypedValue(geoshape_value = GeoShape(points = pts))
          } else {
            TypedValue(geotrace_value = GeoTrace(points = pts))
          }
        } else {
          null
        }
      }
      is JsonObject -> decodeObjectTypedValue(element)
    }

  private fun decodePrimitiveTypedValue(
    prim: JsonPrimitive,
    expectedType: DataType? = null,
  ): TypedValue? {
    if (prim is JsonNull) return null
    if (prim.isString) {
      val s = prim.content
      return when (expectedType) {
        DataType.TYPE_STRING,
        DataType.TYPE_SELECT_ONE -> TypedValue(string_value = s)
        DataType.TYPE_DATE -> TypedValue(date_value = TemporalUtils.tryParseDate(s))
        DataType.TYPE_TIME -> TypedValue(time_value = TemporalUtils.tryParseTime(s))
        DataType.TYPE_DATETIME ->
          TypedValue(timestamp_value = ProtoJsonTemporal.parseRfc3339Timestamp(s))
        DataType.TYPE_INT32 -> TypedValue(int32_value = s.toIntOrNull())
        DataType.TYPE_INT64 -> TypedValue(int64_value = s.toLongOrNull())
        DataType.TYPE_DOUBLE -> TypedValue(double_value = s.toDoubleOrNull())
        DataType.TYPE_BOOLEAN -> TypedValue(bool_value = s.toBooleanStrictOrNull())
        DataType.TYPE_BINARY -> TypedValue(binary_value = s.decodeBase64() ?: s.encodeUtf8())
        else -> {
          when {
            ProtoJsonTemporal.isIsoDateLiteral(s) ->
              TypedValue(date_value = TemporalUtils.tryParseDate(s))
            ProtoJsonTemporal.isRfc3339TimestampLiteral(s) ->
              TypedValue(timestamp_value = ProtoJsonTemporal.parseRfc3339Timestamp(s))
            ProtoJsonTemporal.isIsoTimeLiteral(s) ->
              TypedValue(time_value = TemporalUtils.tryParseTime(s))
            else -> TypedValue(string_value = s)
          }
        }
      }
    }
    prim.booleanOrNull?.let {
      return TypedValue(bool_value = it)
    }
    return when (expectedType) {
      DataType.TYPE_DOUBLE -> TypedValue(double_value = prim.doubleOrNull)
      DataType.TYPE_INT64 -> TypedValue(int64_value = prim.longOrNull)
      DataType.TYPE_INT32 -> TypedValue(int32_value = prim.intOrNull)
      else -> {
        val raw = prim.content
        when {
          raw.contains('.') || raw.contains('e') || raw.contains('E') ->
            TypedValue(double_value = prim.doubleOrNull)
          prim.intOrNull != null -> TypedValue(int32_value = prim.intOrNull)
          prim.longOrNull != null -> TypedValue(int64_value = prim.longOrNull)
          else -> TypedValue(double_value = prim.doubleOrNull)
        }
      }
    }
  }

  private fun decodeObjectTypedValue(obj: JsonObject): TypedValue {
    if (obj.containsKey("latitude") && obj.containsKey("longitude")) {
      return TypedValue(geopoint_value = decodeGeoPoint(obj))
    }
    return TypedValue(
      string_value = obj.getProtoStringOrNull("string_value") ?: obj.getProtoStringOrNull("string"),
      int32_value = obj.getProtoIntOrNull("int32_value") ?: obj.getProtoIntOrNull("int32"),
      int64_value = obj.getProtoLongOrNull("int64_value") ?: obj.getProtoLongOrNull("int64"),
      double_value = obj.getProtoDoubleOrNull("double_value") ?: obj.getProtoDoubleOrNull("double"),
      bool_value = obj.getProtoBooleanOrNull("bool_value") ?: obj.getProtoBooleanOrNull("bool"),
      date_value = obj.getProtoDate("date_value") ?: obj.getProtoDate("date"),
      time_value = obj.getProtoTimeOfDay("time_value") ?: obj.getProtoTimeOfDay("time"),
      timestamp_value =
        obj.getProtoTimestamp("timestamp_value") ?: obj.getProtoTimestamp("timestamp"),
      geopoint_value =
        (obj.getProtoElement("geopoint_value") ?: obj.getProtoElement("geopoint"))?.let {
          decodeGeoPointElement(it)
        },
      binary_value =
        (obj.getProtoStringOrNull("binary_value")
            ?: obj.getProtoStringOrNull("base64")
            ?: obj.getProtoStringOrNull("binary"))
          ?.let { str -> str.decodeBase64() ?: str.encodeUtf8() },
      geotrace_value =
        (obj.getProtoElement("geotrace_value") ?: obj.getProtoElement("geotrace"))?.let {
          decodeGeoTraceElement(it)
        },
      geoshape_value =
        (obj.getProtoElement("geoshape_value") ?: obj.getProtoElement("geoshape"))?.let {
          decodeGeoShapeElement(it)
        },
    )
  }

  private fun decodeDate(obj: JsonObject): Date =
    Date(
      year = obj.getProtoInt("year"),
      month = obj.getProtoInt("month"),
      day = obj.getProtoInt("day"),
    )

  private fun decodeTimeOfDay(obj: JsonObject): TimeOfDay =
    TimeOfDay(
      hours = obj.getProtoInt("hours"),
      minutes = obj.getProtoInt("minutes"),
      seconds = obj.getProtoInt("seconds"),
      nanos = obj.getProtoInt("nanos"),
    )

  internal fun decodeGeoPointElement(el: JsonElement): GeoPoint? =
    when (el) {
      is JsonArray -> decodeGeoPointArray(el)
      is JsonObject -> decodeGeoPoint(el)
      else -> null
    }

  private fun decodeGeoPointArray(arr: JsonArray): GeoPoint {
    fun JsonElement?.asDoubleOrNull(): Double? =
      (this as? JsonPrimitive)?.let { it.doubleOrNull ?: it.content.toDoubleOrNull() }
    fun JsonElement?.asDouble(): Double = asDoubleOrNull() ?: 0.0
    return GeoPoint(
      latitude = arr.getOrNull(0).asDouble(),
      longitude = arr.getOrNull(1).asDouble(),
      altitude_meters = arr.getOrNull(2).asDoubleOrNull(),
      accuracy_meters = arr.getOrNull(3).asDoubleOrNull(),
    )
  }

  private fun decodeGeoPoint(obj: JsonObject): GeoPoint =
    GeoPoint(
      latitude = obj.getProtoDouble("latitude"),
      longitude = obj.getProtoDouble("longitude"),
      altitude_meters = obj.getProtoDoubleOrNull("altitude_meters"),
      accuracy_meters = obj.getProtoDoubleOrNull("accuracy_meters"),
    )

  private fun decodeGeoTraceElement(el: JsonElement): GeoTrace? =
    when (el) {
      is JsonArray -> GeoTrace(points = el.mapNotNull { decodeGeoPointElement(it) })
      is JsonObject -> decodeGeoTrace(el)
      else -> null
    }

  private fun decodeGeoTrace(obj: JsonObject): GeoTrace =
    GeoTrace(
      points =
        (obj.getProtoElement("points") as? JsonArray)?.mapNotNull { decodeGeoPointElement(it) }
          ?: emptyList()
    )

  private fun decodeGeoShapeElement(el: JsonElement): GeoShape? =
    when (el) {
      is JsonArray -> GeoShape(points = el.mapNotNull { decodeGeoPointElement(it) })
      is JsonObject -> decodeGeoShape(el)
      else -> null
    }

  private fun decodeGeoShape(obj: JsonObject): GeoShape =
    GeoShape(
      points =
        (obj.getProtoElement("points") as? JsonArray)?.mapNotNull { decodeGeoPointElement(it) }
          ?: emptyList()
    )

  private fun JsonObject.getProtoStringOrNull(snakeName: String): String? =
    (getProtoElement(snakeName) as? JsonPrimitive)?.content

  private fun JsonObject.getProtoString(snakeName: String): String =
    getProtoStringOrNull(snakeName) ?: ""

  private fun JsonObject.getProtoIntOrNull(snakeName: String): Int? {
    val prim = getProtoElement(snakeName) as? JsonPrimitive ?: return null
    return prim.intOrNull ?: prim.content.toIntOrNull()
  }

  private fun JsonObject.getProtoInt(snakeName: String): Int = getProtoIntOrNull(snakeName) ?: 0

  private fun JsonObject.getProtoLongOrNull(snakeName: String): Long? {
    val prim = getProtoElement(snakeName) as? JsonPrimitive ?: return null
    return prim.longOrNull ?: prim.content.toLongOrNull()
  }

  private fun JsonObject.getProtoDoubleOrNull(snakeName: String): Double? {
    val prim = getProtoElement(snakeName) as? JsonPrimitive ?: return null
    return prim.doubleOrNull ?: prim.content.toDoubleOrNull()
  }

  private fun JsonObject.getProtoDouble(snakeName: String): Double =
    getProtoDoubleOrNull(snakeName) ?: 0.0

  private fun JsonObject.getProtoBooleanOrNull(snakeName: String): Boolean? {
    val prim = getProtoElement(snakeName) as? JsonPrimitive ?: return null
    return prim.booleanOrNull ?: prim.content.toBooleanStrictOrNull()
  }

  private fun JsonObject.getProtoObject(snakeName: String): JsonObject? =
    getProtoElement(snakeName) as? JsonObject

  private fun JsonObject.getProtoObjects(snakeName: String): List<JsonObject> =
    (getProtoElement(snakeName) as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()

  private fun JsonObject.getProtoTimestamp(snakeName: String): Instant? =
    getProtoElement(snakeName)?.let(::decodeTimestampElement)

  internal fun decodeTimestampElement(element: JsonElement): Instant? {
    return when (val el = element) {
      is JsonPrimitive -> ProtoJsonTemporal.parseRfc3339Timestamp(el.content)
      is JsonObject ->
        ofEpochSecond(el.getProtoLongOrNull("seconds") ?: 0L, (el.getProtoInt("nanos")).toLong())
      else -> null
    }
  }

  private fun JsonObject.getProtoDate(snakeName: String): Date? =
    getProtoElement(snakeName)?.let(::decodeDateElement)

  internal fun decodeDateElement(element: JsonElement): Date? {
    return when (val el = element) {
      is JsonObject -> decodeDate(el)
      is JsonPrimitive -> TemporalUtils.tryParseDate(el.content)
      else -> null
    }
  }

  private fun JsonObject.getProtoTimeOfDay(snakeName: String): TimeOfDay? {
    return when (val el = getProtoElement(snakeName)) {
      is JsonObject -> decodeTimeOfDay(el)
      is JsonPrimitive -> TemporalUtils.tryParseTime(el.content)
      else -> null
    }
  }
}
