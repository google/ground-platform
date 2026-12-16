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
package org.openforis.collectone.server.web

import com.google.type.Color
import com.google.type.Date
import com.google.type.TimeOfDay
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi
import com.squareup.wire.WireJsonAdapterFactory

/**
 * Moshi for proto JSON of Wire messages.
 *
 * `google.type.Color`, `google.type.Date` and `google.type.TimeOfDay` get explicit adapters:
 * grpc-protobuf (needed by Armeria) puts protobuf-java classes with the same names on the
 * classpath, which confuses the reflection behind [WireJsonAdapterFactory].
 */
internal val protoJsonMoshi: Moshi =
  Moshi.Builder()
    .add(Color::class.java, ColorAdapter)
    .add(
      Date::class.java,
      IntFieldsAdapter(listOf("year", "month", "day"), { Date(it[0], it[1], it[2]) }) {
        listOf(it.year, it.month, it.day)
      },
    )
    .add(
      TimeOfDay::class.java,
      IntFieldsAdapter(
        listOf("hours", "minutes", "seconds", "nanos"),
        { TimeOfDay(it[0], it[1], it[2], it[3]) },
      ) {
        listOf(it.hours, it.minutes, it.seconds, it.nanos)
      },
    )
    .add(WireJsonAdapterFactory())
    .build()

/**
 * Proto JSON adapter for a message made only of `int32` fields named [names]. Like Wire, it omits
 * zero values when writing.
 */
private class IntFieldsAdapter<T : Any>(
  private val names: List<String>,
  private val create: (List<Int>) -> T,
  private val values: (T) -> List<Int>,
) : JsonAdapter<T>() {
  override fun fromJson(reader: JsonReader): T? {
    if (reader.peek() == JsonReader.Token.NULL) return reader.nextNull()
    val fields = IntArray(names.size)
    reader.beginObject()
    while (reader.hasNext()) {
      val index = names.indexOf(reader.nextName())
      if (index >= 0) fields[index] = reader.nextInt() else reader.skipValue()
    }
    reader.endObject()
    return create(fields.toList())
  }

  override fun toJson(writer: JsonWriter, value: T?) {
    if (value == null) {
      writer.nullValue()
      return
    }
    writer.beginObject()
    names
      .zip(values(value))
      .filter { it.second != 0 }
      .forEach { writer.name(it.first).value(it.second) }
    writer.endObject()
  }
}

/**
 * Proto JSON adapter for `google.type.Color`: `{"red": 0.1, "green": 0.2, "blue": 0.3}`, with
 * `alpha` (a `google.protobuf.FloatValue`) as a bare number when it is set. Like Wire, it omits
 * zero channels when writing.
 */
private object ColorAdapter : JsonAdapter<Color>() {
  override fun fromJson(reader: JsonReader): Color? {
    if (reader.peek() == JsonReader.Token.NULL) return reader.nextNull()
    var red = 0f
    var green = 0f
    var blue = 0f
    var alpha: Float? = null
    reader.beginObject()
    while (reader.hasNext()) {
      val name = reader.nextName()
      if (name !in CHANNELS || reader.peek() == JsonReader.Token.NULL) {
        reader.skipValue()
        continue
      }
      val value = reader.nextDouble().toFloat()
      when (name) {
        "red" -> red = value
        "green" -> green = value
        "blue" -> blue = value
        else -> alpha = value
      }
    }
    reader.endObject()
    return Color(red = red, green = green, blue = blue, alpha = alpha)
  }

  override fun toJson(writer: JsonWriter, value: Color?) {
    if (value == null) {
      writer.nullValue()
      return
    }
    writer.beginObject()
    listOf("red" to value.red, "green" to value.green, "blue" to value.blue)
      .filter { it.second != 0f }
      .forEach { writer.name(it.first).value(it.second) }
    value.alpha?.let { writer.name("alpha").value(it) }
    writer.endObject()
  }

  private val CHANNELS = setOf("red", "green", "blue", "alpha")
}
