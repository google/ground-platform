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
package org.openforis.collectone.core.forms.serialization

import com.google.type.Date
import com.squareup.wire.ProtoAdapter
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okio.ByteString
import org.openforis.collectone.core.forms.serialization.json.ProtoJsonCodec
import org.openforis.collectone.core.forms.serialization.json.ProtoJsonFieldReader
import org.openforis.collectone.core.forms.serialization.json.ProtoJsonRecordDecoder
import org.openforis.collectone.core.forms.serialization.json.ProtoJsonRecordEncoder
import org.openforis.collectone.core.forms.serialization.json.ProtoJsonStruct
import org.openforis.collectone.core.forms.serialization.json.ProtoJsonTemporal
import org.openforis.collectone.core.forms.serialization.json.ProtoJsonTypeMapping
import org.openforis.collectone.core.forms.serialization.json.ProtoJsonTypedValueDecoder
import org.openforis.collectone.core.forms.xpath.model.XPathTemporal
import org.openforis.collectone.core.proto.schema.CoreProtoSchema
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.proto.forms.GeoShape
import org.openforis.collectone.proto.forms.GeoTrace
import org.openforis.collectone.proto.forms.RecordInstance
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.RecordSchema
import org.openforis.collectone.proto.forms.TypedValue

/**
 * Serializer and deserializer between ProtoForms Protocol Buffer models ([FormDef] and
 * [RecordInstance]) and ProtoJSON.
 *
 * Uses a compact, human-debuggable flattened mapping (modeled after `google.protobuf.Struct` /
 * `google.protobuf.Value` in the
 * [Proto3 JSON Specification](https://protobuf.dev/programming-guides/proto3/#json)) for dynamic
 * form records ([RecordNode], [FieldValue], [TypedValue]) and geospatial coordinates:
 * - [RecordNode] maps directly to a flat JSON object (`{"species": "Adansonia digitata",
 *   "height_m": 24.8}`) without intermediate `"fields"`, `"scalarValue"`, or `"stringValue"`
 *   wrapper objects.
 * - Nested groups ([FieldValue.node_value]) serialize as nested JSON objects, repeat groups
 *   ([FieldValue.repeat_value]) as JSON arrays of objects, and multi-select lists
 *   ([FieldValue.list_value]) as JSON arrays of scalar values.
 * - [GeoPoint] values serialize as compact `[lat, lon]` or `[lat, lon, alt, acc]` coordinate
 *   arrays, and [GeoTrace] / [GeoShape] values serialize as 2D coordinate arrays `[[lat, lon],
 *   ...]`.
 * - Deserialization accepts both the flattened representation and legacy canonical ProtoJSON
 *   wrapper objects (`fields`, `scalarValue`, `stringValue`, `{"latitude": ..., "longitude":
 *   ...}`).
 * - Timestamps are RFC 3339 strings and dates `YYYY-MM-DD` strings.
 *
 * Every other message maps field by field through [ProtoJsonCodec], from the schema generated out
 * of the `.proto` files; [FormCodecRules] lists where the format departs from the plain mapping.
 */
public object ProtoJsonSerializer {
  @OptIn(ExperimentalSerializationApi::class)
  private val prettyJson = Json {
    prettyPrint = true
    prettyPrintIndent = "  "
  }

  private val compactJson = Json { prettyPrint = false }

  /** Formats a [FormDef] protobuf message into a JSON string. */
  public fun serializeFormDef(
    formDef: FormDef,
    prettyPrint: Boolean = true,
    preserveProtoFieldNames: Boolean = false,
  ): String = format(codec.write(FormDef.ADAPTER, formDef, preserveProtoFieldNames), prettyPrint)

  /** Parses a JSON string into a [FormDef] protobuf message. */
  public fun deserializeFormDef(json: String): FormDef =
    codec.read(FormDef.ADAPTER, parseObject(json, "FormDef"), formFieldReaders)

  /** Formats a [RecordInstance] protobuf message into a JSON string. */
  public fun serializeRecordInstance(
    record: RecordInstance,
    prettyPrint: Boolean = true,
    preserveProtoFieldNames: Boolean = false,
  ): String =
    format(codec.write(RecordInstance.ADAPTER, record, preserveProtoFieldNames), prettyPrint)

  /**
   * Parses a JSON string into a [RecordInstance] protobuf message.
   *
   * Optionally accepts [formDef] or [schema] to guide exact field type disambiguation when
   * deserializing flattened JSON values.
   */
  public fun deserializeRecordInstance(
    json: String,
    formDef: FormDef? = null,
    schema: RecordSchema? = formDef?.model?.primary_instance?.record_schema,
  ): RecordInstance {
    val schemaFields = ProtoJsonRecordDecoder.buildSchemaFieldMap(formDef, schema)
    val dataReader = ProtoJsonFieldReader { element, _ ->
      (element as? JsonObject)?.let {
        RecordNode.ADAPTER.encodeByteString(
          ProtoJsonRecordDecoder.decodeRecordNode(it, schemaFields)
        )
      }
    }
    return codec.read(
      RecordInstance.ADAPTER,
      parseObject(json, "RecordInstance"),
      formFieldReaders + ("RecordInstance.data" to dataReader),
    )
  }

  private fun format(json: JsonObject, prettyPrint: Boolean): String =
    if (prettyPrint) prettyJson.encodeToString(JsonObject.serializer(), json)
    else compactJson.encodeToString(JsonObject.serializer(), json)

  private fun parseObject(json: String, messageName: String): JsonObject {
    val element =
      try {
        compactJson.parseToJsonElement(json)
      } catch (e: SerializationException) {
        throw IllegalArgumentException("Invalid JSON: ${e.message}", e)
      }
    return element as? JsonObject
      ?: throw IllegalArgumentException("Expected JSON object at root for $messageName")
  }

  /** Message types with their own JSON shape (see the class documentation). */
  private val typeMappings: Map<String, ProtoJsonTypeMapping> =
    mapOf(
      "openforis.collectone.v1.forms.RecordNode" to
        typeMapping(
          RecordNode.ADAPTER,
          toJson = ProtoJsonRecordEncoder::encodeRecordNode,
          fromJson = {
            (it as? JsonObject)?.let { node -> ProtoJsonRecordDecoder.decodeRecordNode(node) }
          },
        ),
      "openforis.collectone.v1.forms.TypedValue" to
        typeMapping(
          TypedValue.ADAPTER,
          toJson = ProtoJsonRecordEncoder::encodeTypedValueElement,
          fromJson = { ProtoJsonTypedValueDecoder.decodeTypedValueElement(it) },
        ),
      "openforis.collectone.v1.forms.GeoPoint" to
        typeMapping(
          GeoPoint.ADAPTER,
          toJson = { point, _ -> ProtoJsonRecordEncoder.encodeGeoPointArray(point) },
          fromJson = ProtoJsonTypedValueDecoder::decodeGeoPointElement,
        ),
      "google.protobuf.Timestamp" to
        typeMapping(
          ProtoAdapter.INSTANT,
          toJson = { instant, _ ->
            JsonPrimitive(ProtoJsonTemporal.formatRfc3339Timestamp(instant))
          },
          fromJson = ProtoJsonTypedValueDecoder::decodeTimestampElement,
        ),
      // ProtoJSON writes a Struct as the JSON object it holds.
      "google.protobuf.Struct" to
        object : ProtoJsonTypeMapping {
          override fun write(message: ByteString, preserveProtoFieldNames: Boolean): JsonElement? =
            ProtoAdapter.STRUCT_MAP.decode(message)?.let(ProtoJsonStruct::toJson)

          override fun read(element: JsonElement): ByteString? =
            ProtoJsonStruct.fromJson(element)?.let(ProtoAdapter.STRUCT_MAP::encodeByteString)
        },
      "google.type.Date" to
        typeMapping(
          Date.ADAPTER,
          toJson = { date, _ -> JsonPrimitive(XPathTemporal.formatDate(date)) },
          fromJson = ProtoJsonTypedValueDecoder::decodeDateElement,
        ),
    )

  /** Default values are typed by the record schema read before them. */
  private val formFieldReaders =
    mapOf(
      "PrimaryInstance.default_values" to
        ProtoJsonFieldReader { element, primaryInstance ->
          val schema =
            (primaryInstance.values("record_schema").singleOrNull() as ByteString?)?.let(
              RecordSchema.ADAPTER::decode
            )
          (element as? JsonObject)?.let {
            val schemaFields = schema?.fields?.associateBy { f -> f.name } ?: emptyMap()
            RecordNode.ADAPTER.encodeByteString(
              ProtoJsonRecordDecoder.decodeRecordNode(it, schemaFields)
            )
          }
        }
    )

  private val codec = ProtoJsonCodec(CoreProtoSchema, FormCodecRules, typeMappings)

  private fun <M : Any> typeMapping(
    adapter: ProtoAdapter<M>,
    toJson: (M, Boolean) -> JsonElement?,
    fromJson: (JsonElement) -> M?,
  ): ProtoJsonTypeMapping =
    object : ProtoJsonTypeMapping {
      override fun write(message: ByteString, preserveProtoFieldNames: Boolean): JsonElement? =
        toJson(adapter.decode(message), preserveProtoFieldNames)

      override fun read(element: JsonElement): ByteString? =
        fromJson(element)?.let(adapter::encodeByteString)
    }
}
