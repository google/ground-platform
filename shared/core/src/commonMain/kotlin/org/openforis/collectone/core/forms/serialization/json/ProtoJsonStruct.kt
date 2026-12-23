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
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * The JSON of a `google.protobuf.Struct`: the object it holds, as in the proto3 JSON mapping. A
 * struct is a map of names to `null`, numbers (doubles), strings, booleans, lists, and structs.
 */
internal object ProtoJsonStruct {
  fun toJson(struct: Map<String, *>): JsonObject =
    JsonObject(struct.mapValues { (_, value) -> valueToJson(value) })

  /** The struct of the JSON object [element], or null when it isn't an object. */
  fun fromJson(element: JsonElement): Map<String, *>? =
    (element as? JsonObject)?.mapValues { (_, value) -> valueFromJson(value) }

  private fun valueToJson(value: Any?): JsonElement =
    when (value) {
      null -> JsonNull
      is Boolean -> JsonPrimitive(value)
      is Number -> JsonPrimitive(value.toDouble())
      is String -> JsonPrimitive(value)
      is Map<*, *> ->
        JsonObject(value.entries.associate { (k, v) -> k.toString() to valueToJson(v) })
      is List<*> -> JsonArray(value.map(::valueToJson))
      else -> throw IllegalArgumentException("Not a google.protobuf.Value: $value")
    }

  private fun valueFromJson(element: JsonElement): Any? =
    when (element) {
      is JsonNull -> null
      is JsonObject -> element.mapValues { (_, value) -> valueFromJson(value) }
      is JsonArray -> element.map(::valueFromJson)
      is JsonPrimitive ->
        if (element.isString) element.content
        else element.booleanOrNull ?: element.doubleOrNull ?: element.content
    }
}
