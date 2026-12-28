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
import org.openforis.collectone.core.forms.xpath.model.XPathTemporal
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.proto.forms.GeoShape
import org.openforis.collectone.proto.forms.GeoTrace
import org.openforis.collectone.proto.forms.TypedValue

/** Decodes the JSON of typed values: scalars, dates, times of day, timestamps, and geometries. */
internal object ProtoJsonTypedValueDecoder {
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

  internal fun isTypedScalarObject(obj: JsonObject): Boolean {
    if (obj.size == 1 && obj.keys.first() in TYPED_SCALAR_OBJECT_KEYS) return true
    if (obj.containsKey("latitude") && obj.containsKey("longitude") && obj.size in 2..4) return true
    return false
  }

  internal fun isGeoPointCoordinateArray(arr: JsonArray): Boolean =
    arr.size in 2..4 &&
      arr.all { el -> el is JsonPrimitive && !el.isString && el.doubleOrNull != null }

  internal fun is2DCoordinateArray(arr: JsonArray): Boolean =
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
          val isGeoShape =
            expectedType == DataType.DATA_TYPE_GEOSHAPE ||
              (expectedType != DataType.DATA_TYPE_GEOTRACE && isClosedGeoRing(pts))
          if (isGeoShape) {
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

  private fun isClosedGeoRing(pts: List<GeoPoint>): Boolean =
    pts.size >= 4 && pts.first() == pts.last()

  private fun decodePrimitiveTypedValue(
    prim: JsonPrimitive,
    expectedType: DataType? = null,
  ): TypedValue? {
    if (prim is JsonNull) return null
    if (prim.isString) {
      val s = prim.content
      return when (expectedType) {
        DataType.DATA_TYPE_STRING,
        DataType.DATA_TYPE_SELECT_ONE -> TypedValue(string_value = s)
        DataType.DATA_TYPE_DATE -> TypedValue(date_value = XPathTemporal.tryParseDate(s))
        DataType.DATA_TYPE_TIME -> TypedValue(time_value = XPathTemporal.tryParseTime(s))
        DataType.DATA_TYPE_DATETIME ->
          TypedValue(timestamp_value = ProtoJsonTemporal.parseRfc3339Timestamp(s))
        DataType.DATA_TYPE_INT32 -> TypedValue(int32_value = s.toIntOrNull())
        DataType.DATA_TYPE_INT64 -> TypedValue(int64_value = s.toLongOrNull())
        DataType.DATA_TYPE_DOUBLE -> TypedValue(double_value = s.toDoubleOrNull())
        DataType.DATA_TYPE_BOOLEAN -> TypedValue(bool_value = s.toBooleanStrictOrNull())
        DataType.DATA_TYPE_BINARY -> TypedValue(binary_value = s.decodeBase64() ?: s.encodeUtf8())
        else -> {
          when {
            ProtoJsonTemporal.isIsoDateLiteral(s) ->
              TypedValue(date_value = XPathTemporal.tryParseDate(s))
            ProtoJsonTemporal.isRfc3339TimestampLiteral(s) ->
              TypedValue(timestamp_value = ProtoJsonTemporal.parseRfc3339Timestamp(s))
            ProtoJsonTemporal.isIsoTimeLiteral(s) ->
              TypedValue(time_value = XPathTemporal.tryParseTime(s))
            else -> TypedValue(string_value = s)
          }
        }
      }
    }
    prim.booleanOrNull?.let {
      return TypedValue(bool_value = it)
    }
    return when (expectedType) {
      DataType.DATA_TYPE_DOUBLE -> TypedValue(double_value = prim.doubleOrNull)
      DataType.DATA_TYPE_INT64 -> TypedValue(int64_value = prim.longOrNull)
      DataType.DATA_TYPE_INT32 -> TypedValue(int32_value = prim.intOrNull)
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

  // Flat field-by-field TypedValue proto mapping for canonical and legacy JSON keys.
  @Suppress("CyclomaticComplexMethod")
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

  internal fun decodeTimeOfDay(obj: JsonObject): TimeOfDay =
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

  internal fun decodeGeoPointArray(arr: JsonArray): GeoPoint {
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

  internal fun decodeTimestampElement(element: JsonElement): Instant? {
    return when (val el = element) {
      is JsonPrimitive -> ProtoJsonTemporal.parseRfc3339Timestamp(el.content)
      is JsonObject ->
        ofEpochSecond(el.getProtoLongOrNull("seconds") ?: 0L, (el.getProtoInt("nanos")).toLong())
      else -> null
    }
  }

  internal fun decodeDateElement(element: JsonElement): Date? {
    return when (val el = element) {
      is JsonObject -> decodeDate(el)
      is JsonPrimitive -> XPathTemporal.tryParseDate(el.content)
      else -> null
    }
  }
}
