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
import com.google.type.TimeOfDay
import com.squareup.wire.ofEpochSecond
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.proto.forms.GeoShape
import org.openforis.collectone.proto.forms.GeoTrace
import org.openforis.collectone.proto.forms.RecordInstance
import org.openforis.collectone.proto.forms.RecordMetadata
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.RecordNodeList
import org.openforis.collectone.proto.forms.RecordSchema
import org.openforis.collectone.proto.forms.TypedValue
import org.openforis.collectone.proto.forms.TypedValueList

class RecordInstanceUnitTest {

  @Test
  fun testDeserializeReadsFormIdAndVersion() {
    val record = XFormsXmlSerializer.deserializeRecordInstance(householdSubmissionXml)

    assertEquals("household_survey", record.form_id)
    assertEquals("20250201", record.form_version)
  }

  @Test
  fun testDeserializeReadsSubmissionMetadata() {
    val record = XFormsXmlSerializer.deserializeRecordInstance(householdSubmissionXml)

    val meta = assertNotNull(record.metadata)
    assertEquals("uuid:12345678-1234-4321-8765-123456789abc", meta.instance_id)
    assertEquals("android-device-99", meta.device_id)
    assertEquals("audit.csv", meta.audit_file_uri)
    assertNotNull(meta.start_time)
    assertNotNull(meta.end_time)
  }

  @Test
  fun testDeserializeReadsStringScalar() {
    assertEquals("Maria Gonzalez", householdField("head_name")?.string_value)
  }

  @Test
  fun testDeserializeReadsIntScalar() {
    assertEquals(5, householdField("household_size")?.int32_value)
  }

  @Test
  fun testDeserializeReadsDecimalScalar() {
    assertEquals(1450.75, householdField("monthly_income")?.double_value)
  }

  @Test
  fun testDeserializeReadsBooleanScalar() {
    assertEquals(true, householdField("has_electricity")?.bool_value)
  }

  @Test
  fun testDeserializeReadsDateScalar() {
    assertEquals(Date(year = 2025, month = 2, day = 15), householdField("survey_date")?.date_value)
  }

  @Test
  fun testDeserializeReadsTimeScalar() {
    assertEquals(
      TimeOfDay(hours = 14, minutes = 30, seconds = 0, nanos = 0),
      householdField("visit_time")?.time_value,
    )
  }

  @Test
  fun testSubmissionMetadataAndScalarsRoundTrip() {
    val record = XFormsXmlSerializer.deserializeRecordInstance(householdSubmissionXml)

    val serializedXml = XFormsXmlSerializer.serialize(record)

    assertEquals(record, XFormsXmlSerializer.deserializeRecordInstance(serializedXml))
  }

  private fun householdField(name: String): TypedValue? {
    val data =
      assertNotNull(XFormsXmlSerializer.deserializeRecordInstance(householdSubmissionXml).data_)
    return data.fields[name]?.scalar_value
  }

  private val householdSubmissionXml =
    """
    <?xml version="1.0" encoding="UTF-8"?>
    <data id="household_survey" version="20250201">
      <meta>
        <instanceID>uuid:12345678-1234-4321-8765-123456789abc</instanceID>
        <timeStart>2025-02-15T08:15:30.000Z</timeStart>
        <timeEnd>2025-02-15T08:45:10.000Z</timeEnd>
        <deviceID>android-device-99</deviceID>
        <audit>audit.csv</audit>
      </meta>
      <head_name>Maria Gonzalez</head_name>
      <household_size>5</household_size>
      <monthly_income>1450.75</monthly_income>
      <has_electricity>true</has_electricity>
      <survey_date>2025-02-15</survey_date>
      <visit_time>14:30:00</visit_time>
    </data>
    """
      .trimIndent()

  @Test
  fun testGeospatialAndRepeatGroupsRoundTripWithSchema() {
    val xml =
      XFormsXmlSerializer.serialize(forestInventoryRecord, rootElementName = "forest_inventory")

    val deserialized =
      XFormsXmlSerializer.deserializeRecordInstance(xml, schema = forestInventorySchema)

    assertEquals(forestInventoryRecord, deserialized)
  }

  private val forestInventorySchema =
    RecordSchema(
      name = "forest_inventory",
      fields =
        listOf(
          FieldDefinition(name = "plot_location", type = DataType.DATA_TYPE_GEOPOINT),
          FieldDefinition(name = "transect_path", type = DataType.DATA_TYPE_GEOTRACE),
          FieldDefinition(name = "boundary_polygon", type = DataType.DATA_TYPE_GEOSHAPE),
          FieldDefinition(
            name = "equipment_used",
            type = DataType.DATA_TYPE_SELECT_MULTIPLE,
            is_repeated = true,
          ),
          FieldDefinition(
            name = "tree_measurement",
            type = DataType.DATA_TYPE_MESSAGE,
            is_repeated = true,
            fields =
              listOf(
                FieldDefinition(name = "species", type = DataType.DATA_TYPE_STRING),
                FieldDefinition(name = "dbh_cm", type = DataType.DATA_TYPE_DOUBLE),
              ),
          ),
        ),
    )

  private val forestInventoryRecord =
    RecordInstance(
      form_id = "forest_inventory",
      form_version = "1.0",
      metadata =
        RecordMetadata(
          instance_id = "uuid:forest-001",
          start_time = ofEpochSecond(1739600000L, 0L),
        ),
      data_ =
        RecordNode(
          fields =
            mapOf(
              "plot_location" to
                FieldValue(
                  scalar_value =
                    TypedValue(
                      geopoint_value =
                        GeoPoint(
                          latitude = -3.4653,
                          longitude = -62.2159,
                          altitude_meters = 85.5,
                          accuracy_meters = 3.2,
                        )
                    )
                ),
              "transect_path" to
                FieldValue(
                  scalar_value =
                    TypedValue(
                      geotrace_value =
                        GeoTrace(
                          points =
                            listOf(
                              GeoPoint(
                                latitude = -3.4653,
                                longitude = -62.2159,
                                altitude_meters = 85.0,
                                accuracy_meters = 3.0,
                              ),
                              GeoPoint(
                                latitude = -3.4660,
                                longitude = -62.2165,
                                altitude_meters = 86.0,
                                accuracy_meters = 3.5,
                              ),
                            )
                        )
                    )
                ),
              "boundary_polygon" to
                FieldValue(
                  scalar_value =
                    TypedValue(
                      geoshape_value =
                        GeoShape(
                          points =
                            listOf(
                              GeoPoint(
                                latitude = -3.4650,
                                longitude = -62.2150,
                                altitude_meters = 80.0,
                                accuracy_meters = 2.0,
                              ),
                              GeoPoint(
                                latitude = -3.4670,
                                longitude = -62.2150,
                                altitude_meters = 81.0,
                                accuracy_meters = 2.0,
                              ),
                              GeoPoint(
                                latitude = -3.4670,
                                longitude = -62.2170,
                                altitude_meters = 82.0,
                                accuracy_meters = 2.0,
                              ),
                              GeoPoint(
                                latitude = -3.4650,
                                longitude = -62.2150,
                                altitude_meters = 80.0,
                                accuracy_meters = 2.0,
                              ),
                            )
                        )
                    )
                ),
              "equipment_used" to
                FieldValue(
                  list_value =
                    TypedValueList(
                      values =
                        listOf(
                          TypedValue(string_value = "caliper"),
                          TypedValue(string_value = "laser_rangefinder"),
                          TypedValue(string_value = "gps_rover"),
                        )
                    )
                ),
              "tree_measurement" to
                FieldValue(
                  repeat_value =
                    RecordNodeList(
                      nodes =
                        listOf(
                          RecordNode(
                            fields =
                              mapOf(
                                "species" to
                                  FieldValue(
                                    scalar_value = TypedValue(string_value = "Bertholletia excelsa")
                                  ),
                                "dbh_cm" to
                                  FieldValue(scalar_value = TypedValue(double_value = 112.4)),
                              )
                          ),
                          RecordNode(
                            fields =
                              mapOf(
                                "species" to
                                  FieldValue(
                                    scalar_value = TypedValue(string_value = "Hevea brasiliensis")
                                  ),
                                "dbh_cm" to
                                  FieldValue(scalar_value = TypedValue(double_value = 48.2)),
                              )
                          ),
                        )
                    )
                ),
            )
        ),
    )

  @Test
  fun testOdkBinaryFilenameSerializesAsElementText() {
    // In ODK Collect / KoboToolbox / OpenRosa submissions, binary fields emit the attachment
    // filename directly inside the XML element (<photo>capture_001.jpg</photo>) while the media
    // bytes travel as a separate multipart/form-data part.
    val xml = XFormsXmlSerializer.serialize(photoRecord)

    assertContains(xml, "<photo>capture_001.jpg</photo>", message = "Actual XML: $xml")
  }

  @Test
  fun testOdkBinaryFilenameRoundTripsWithSchema() {
    val schema =
      RecordSchema(
        name = "data",
        fields = listOf(FieldDefinition(name = "photo", type = DataType.DATA_TYPE_BINARY)),
      )
    val xml = XFormsXmlSerializer.serialize(photoRecord)

    val deserialized = XFormsXmlSerializer.deserializeRecordInstance(xml, schema = schema)

    assertEquals(photoRecord, deserialized)
  }

  private val photoRecord =
    RecordInstance(
      form_id = "photo_survey",
      data_ =
        RecordNode(
          fields =
            mapOf(
              "photo" to
                FieldValue(scalar_value = TypedValue(binary_value = "capture_001.jpg".encodeUtf8()))
            )
        ),
    )

  @Test
  fun testRawBinaryBytesRoundTripWithoutCorruption() {
    // When raw non-UTF-8 bytes (e.g. a PNG/JPEG header with 0x89, 0xFF, 0x00) are stored in
    // binary_value, ByteString.utf8() would replace invalid sequences with U+FFFD. Verify that
    // standalone XML serialization preserves raw bytes byte-for-byte.
    val schema =
      RecordSchema(
        name = "data",
        fields = listOf(FieldDefinition(name = "signature", type = DataType.DATA_TYPE_BINARY)),
      )
    val rawBytes =
      ByteString.of(
        0x89.toByte(),
        0x50.toByte(),
        0x4E.toByte(),
        0x47.toByte(),
        0x0D.toByte(),
        0x0A.toByte(),
        0x1A.toByte(),
        0x0A.toByte(),
        0xFF.toByte(),
        0xD8.toByte(),
        0x00.toByte(),
      )
    val record =
      RecordInstance(
        form_id = "sig_survey",
        data_ =
          RecordNode(
            fields =
              mapOf("signature" to FieldValue(scalar_value = TypedValue(binary_value = rawBytes)))
          ),
      )

    val xml = XFormsXmlSerializer.serialize(record)
    val deserialized = XFormsXmlSerializer.deserializeRecordInstance(xml, schema = schema)
    assertEquals(
      rawBytes,
      deserialized.data_?.fields?.get("signature")?.scalar_value?.binary_value,
      "Raw non-UTF-8 binary_value must round-trip through XML without U+FFFD corruption",
    )
  }
}
