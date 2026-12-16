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
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.RecordSchema
import org.openforis.collectone.proto.forms.TypedValue
import org.openforis.collectone.proto.forms.TypedValueList

/**
 * An empty element in submission XML is an unanswered question. For a typed (non-string) field it
 * must read as an unset [TypedValue], not as `0`, `false`, a zero date, or the point `0 0`, and it
 * must be written back as an empty element.
 */
class RecordInstanceBlankValueTest {

  @Test
  fun testEmptyElementOfEachTypedFieldReadsAsUnsetValue() {
    for (type in TYPED_FIELD_TYPES) {
      for (element in BLANK_ELEMENTS) {
        assertEquals(
          expected = FieldValue(scalar_value = TypedValue()),
          actual = parseAnswer(element, type),
          message = "$type from $element",
        )
      }
    }
  }

  @Test
  fun testMalformedNonBlankTypedValuesAreDroppedAsUnset() {
    val invalidSamples =
      mapOf(
        DataType.DATA_TYPE_INT32 to listOf("abc", "12.5", "99999999999999"),
        DataType.DATA_TYPE_INT64 to listOf("abc", "12.5"),
        DataType.DATA_TYPE_DOUBLE to listOf("abc", "NaN", "Infinity"),
        DataType.DATA_TYPE_BOOLEAN to listOf("maybe", "2", "truthy"),
        DataType.DATA_TYPE_DATE to listOf("not-a-date", "2026-13-01", "2026-00-10", "0000-01-01"),
        DataType.DATA_TYPE_TIME to listOf("noon", "25:00:00", "12:60:00", "12:00:99"),
        DataType.DATA_TYPE_DATETIME to
          listOf("yesterday", "2026-13-01T00:00:00Z", "2026-01-01T25:00:00Z"),
        DataType.DATA_TYPE_GEOPOINT to listOf("here", "95.0 10.0", "10.0 200.0", "1.0 2.0 badalt"),
        DataType.DATA_TYPE_GEOTRACE to listOf("bad", "1.0 2.0;bad"),
        DataType.DATA_TYPE_GEOSHAPE to listOf("bad", "0 0;1 0;bad;0 0"),
        DataType.DATA_TYPE_BINARY to listOf("base64:!!!not-base64!!!"),
      )
    for ((type, inputs) in invalidSamples) {
      for (raw in inputs) {
        assertEquals(
          expected = FieldValue(scalar_value = TypedValue()),
          actual = parseAnswer("<answer>$raw</answer>", type),
          message = "Expected $type to drop malformed '$raw'",
        )
      }
    }
  }

  @Test
  fun testEmptyElementOfEachTypedFieldIsWrittenBackAsEmptyElement() {
    for (type in TYPED_FIELD_TYPES) {
      val record =
        XFormsXmlSerializer.deserializeRecordInstance(submission("<answer/>"), schemaOf(type))

      val xml = XFormsXmlSerializer.serialize(record)

      assertContains(xml, "<answer/>", message = "$type: $xml")
      assertEquals(
        expected = record,
        actual = XFormsXmlSerializer.deserializeRecordInstance(xml, schemaOf(type)),
        message = "$type",
      )
    }
  }

  @Test
  fun testEmptyElementIsDistinctFromZeroAnswer() {
    val zeroAnswers =
      mapOf(
        DataType.DATA_TYPE_INT32 to "0",
        DataType.DATA_TYPE_INT64 to "0",
        DataType.DATA_TYPE_DOUBLE to "0",
        DataType.DATA_TYPE_BOOLEAN to "false",
        DataType.DATA_TYPE_GEOPOINT to "0 0 0 0",
      )
    for ((type, text) in zeroAnswers) {
      val answered = parseAnswer("<answer>$text</answer>", type)
      val unanswered = parseAnswer("<answer/>", type)

      assertTrue(answered != unanswered, "$type: '$text' and an empty element read the same")
    }
    assertEquals(
      FieldValue(scalar_value = TypedValue(int32_value = 0)),
      parseAnswer("<answer>0</answer>", DataType.DATA_TYPE_INT32),
    )
    assertEquals(
      FieldValue(scalar_value = TypedValue(bool_value = false)),
      parseAnswer("<answer>false</answer>", DataType.DATA_TYPE_BOOLEAN),
    )
  }

  @Test
  fun testEmptyElementOfStringBackedFieldStaysEmptyString() {
    for (type in listOf(DataType.DATA_TYPE_STRING, DataType.DATA_TYPE_SELECT_ONE)) {
      assertEquals(
        expected = FieldValue(scalar_value = TypedValue(string_value = "")),
        actual = parseAnswer("<answer/>", type),
        message = "$type",
      )
    }
  }

  @Test
  fun testEmptyElementOfMultiSelectStaysEmptyList() {
    assertEquals(
      FieldValue(list_value = TypedValueList()),
      parseAnswer("<answer/>", DataType.DATA_TYPE_SELECT_MULTIPLE),
    )
  }

  @Test
  fun testEmptyElementWithoutSchemaStaysEmptyString() {
    val record = XFormsXmlSerializer.deserializeRecordInstance(submission("<answer/>"))

    assertEquals(
      FieldValue(scalar_value = TypedValue(string_value = "")),
      record.data_?.fields?.get("answer"),
    )
  }

  @Test
  fun testEmptyElementTypedByFormBindingReadsAsUnsetValue() {
    val formDef = XFormsXmlSerializer.deserializeFormDef(FORM_WITH_TYPED_BINDS)
    val submissionXml =
      """
      <data id="blank_answers">
        <age/>
        <visit_date></visit_date>
        <location> </location>
        <name/>
      </data>
      """
        .trimIndent()

    val record = XFormsXmlSerializer.deserializeRecordInstance(submissionXml, formDef = formDef)

    val fields = assertNotNull(record.data_).fields
    assertEquals(FieldValue(scalar_value = TypedValue()), fields["age"])
    assertEquals(FieldValue(scalar_value = TypedValue()), fields["visit_date"])
    assertEquals(FieldValue(scalar_value = TypedValue()), fields["location"])
    assertEquals(FieldValue(scalar_value = TypedValue(string_value = "")), fields["name"])
    val xml = XFormsXmlSerializer.serialize(record)
    for (name in listOf("age", "visit_date", "location", "name")) {
      assertContains(xml, "<$name/>", message = "$name: $xml")
    }
  }

  private fun parseAnswer(answerElement: String, type: DataType): FieldValue? =
    XFormsXmlSerializer.deserializeRecordInstance(submission(answerElement), schemaOf(type))
      .data_
      ?.fields
      ?.get("answer")

  private fun submission(answerElement: String): String =
    "<data id=\"blank_answers\">$answerElement</data>"

  private fun schemaOf(type: DataType): RecordSchema =
    RecordSchema(name = "data", fields = listOf(FieldDefinition(name = "answer", type = type)))

  private companion object {
    val TYPED_FIELD_TYPES =
      listOf(
        DataType.DATA_TYPE_INT32,
        DataType.DATA_TYPE_INT64,
        DataType.DATA_TYPE_DOUBLE,
        DataType.DATA_TYPE_BOOLEAN,
        DataType.DATA_TYPE_DATE,
        DataType.DATA_TYPE_TIME,
        DataType.DATA_TYPE_DATETIME,
        DataType.DATA_TYPE_GEOPOINT,
        DataType.DATA_TYPE_GEOTRACE,
        DataType.DATA_TYPE_GEOSHAPE,
        DataType.DATA_TYPE_BINARY,
      )

    val BLANK_ELEMENTS = listOf("<answer/>", "<answer></answer>", "<answer>   </answer>")

    val FORM_WITH_TYPED_BINDS =
      """
      <?xml version="1.0" encoding="UTF-8"?>
      <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml">
        <h:head>
          <h:title>Blank answers</h:title>
          <model>
            <instance>
              <data id="blank_answers">
                <age/>
                <visit_date/>
                <location/>
                <name/>
              </data>
            </instance>
            <bind nodeset="/data/age" type="int"/>
            <bind nodeset="/data/visit_date" type="date"/>
            <bind nodeset="/data/location" type="geopoint"/>
            <bind nodeset="/data/name" type="string"/>
          </model>
        </h:head>
        <h:body>
          <input ref="/data/age"><label>Age</label></input>
          <input ref="/data/visit_date"><label>Visit date</label></input>
          <input ref="/data/location"><label>Location</label></input>
          <input ref="/data/name"><label>Name</label></input>
        </h:body>
      </h:html>
      """
        .trimIndent()
  }
}
