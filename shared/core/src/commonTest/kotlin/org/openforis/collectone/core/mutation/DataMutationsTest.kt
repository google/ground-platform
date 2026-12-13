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
package org.openforis.collectone.core.mutation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import okio.ByteString.Companion.encodeUtf8
import org.openforis.collectone.proto.common.Geometry
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.SubmissionFieldEntryDef
import org.openforis.collectone.proto.data.SubmissionGeometryPolygonDef
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.proto.forms.RecordInstance
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.RecordNodeList
import org.openforis.collectone.proto.forms.TypedValue

class DataMutationsTest {

  private fun text(value: String) = FieldValue(scalar_value = TypedValue(string_value = value))

  private fun entry(id: String, vararg fields: Pair<String, FieldValue>) =
    RecordNode(id = id, fields = fields.toMap())

  private fun repeat(vararg entries: RecordNode) =
    FieldValue(repeat_value = RecordNodeList(nodes = entries.toList()))

  private fun submission(vararg fields: Pair<String, FieldValue>) =
    SubmissionRecord(record = RecordInstance(data_ = RecordNode(fields = fields.toMap())))

  private fun SubmissionRecord.trees(): List<RecordNode> =
    record!!.data_!!.fields.getValue("trees").repeat_value!!.nodes

  @Test
  fun entityGeometryUpsert_replacesEveryOtherGeometryForm() {
    val legacy = EntityRecord(entity_id = "e", point = GeoPoint(latitude = 1.0, longitude = 2.0))

    val merged = DataMutations.applyEntity(legacy, upsert = EntityRecord(geometry = Geometry()))

    assertEquals(Geometry(), merged.geometry)
    assertNull(merged.point)
  }

  @Test
  fun entityGeometryDelete_clearsCanonicalAndLegacyForms() {
    val record = EntityRecord(entity_id = "e", geometry = Geometry(), label = "Plot 1")

    val deleted =
      DataMutations.applyEntity(
        record,
        delete = EntityRecord(point = GeoPoint(latitude = 0.0, longitude = 0.0)),
      )

    assertNull(deleted.geometry)
    assertEquals("Plot 1", deleted.label)
  }

  @Test
  fun repeatEntries_withIds_mergeByIdKeepingUntouchedEntries() {
    val base = submission("trees" to repeat(entry("t1", "species" to text("oak")), entry("t2")))
    val upsert = submission("trees" to repeat(entry("t2", "species" to text("pine"))))

    val merged = DataMutations.applySubmission(base, upsert = upsert)

    assertEquals(listOf("t1", "t2"), merged.trees().map { it.id })
    assertEquals(text("pine"), merged.trees()[1].fields["species"])
    assertEquals(text("oak"), merged.trees()[0].fields["species"])
  }

  @Test
  fun repeatEntries_withoutIds_areReplacedWhole() {
    val base = submission("trees" to repeat(entry("", "species" to text("oak")), entry("")))
    val upsert = submission("trees" to repeat(entry("", "species" to text("pine"))))

    val merged = DataMutations.applySubmission(base, upsert = upsert)

    assertEquals(listOf(text("pine")), merged.trees().map { it.fields["species"] })
  }

  @Test
  fun answerDelete_removesLeavesAndRepeatEntriesById() {
    val base =
      submission(
        "name" to text("Ana"),
        "trees" to repeat(entry("t1"), entry("t2", "species" to text("oak"), "dbh" to text("9"))),
      )
    val delete =
      submission(
        "name" to FieldValue(),
        "trees" to repeat(entry("t1"), entry("t2", "dbh" to FieldValue())),
      )

    val result = DataMutations.applySubmission(base, delete = delete)

    assertNull(result.record!!.data_!!.fields["name"])
    // t1 had only its key in the mask, so it is removed; t2 only loses the answer named in it.
    assertEquals(listOf("t2"), result.trees().map { it.id })
    assertEquals(setOf("species"), result.trees().single().fields.keys)
  }

  @Test
  fun recordAndRawPayload_replaceEachOther() {
    val withRecord = submission("name" to text("Ana"))

    val raw =
      DataMutations.applySubmission(
        withRecord,
        upsert = SubmissionRecord(raw_payload = "<data/>".encodeUtf8()),
      )
    val back = DataMutations.applySubmission(raw, upsert = submission("name" to text("Bo")))

    assertNull(raw.record)
    assertNull(back.raw_payload)
    assertEquals(text("Bo"), back.record!!.data_!!.fields["name"])
  }

  @Test
  fun serverUpdatedAt_isNeverTakenFromAnUpsert() {
    val upsert = SubmissionRecord(server_updated_at = com.squareup.wire.ofEpochSecond(100, 0))

    assertNull(DataMutations.applySubmission(SubmissionRecord(), upsert = upsert).server_updated_at)
  }

  @Test
  fun fieldEntries_mergeByQuestionName_keepingUntouchedEntries() {
    val base =
      SubmissionRecord(
        field_entries =
          listOf(
            SubmissionFieldEntryDef(question_name = "species", answer_value = "oak"),
            SubmissionFieldEntryDef(question_name = "height", answer_value = "10"),
          )
      )
    val afterA =
      DataMutations.applySubmission(
        base,
        upsert =
          SubmissionRecord(
            field_entries =
              listOf(SubmissionFieldEntryDef(question_name = "species", answer_value = "pine"))
          ),
      )
    val afterB =
      DataMutations.applySubmission(
        afterA,
        upsert =
          SubmissionRecord(
            field_entries =
              listOf(
                SubmissionFieldEntryDef(question_name = "height", answer_value = "14"),
                SubmissionFieldEntryDef(question_name = "notes", answer_value = "healthy"),
              )
          ),
      )

    assertEquals(
      mapOf("species" to "pine", "height" to "14", "notes" to "healthy"),
      afterB.field_entries.associate { it.question_name to it.answer_value },
    )
  }

  @Test
  fun fieldEntries_deleteByQuestionName_andBlankKeyClearsAll() {
    val base =
      SubmissionRecord(
        field_entries =
          listOf(
            SubmissionFieldEntryDef(question_name = "species", answer_value = "oak"),
            SubmissionFieldEntryDef(question_name = "height", answer_value = "10"),
          )
      )
    val oneRemoved =
      DataMutations.applySubmission(
        base,
        delete =
          SubmissionRecord(
            field_entries = listOf(SubmissionFieldEntryDef(question_name = "species"))
          ),
      )
    assertEquals(listOf("height"), oneRemoved.field_entries.map { it.question_name })

    val allCleared =
      DataMutations.applySubmission(
        base,
        delete = SubmissionRecord(field_entries = listOf(SubmissionFieldEntryDef())),
      )
    assertEquals(emptyList(), allCleared.field_entries)
  }

  @Test
  fun fieldEntries_withoutUniqueKeys_areReplacedWhole() {
    val base =
      SubmissionRecord(
        field_entries =
          listOf(
            SubmissionFieldEntryDef(question_name = "", answer_value = "old-1"),
            SubmissionFieldEntryDef(question_name = "", answer_value = "old-2"),
          )
      )
    val replacement = listOf(SubmissionFieldEntryDef(question_name = "", answer_value = "new"))

    val merged =
      DataMutations.applySubmission(base, upsert = SubmissionRecord(field_entries = replacement))

    assertEquals(replacement, merged.field_entries)
  }

  @Test
  fun geometryPolygons_mergeAndDeleteById() {
    val p1 = SubmissionGeometryPolygonDef(id = "p1", area_hectares = 1.0)
    val p2 = SubmissionGeometryPolygonDef(id = "p2", area_hectares = 2.0)
    val p2Updated = p2.copy(area_hectares = 2.5)
    val p3 = SubmissionGeometryPolygonDef(id = "p3", area_hectares = 3.0)
    val base = SubmissionRecord(geometry_polygons = listOf(p1, p2))

    val merged =
      DataMutations.applySubmission(
        base,
        delete =
          SubmissionRecord(geometry_polygons = listOf(SubmissionGeometryPolygonDef(id = "p1"))),
        upsert = SubmissionRecord(geometry_polygons = listOf(p2Updated, p3)),
      )

    assertEquals(listOf(p2Updated, p3), merged.geometry_polygons)
  }

  @Test
  fun recordInstanceDelete_clearsFormIdAndFormVersion() {
    val base =
      SubmissionRecord(
        record =
          RecordInstance(
            form_id = "f1",
            form_version = "2",
            data_ = RecordNode(fields = mapOf("a" to text("keep"))),
          )
      )

    val cleared =
      DataMutations.applySubmission(
        base,
        delete = SubmissionRecord(record = RecordInstance(form_id = "f1", form_version = "2")),
      )

    val record = cleared.record!!
    assertEquals("", record.form_id)
    assertEquals("", record.form_version)
    assertEquals(text("keep"), record.data_!!.fields["a"])
  }
}
