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

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import org.openforis.collectone.core.forms.xpath.model.XPathTemporal
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.TypedValue

/**
 * Encodes record nodes, field values, and typed values as the compact JSON of a record instance.
 */
internal object ProtoJsonRecordEncoder {
  private const val MAX_SAFE_JS_INTEGER = 9007199254740991L

  internal fun encodeRecordNode(msg: RecordNode, snake: Boolean): JsonObject {
    val mapObj = linkedMapOf<String, JsonElement>()
    msg.fields.forEach { (key, value) ->
      encodeFieldValueElement(value, snake)?.let { mapObj[key] = it }
    }
    return JsonObject(mapObj)
  }

  private fun encodeFieldValueElement(msg: FieldValue, snake: Boolean): JsonElement? =
    when {
      msg.scalar_value != null -> encodeTypedValueElement(msg.scalar_value, snake)
      msg.list_value != null ->
        JsonArray(msg.list_value.values.mapNotNull { encodeTypedValueElement(it, snake) })
      msg.node_value != null -> encodeRecordNode(msg.node_value, snake)
      msg.repeat_value != null ->
        JsonArray(msg.repeat_value.nodes.map { encodeRecordNode(it, snake) })
      else -> null
    }

  @OptIn(ExperimentalSerializationApi::class)
  private fun formatDoublePrimitive(value: Double): JsonPrimitive {
    // Proto3 canonical JSON encodes non-finite doubles as quoted strings. They must be handled
    // before the "add a decimal point" normalization below, which would otherwise turn the token
    // "NaN" into the unquoted literal `NaN.0` -- output that no JSON parser can read.
    if (value.isNaN()) return JsonPrimitive("NaN")
    if (value == Double.POSITIVE_INFINITY) return JsonPrimitive("Infinity")
    if (value == Double.NEGATIVE_INFINITY) return JsonPrimitive("-Infinity")
    val s = value.toString()
    val formatted =
      if (!s.contains('.') && !s.contains('e') && !s.contains('E')) {
        "$s.0"
      } else {
        s
      }
    return JsonUnquotedLiteral(formatted)
  }

  internal fun encodeTypedValueElement(msg: TypedValue, snake: Boolean): JsonElement? =
    when {
      msg.string_value != null -> {
        val str = msg.string_value
        if (ProtoJsonTemporal.looksLikeTemporalLiteral(str)) {
          JsonObject(mapOf("string" to JsonPrimitive(str)))
        } else {
          JsonPrimitive(str)
        }
      }
      msg.int32_value != null -> JsonPrimitive(msg.int32_value)
      msg.int64_value != null -> {
        val v = msg.int64_value
        if (
          v !in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong() &&
            v in -MAX_SAFE_JS_INTEGER..MAX_SAFE_JS_INTEGER
        ) {
          JsonPrimitive(v)
        } else {
          val keyName = if (snake) "int64_value" else "int64"
          JsonObject(mapOf(keyName to JsonPrimitive(v.toString())))
        }
      }
      msg.double_value != null -> formatDoublePrimitive(msg.double_value)
      msg.bool_value != null -> JsonPrimitive(msg.bool_value)
      msg.date_value != null -> JsonPrimitive(XPathTemporal.formatDate(msg.date_value))
      msg.time_value != null -> JsonPrimitive(ProtoJsonTemporal.formatIsoTimeOfDay(msg.time_value))
      msg.timestamp_value != null ->
        JsonPrimitive(ProtoJsonTemporal.formatRfc3339Timestamp(msg.timestamp_value))
      msg.geopoint_value != null -> encodeGeoPointArray(msg.geopoint_value)
      msg.binary_value != null ->
        JsonObject(mapOf("base64" to JsonPrimitive(msg.binary_value.base64())))
      msg.geotrace_value != null -> {
        val pts = msg.geotrace_value.points
        val coordsArray = JsonArray(pts.map { encodeGeoPointArray(it) })
        if (pts.isNotEmpty() && (pts.size < 4 || pts.first() != pts.last())) {
          coordsArray
        } else {
          JsonObject(mapOf("geotrace" to coordsArray))
        }
      }
      msg.geoshape_value != null -> {
        val pts = msg.geoshape_value.points
        val coordsArray = JsonArray(pts.map { encodeGeoPointArray(it) })
        if (pts.size >= 4 && pts.first() == pts.last()) {
          coordsArray
        } else {
          JsonObject(mapOf("geoshape" to coordsArray))
        }
      }
      else -> null
    }

  internal fun encodeGeoPointArray(msg: GeoPoint): JsonArray {
    val elements =
      mutableListOf<JsonElement>(
        formatDoublePrimitive(msg.latitude),
        formatDoublePrimitive(msg.longitude),
      )
    val alt = msg.altitude_meters ?: 0.0
    val acc = msg.accuracy_meters ?: 0.0
    if (alt != 0.0 || acc != 0.0) {
      elements.add(formatDoublePrimitive(alt))
      if (acc != 0.0) {
        elements.add(formatDoublePrimitive(acc))
      }
    }
    return JsonArray(elements)
  }
}
