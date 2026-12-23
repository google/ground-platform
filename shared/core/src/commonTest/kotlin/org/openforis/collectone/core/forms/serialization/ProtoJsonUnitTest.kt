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

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.openforis.collectone.core.forms.buildRecordInstance
import org.openforis.collectone.proto.forms.ChoiceItem
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.proto.forms.ViewComponent
import org.openforis.collectone.proto.forms.ViewDef

class ProtoJsonUnitTest {

  @Test
  fun customExtensions_roundTripThroughProtoJsonAndTextProto() {
    val extensions =
      mapOf(
        "vendor" to
          mapOf(
            "name" to "acme",
            "weight" to 2.5,
            "enabled" to true,
            "note" to null,
            "tags" to listOf("a", 1.0, false, null, mapOf("k" to "v"), listOf("nested")),
          ),
        "empty" to emptyMap<String, Any?>(),
      )
    val formDef =
      FormDef(
        form_id = "f",
        custom_extensions = extensions,
        view =
          ViewDef(
            components =
              listOf(
                ViewComponent(
                  control = ControlDef(field_ref = "q", custom_extensions = mapOf("widget" to "x"))
                )
              )
          ),
      )

    val json = ProtoJsonSerializer.serializeFormDef(formDef)
    assertContains(json, "\"customExtensions\"")
    assertEquals(formDef, ProtoJsonSerializer.deserializeFormDef(json))
    assertEquals(
      formDef,
      TextProtoSerializer.deserializeFormDef(TextProtoSerializer.serializeFormDef(formDef)),
    )
  }

  @Test
  fun testFormDefJsonRoundTrip() {
    val sample =
      """
      form_id: "tree_survey"
      title: "Tree Survey"
      version: "2026091701"
      model {
        primary_instance {
          record_schema {
            name: "data"
            title: "Tree Survey"
            fields { name: "species" type: DATA_TYPE_STRING }
            fields { name: "height_m" type: DATA_TYPE_DOUBLE }
          }
        }
        bindings { field_path: "species" type: DATA_TYPE_STRING required_expression: "true()" }
        bindings { field_path: "height_m" type: DATA_TYPE_DOUBLE }
      }
      view {
        components {
          control { field_ref: "species" type: CONTROL_TYPE_INPUT label { text: "Tree Species" } }
        }
        components {
          control { field_ref: "height_m" type: CONTROL_TYPE_INPUT label { text: "Height (meters)" } }
        }
      }
      """
        .trimIndent()

    val formDef = TextProtoSerializer.deserializeFormDef(sample)
    val json = ProtoJsonSerializer.serializeFormDef(formDef)

    assertContains(json, "\"formId\": \"tree_survey\"")
    assertContains(json, "\"title\": \"Tree Survey\"")
    assertContains(json, "\"fieldPath\": \"species\"")

    val decodedFormDef = ProtoJsonSerializer.deserializeFormDef(json)
    assertEquals(formDef, decodedFormDef)

    // Also test snake_case JSON round-trip
    val snakeJson = ProtoJsonSerializer.serializeFormDef(formDef, preserveProtoFieldNames = true)
    assertContains(snakeJson, "\"form_id\": \"tree_survey\"")
    assertEquals(formDef, ProtoJsonSerializer.deserializeFormDef(snakeJson))
  }

  @Test
  fun testRecordInstanceRichTypesJsonRoundTrip() {
    val record =
      buildRecordInstance(
        formId = "baobab_survey",
        version = "2026091701",
        instanceId = "uuid:8f7e6d5c-4b3a-2109-8765-4321fedcba98",
        deviceId = "android-pixel-9",
      ) {
        string("species", "Adansonia digitata")
        int32("tree_count", 12)
        int64("sensor_id", 9876543210123L)
        double("height_m", 24.8)
        bool("is_protected", true)
        date("survey_date", 2026, 9, 18)
        time("survey_time", 14, 30, 15)
        timestamp("captured_at", 1789733415L, 123000000L)
        geopoint("location", -18.7669, 46.8691, 120.5, 3.2)
        geoshape(
          "canopy_boundary",
          GeoPoint(latitude = 0.0, longitude = 0.0),
          GeoPoint(latitude = 0.0, longitude = 1.0),
          GeoPoint(latitude = 1.0, longitude = 1.0),
          GeoPoint(latitude = 0.0, longitude = 0.0),
        )
        multiSelect("tags", "ancient", "flowering")
        node("soil") { string("ph_category", "neutral") }
      }

    val json = ProtoJsonSerializer.serializeRecordInstance(record)
    assertContains(json, "\"formId\": \"baobab_survey\"")
    assertContains(json, "\"species\": \"Adansonia digitata\"")
    assertContains(json, "\"tree_count\": 12")
    assertContains(json, "\"sensor_id\": 9876543210123")
    assertContains(json, "\"height_m\": 24.8")
    assertContains(json, "\"is_protected\": true")
    assertContains(json, "\"survey_date\": \"2026-09-18\"")
    assertContains(json, "\"survey_time\": \"14:30:15\"")
    assertContains(json, "\"captured_at\": \"2026-09-18T12:10:15.123Z\"")
    assertContains(json, "\"ph_category\": \"neutral\"")
    kotlin.test.assertFalse(json.contains("\"scalarValue\""))
    kotlin.test.assertFalse(json.contains("\"stringValue\""))
    kotlin.test.assertFalse(json.contains("\"fields\""))

    val decoded = ProtoJsonSerializer.deserializeRecordInstance(json)
    assertEquals(record, decoded)
  }

  @Test
  fun testLegacyCanonicalProtoJsonBackwardsCompatibility() {
    val legacyJson =
      """
      {
        "formId": "baobab_survey",
        "formVersion": "2026091701",
        "metadata": {
          "instanceId": "uuid:test-1234",
          "deviceId": "device-abc"
        },
        "data": {
          "fields": {
            "species": {
              "scalarValue": { "stringValue": "Adansonia digitata" }
            },
            "height_m": {
              "scalarValue": { "doubleValue": 24.8 }
            },
            "location": {
              "scalarValue": {
                "geopointValue": {
                  "latitude": -18.7669,
                  "longitude": 46.8691,
                  "altitudeMeters": 120.5,
                  "accuracyMeters": 3.2
                }
              }
            }
          }
        }
      }
      """
        .trimIndent()

    val expected =
      buildRecordInstance(formId = "baobab_survey", version = "2026091701") {
        string("species", "Adansonia digitata")
        double("height_m", 24.8)
        geopoint("location", -18.7669, 46.8691, 120.5, 3.2)
      }

    assertEquals(expected, ProtoJsonSerializer.deserializeRecordInstance(legacyJson))
  }

  @Test
  fun legacyRepeatValue_isSkipped_andTheOtherFieldsAreKept() {
    val tree = """{"fields": {"dbh": {"scalarValue": {"doubleValue": 1.5}}}}"""
    val repeat = """{"repeatValue": {"nodes": [$tree]}}"""
    val species = """{"scalarValue": {"stringValue": "Adansonia digitata"}}"""
    val slope = """{"scalarValue": {"int32Value": 4}}"""
    val plot = """{"nodeValue": {"fields": {"trees": $repeat, "slope": $slope}}}"""
    val expected =
      buildRecordInstance(formId = "f", version = "1") {
          string("species", "Adansonia digitata")
          node("plot") { int32("slope", 4) }
        }
        .copy(metadata = null)

    // Fields as an object, then as `key`/`value` entries.
    val asObject = """{"fields": {"species": $species, "trees": $repeat, "plot": $plot}}"""
    val asEntries =
      """{"fields": [{"key": "species", "value": $species}, {"key": "trees", "value": $repeat},""" +
        """ {"key": "plot", "value": $plot}]}"""
    listOf(asObject, asEntries).forEach { data ->
      val json = """{"formId": "f", "formVersion": "1", "data": $data}"""
      assertEquals(expected, ProtoJsonSerializer.deserializeRecordInstance(json))
    }
  }

  @Test
  fun testInvalidJsonThrowsIllegalArgumentException() {
    assertFailsWith<IllegalArgumentException> {
      ProtoJsonSerializer.deserializeFormDef("{not valid json")
    }
    assertFailsWith<IllegalArgumentException> {
      ProtoJsonSerializer.deserializeRecordInstance("[]")
    }
  }

  @Test
  fun testNonFiniteDoublesSerializeAsQuotedStrings() {
    val record =
      buildRecordInstance(formId = "baobab_survey", version = "2026091701") {
        double("not_a_number", Double.NaN)
        double("positive_infinity", Double.POSITIVE_INFINITY)
        double("negative_infinity", Double.NEGATIVE_INFINITY)
        double("finite", 24.8)
      }

    val json = ProtoJsonSerializer.serializeRecordInstance(record)

    // Proto3 canonical JSON requires quoted strings here. The previous implementation appended
    // ".0" to any token without a decimal point, emitting the bare literals `NaN.0` and
    // `Infinity.0` and producing a document that could not be parsed at all.
    assertContains(json, "\"not_a_number\": \"NaN\"")
    assertContains(json, "\"positive_infinity\": \"Infinity\"")
    assertContains(json, "\"negative_infinity\": \"-Infinity\"")
    assertContains(json, "\"finite\": 24.8")
    kotlin.test.assertFalse(json.contains("NaN.0"), "NaN must not be emitted as a bare literal")
    kotlin.test.assertFalse(
      json.contains("Infinity.0"),
      "Infinity must not be emitted as a bare literal",
    )

    // The output must be valid JSON. This threw before the fix.
    val decoded = ProtoJsonSerializer.deserializeRecordInstance(json)
    assertEquals(24.8, decoded.data_?.fields?.get("finite")?.scalar_value?.double_value)
  }

  @Test
  fun formDef_cascadingSelect_keepsParentsAndOrder() {
    val formDef = cascadingSelectForm()

    val decoded =
      ProtoJsonSerializer.deserializeFormDef(ProtoJsonSerializer.serializeFormDef(formDef))

    assertEquals(formDef, decoded)
  }

  private fun cascadingSelectForm(): FormDef =
    FormDef(
      form_id = "cascade",
      view =
        ViewDef(
          components =
            listOf(
              ViewComponent(
                id = "district",
                sort_order = 1,
                control =
                  ControlDef(
                    field_ref = "/data/district",
                    parent_question_key = "region",
                    choices =
                      listOf(
                        ChoiceItem(value_ = "d1", parent_value = "r1", id = "d1", sort_order = 2)
                      ),
                  ),
              )
            )
        ),
    )
}
