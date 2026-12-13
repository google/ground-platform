/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.app.data.sync.diff

import com.squareup.wire.ofEpochSecond
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import okio.ByteString.Companion.encodeUtf8
import org.openforis.collectone.core.mutation.DataMutations
import org.openforis.collectone.proto.data.SubmissionFieldEntryDef
import org.openforis.collectone.proto.data.SubmissionGeometryPolygonDef
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.proto.forms.RecordInstance
import org.openforis.collectone.proto.forms.RecordMetadata
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.RecordNodeList
import org.openforis.collectone.proto.forms.TypedValue

/** Sparse field-level diff tests for [SubmissionRecord] (`field_entries`, polygons, `record`). */
class SubmissionMutationDiffsTest {
  private val submission =
    SubmissionRecord(
      submission_id = "s1",
      survey_id = "survey",
      form_id = "form",
      form_version = "3",
      entity_id = "e1",
    )

  private fun fv(value: String) = FieldValue(scalar_value = TypedValue(string_value = value))

  private fun group(vararg fields: Pair<String, FieldValue>) =
    FieldValue(node_value = RecordNode(fields = fields.toMap()))

  private fun repeat(vararg entries: RecordNode) =
    FieldValue(repeat_value = RecordNodeList(nodes = entries.toList()))

  private fun fieldEntry(name: String, value: String) =
    SubmissionFieldEntryDef(question_name = name, answer_value = value)

  private fun baseWithRecord(): SubmissionRecord =
    submission.copy(
      record =
        RecordInstance(
          form_id = "form",
          form_version = "3",
          data_ =
            RecordNode(
              fields =
                mapOf(
                  "plot" to group("name" to fv("North"), "slope" to fv("5")),
                  "trees" to
                    repeat(
                      RecordNode(
                        id = "t1",
                        sort_order = 1,
                        fields = mapOf("species" to fv("oak"), "dbh" to fv("12")),
                      ),
                      RecordNode(id = "t2", sort_order = 2, fields = mapOf("species" to fv("elm"))),
                    ),
                  "obsolete" to fv("drop-me"),
                )
            ),
        )
    )

  @Test
  fun displayFieldsLocationMetadataAndClientTime_becomeSparsePatches() {
    val edited =
      submission.copy(
        entity_label = "Plot 1",
        form_title = "Tree Census",
        collector_name = "Ana",
        collector_email = "ana@example.org",
        target_type_label = "Parcel",
        location = GeoPoint(latitude = -0.42, longitude = 36.95),
        metadata = RecordMetadata(instance_id = "uuid:1"),
        client_updated_at = ofEpochSecond(123L, 0L),
      )

    val setDiff = MutationDiffs.submission(submission, edited)
    assertFalse(setDiff.requiresUpsert)
    assertEquals("", setDiff.diff.upsert?.submission_id.orEmpty())
    assertEquals(
      edited,
      DataMutations.applySubmission(submission, setDiff.diff.delete, setDiff.diff.upsert),
    )

    val clearDiff = MutationDiffs.submission(edited, submission)
    assertFalse(clearDiff.requiresUpsert)
    assertNull(clearDiff.diff.upsert)
    assertEquals(
      submission,
      DataMutations.applySubmission(edited, clearDiff.diff.delete, clearDiff.diff.upsert),
    )
  }

  @Test
  fun fieldEntries_sparseDiffMergesConcurrentDisjointEdits() {
    val base =
      submission.copy(
        field_entries = listOf(fieldEntry("species", "oak"), fieldEntry("height", "10"))
      )
    val editA =
      base.copy(field_entries = listOf(fieldEntry("species", "pine"), fieldEntry("height", "10")))
    val editB =
      base.copy(
        field_entries =
          listOf(
            fieldEntry("species", "oak"),
            fieldEntry("height", "15"),
            fieldEntry("notes", "tall"),
          )
      )

    val diffA = MutationDiffs.submission(base, editA)
    val diffB = MutationDiffs.submission(base, editB)
    assertFalse(diffA.requiresUpsert)
    assertFalse(diffB.requiresUpsert)
    assertEquals(listOf("species"), diffA.diff.upsert!!.field_entries.map { it.question_name })
    assertEquals(
      listOf("height", "notes"),
      diffB.diff.upsert!!.field_entries.map { it.question_name },
    )

    val afterA = DataMutations.applySubmission(base, diffA.diff.delete, diffA.diff.upsert)
    val afterBoth = DataMutations.applySubmission(afterA, diffB.diff.delete, diffB.diff.upsert)
    assertEquals(
      mapOf("species" to "pine", "height" to "15", "notes" to "tall"),
      afterBoth.field_entries.associate { it.question_name to it.answer_value },
    )
  }

  @Test
  fun fieldEntriesAndPolygons_clearAndReorderRoundTrip() {
    val p1 = SubmissionGeometryPolygonDef(id = "p1", area_hectares = 1.0)
    val p2 = SubmissionGeometryPolygonDef(id = "p2", area_hectares = 2.0)
    val base =
      submission.copy(
        field_entries = listOf(fieldEntry("a", "1"), fieldEntry("b", "2")),
        geometry_polygons = listOf(p1, p2),
      )
    val reordered =
      base.copy(
        field_entries = base.field_entries.reversed(),
        geometry_polygons = listOf(p2.copy(area_hectares = 3.0)),
      )

    val reorderDiff = MutationDiffs.submission(base, reordered)
    assertFalse(reorderDiff.requiresUpsert)
    assertEquals(
      reordered,
      DataMutations.applySubmission(base, reorderDiff.diff.delete, reorderDiff.diff.upsert),
    )

    val cleared = base.copy(field_entries = emptyList(), geometry_polygons = emptyList())
    val clearDiff = MutationDiffs.submission(base, cleared)
    assertFalse(clearDiff.requiresUpsert)
    assertEquals(
      cleared,
      DataMutations.applySubmission(base, clearDiff.diff.delete, clearDiff.diff.upsert),
    )
  }

  @Test
  fun recordAnswers_recursiveGroupAndRepeatSparseDiffMergesConcurrently() {
    val base = baseWithRecord()
    val clientA =
      base.withDataFields(
        "plot" to group("name" to fv("North-East"), "slope" to fv("5")),
        "trees" to
          repeat(
            RecordNode(
              id = "t1",
              sort_order = 1,
              fields = mapOf("species" to fv("pine"), "dbh" to fv("12")),
            ),
            RecordNode(id = "t2", sort_order = 2, fields = mapOf("species" to fv("elm"))),
          ),
      )
    val clientB =
      base.withDataFields(
        "plot" to group("name" to fv("North"), "slope" to fv("9")),
        "trees" to
          repeat(
            RecordNode(id = "t1", sort_order = 1, fields = mapOf("species" to fv("oak"))),
            RecordNode(id = "t2", sort_order = 2, fields = mapOf("species" to fv("elm"))),
            RecordNode(id = "t3", sort_order = 3, fields = mapOf("species" to fv("ash"))),
          ),
        "obsolete" to fv("drop-me"),
      )

    val diffA = MutationDiffs.submission(base, clientA)
    val diffB = MutationDiffs.submission(base, clientB)
    assertFalse(diffA.requiresUpsert)
    assertFalse(diffB.requiresUpsert)
    assertEquals(clientA, DataMutations.applySubmission(base, diffA.diff.delete, diffA.diff.upsert))
    assertEquals(clientB, DataMutations.applySubmission(base, diffB.diff.delete, diffB.diff.upsert))

    val merged =
      DataMutations.applySubmission(
        DataMutations.applySubmission(base, diffA.diff.delete, diffA.diff.upsert),
        diffB.diff.delete,
        diffB.diff.upsert,
      )
    val root = merged.record!!.data_!!.fields
    assertNull(root["obsolete"])
    assertEquals(fv("North-East"), root["plot"]!!.node_value!!.fields["name"])
    assertEquals(fv("9"), root["plot"]!!.node_value!!.fields["slope"])
    val trees = root["trees"]!!.repeat_value!!.nodes.associateBy { it.id }
    assertEquals(setOf("t1", "t2", "t3"), trees.keys)
    assertEquals(mapOf("species" to fv("pine")), trees.getValue("t1").fields)
    assertEquals(fv("ash"), trees.getValue("t3").fields["species"])
  }

  @Test
  fun recordAnswers_emptyGroupAndSortOrderResetToZero_roundTrip() {
    val base = baseWithRecord()
    val reset =
      base.copy(
        record =
          base.record!!.copy(
            form_version = "",
            data_ =
              RecordNode(
                fields =
                  mapOf(
                    "plot" to group(),
                    "trees" to
                      repeat(
                        RecordNode(
                          id = "t1",
                          sort_order = 0,
                          fields = mapOf("species" to fv("oak")),
                        )
                      ),
                  )
              ),
          )
      )

    val diff = MutationDiffs.submission(base, reset)
    assertFalse(diff.requiresUpsert)
    assertEquals(reset, DataMutations.applySubmission(base, diff.diff.delete, diff.diff.upsert))
  }

  @Test
  fun payloadSwitchBetweenRecordAndRawPayload_isSparse() {
    val withRecord = submission.copy(record = RecordInstance(form_id = "form"))
    val withRaw = submission.copy(raw_payload = "<data/>".encodeUtf8())

    val toRaw = MutationDiffs.submission(withRecord, withRaw)
    assertFalse(toRaw.requiresUpsert)
    assertEquals(
      withRaw,
      DataMutations.applySubmission(withRecord, toRaw.diff.delete, toRaw.diff.upsert),
    )

    val toRecord = MutationDiffs.submission(withRaw, withRecord)
    assertFalse(toRecord.requiresUpsert)
    assertEquals(
      withRecord,
      DataMutations.applySubmission(withRaw, toRecord.diff.delete, toRecord.diff.upsert),
    )

    val clearRecord = MutationDiffs.submission(withRecord, submission)
    assertFalse(clearRecord.requiresUpsert)
    assertEquals(
      submission,
      DataMutations.applySubmission(withRecord, clearRecord.diff.delete, clearRecord.diff.upsert),
    )
  }

  private fun SubmissionRecord.withDataFields(vararg fields: Pair<String, FieldValue>) =
    copy(record = record!!.copy(data_ = RecordNode(fields = fields.toMap())))
}
