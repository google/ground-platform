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
package org.openforis.collectone.v2.core.forms.serialization.json

import com.google.type.Date
import com.google.type.TimeOfDay
import com.squareup.wire.Instant
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import org.openforis.collectone.v2.core.forms.xpath.model.TemporalUtils

internal fun JsonObject.getProtoStringOrNull(snakeName: String): String? =
  (getProtoElement(snakeName) as? JsonPrimitive)?.content

internal fun JsonObject.getProtoString(snakeName: String): String =
  getProtoStringOrNull(snakeName) ?: ""

internal fun JsonObject.getProtoIntOrNull(snakeName: String): Int? {
  val prim = getProtoElement(snakeName) as? JsonPrimitive ?: return null
  return prim.intOrNull ?: prim.content.toIntOrNull()
}

internal fun JsonObject.getProtoInt(snakeName: String): Int = getProtoIntOrNull(snakeName) ?: 0

internal fun JsonObject.getProtoLongOrNull(snakeName: String): Long? {
  val prim = getProtoElement(snakeName) as? JsonPrimitive ?: return null
  return prim.longOrNull ?: prim.content.toLongOrNull()
}

internal fun JsonObject.getProtoDoubleOrNull(snakeName: String): Double? {
  val prim = getProtoElement(snakeName) as? JsonPrimitive ?: return null
  return prim.doubleOrNull ?: prim.content.toDoubleOrNull()
}

internal fun JsonObject.getProtoDouble(snakeName: String): Double =
  getProtoDoubleOrNull(snakeName) ?: 0.0

internal fun JsonObject.getProtoBooleanOrNull(snakeName: String): Boolean? {
  val prim = getProtoElement(snakeName) as? JsonPrimitive ?: return null
  return prim.booleanOrNull ?: prim.content.toBooleanStrictOrNull()
}

internal fun JsonObject.getProtoObject(snakeName: String): JsonObject? =
  getProtoElement(snakeName) as? JsonObject

internal fun JsonObject.getProtoObjects(snakeName: String): List<JsonObject> =
  (getProtoElement(snakeName) as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()

internal fun JsonObject.getProtoTimestamp(snakeName: String): Instant? =
  getProtoElement(snakeName)?.let(ProtoJsonTypedValueDecoder::decodeTimestampElement)

internal fun JsonObject.getProtoDate(snakeName: String): Date? =
  getProtoElement(snakeName)?.let(ProtoJsonTypedValueDecoder::decodeDateElement)

internal fun JsonObject.getProtoTimeOfDay(snakeName: String): TimeOfDay? {
  return when (val el = getProtoElement(snakeName)) {
    is JsonObject -> ProtoJsonTypedValueDecoder.decodeTimeOfDay(el)
    is JsonPrimitive -> TemporalUtils.tryParseTime(el.content)
    else -> null
  }
}
