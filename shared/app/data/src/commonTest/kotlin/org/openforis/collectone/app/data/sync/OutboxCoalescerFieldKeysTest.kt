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
package org.openforis.collectone.app.data.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import okio.ByteString.Companion.encodeUtf8
import org.openforis.collectone.app.data.datasource.local.store.MutationPayload
import org.openforis.collectone.app.data.datasource.local.store.MutationTarget
import org.openforis.collectone.app.data.datasource.local.store.PendingMutation
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.data.EntityMutation
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.ReviewStatus
import org.openforis.collectone.proto.data.SubmissionFieldEntryDef
import org.openforis.collectone.proto.data.SubmissionGeometryPolygonDef
import org.openforis.collectone.proto.data.SubmissionMutation
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.RecordInstance
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.RecordNodeList
import org.openforis.collectone.proto.forms.TypedValue
import org.openforis.collectone.proto.library.ConceptDef
import org.openforis.collectone.proto.library.LibraryBundle
import org.openforis.collectone.proto.library.LibraryMutation
import org.openforis.collectone.proto.library.OrganizationLibraryRecord
import org.openforis.collectone.proto.library.OrganizationLibrarySettings
import org.openforis.collectone.proto.survey.Organization
import org.openforis.collectone.proto.survey.OrganizationCreationPolicy
import org.openforis.collectone.proto.survey.OrganizationMember
import org.openforis.collectone.proto.survey.OrganizationMutation
import org.openforis.collectone.proto.survey.OrganizationType
import org.openforis.collectone.proto.survey.QuotaLimits

/**
 * [OutboxCoalescer] keys organization, library, and submission patches per field or keyed item, so
 * the outbox keeps one pending value for each.
 */
class OutboxCoalescerFieldKeysTest {
  private var seq = 0L

  private fun pending(target: MutationTarget, key: String, payload: MutationPayload) =
    PendingMutation(
      mutationId = "m${++seq}",
      clientSeq = seq,
      target = target,
      recordKey = key,
      payload = payload,
    )

  private fun org(delete: Organization? = null, upsert: Organization? = null) =
    pending(
      MutationTarget.Organization("org"),
      Rebaser.organizationKey("org"),
      MutationPayload.Organization(OrganizationMutation(delete = delete, upsert = upsert)),
    )

  private fun library(upsert: OrganizationLibraryRecord) =
    pending(
      MutationTarget.Library("org"),
      Rebaser.libraryKey("org"),
      MutationPayload.Library(LibraryMutation(upsert = upsert)),
    )

  private fun submission(upsert: SubmissionRecord) =
    pending(
      MutationTarget.Data("s"),
      Rebaser.submissionKey("sub"),
      MutationPayload.Data(
        DataMutation(
          submission_mutation = SubmissionMutation(submission_id = "sub", upsert = upsert)
        )
      ),
    )

  private fun entity(upsert: EntityRecord) =
    pending(
      MutationTarget.Data("s"),
      Rebaser.entityKey("e"),
      MutationPayload.Data(
        DataMutation(entity_mutation = EntityMutation(entity_id = "e", upsert = upsert))
      ),
    )

  private fun enqueue(vararg mutations: PendingMutation) =
    mutations.fold(emptyList<PendingMutation>()) { outbox, m ->
      OutboxCoalescer.coalesce(outbox, m)
    }

  @Test
  fun organizationKeys_nameEachFieldAndKeyedItem() {
    val keys =
      OutboxCoalescer.fieldKeys(
        org(
            upsert =
              Organization(
                name = "n",
                description = "d",
                website_url = "w",
                logo_url = "l",
                country_code = "KE",
                listed = true,
                exclude_from_platform_aggregates = true,
                organization_type = OrganizationType.ORGANIZATION_TYPE_GOVERNMENT_AGENCY,
                organization_creation_policy =
                  OrganizationCreationPolicy.ORGANIZATION_CREATION_POLICY_ADMINS_ONLY,
                members = listOf(OrganizationMember(email = "Ana@Example.org")),
              )
          )
          .payload
      )

    assertEquals(
      setOf(
        "name",
        "description",
        "website_url",
        "logo_url",
        "country_code",
        "listed",
        "exclude_from_platform_aggregates",
        "organization_type",
        "organization_creation_policy",
        "members/ana@example.org",
      ),
      keys,
    )
  }

  @Test
  fun wholeOrganizationUpsert_hasNoFieldKeys() {
    assertEquals(
      emptySet(),
      OutboxCoalescer.fieldKeys(org(upsert = Organization(organization_id = "org")).payload),
    )
  }

  @Test
  fun organizationPatches_keepTheLatestValuePerField() {
    val first = org(upsert = Organization(name = "A"))
    val other = org(upsert = Organization(description = "D"))
    val latest = org(upsert = Organization(name = "B"))

    assertEquals(listOf(other, latest), enqueue(first, other, latest))
  }

  @Test
  fun libraryPatches_keepTheLatestValuePerConceptAndSettings() {
    fun concept(id: String, version: Int) =
      library(
        OrganizationLibraryRecord(
          bundle = LibraryBundle(concepts = listOf(ConceptDef(id = id, version = version)))
        )
      )
    val settings = library(OrganizationLibraryRecord(settings = OrganizationLibrarySettings()))
    val c1 = concept("c1", 1)
    val c2 = concept("c2", 1)
    val c1Again = concept("c1", 2)

    assertEquals(listOf(settings, c2, c1Again), enqueue(settings, c1, c2, c1Again))
  }

  @Test
  fun submissionPatches_dropOnlyTheSupersededFields() {
    val linkAndReview =
      submission(
        SubmissionRecord(entity_id = "e1", review_status = ReviewStatus.REVIEW_STATUS_FLAGGED)
      )
    val review = submission(SubmissionRecord(review_status = ReviewStatus.REVIEW_STATUS_APPROVED))

    val outbox = enqueue(linkAndReview, review)

    assertEquals(2, outbox.size)
    val remaining = (outbox.first().payload as MutationPayload.Data).mutation.submission_mutation
    assertEquals(SubmissionRecord(entity_id = "e1"), remaining?.upsert)
    assertEquals(review, outbox.last())
  }

  @Test
  fun submissionPatchFullySuperseded_isDropped() {
    val quarantine = submission(SubmissionRecord(is_quarantined = true, form_version = "2"))
    val again = submission(SubmissionRecord(is_quarantined = true, form_version = "3"))

    assertEquals(listOf(again), enqueue(quarantine, again))
  }

  @Test
  fun entityFlagPatches_areKeyedSeparately() {
    val fieldCreated = entity(EntityRecord(is_field_created = true, label = "Plot"))
    val relabel = entity(EntityRecord(label = "Plot 2"))

    val outbox = enqueue(fieldCreated, relabel)

    val remaining = (outbox.first().payload as MutationPayload.Data).mutation.entity_mutation
    assertEquals(EntityRecord(is_field_created = true), remaining?.upsert)
    assertEquals(relabel, outbox.last())
  }

  @Test
  fun submissionRecordPatches_toDifferentFields_bothSurvive() {
    fun answer(key: String, value: String) =
      submission(
        SubmissionRecord(
          record =
            RecordInstance(
              data_ =
                RecordNode(
                  fields = mapOf(key to FieldValue(scalar_value = TypedValue(string_value = value)))
                )
            )
        )
      )
    val first = answer("species", "oak")
    val second = answer("height", "12")

    assertEquals(listOf(first, second), enqueue(first, second))
  }

  private fun treeRepeatRecord(vararg nodes: RecordNode) =
    SubmissionRecord(
      record =
        RecordInstance(
          data_ =
            RecordNode(
              fields = mapOf("trees" to FieldValue(repeat_value = RecordNodeList(nodes.toList())))
            )
        )
    )

  private fun submissionMutation(
    delete: SubmissionRecord? = null,
    upsert: SubmissionRecord? = null,
  ) =
    pending(
      MutationTarget.Data("s"),
      Rebaser.submissionKey("sub"),
      MutationPayload.Data(
        DataMutation(
          submission_mutation =
            SubmissionMutation(submission_id = "sub", delete = delete, upsert = upsert)
        )
      ),
    )

  @Test
  fun submissionRecordPatches_toSameField_coalesceWithoutDegradingBranchDelete() {
    val deleteDbh =
      submissionMutation(
        delete = treeRepeatRecord(RecordNode(id = "t1", fields = mapOf("dbh" to FieldValue())))
      )
    val setDbh =
      submissionMutation(
        upsert =
          treeRepeatRecord(
            RecordNode(
              id = "t1",
              fields = mapOf("dbh" to FieldValue(scalar_value = TypedValue(string_value = "8"))),
            )
          )
      )
    val deleteTree = submissionMutation(delete = treeRepeatRecord(RecordNode(id = "t1")))

    // Superseding `t1.dbh` must drop the branch delete completely, never leaving bare `id = "t1"`.
    assertEquals(listOf(setDbh), enqueue(deleteDbh, setDbh))
    // Deleting the whole repeat entry drops queued edits beneath it.
    assertEquals(listOf(deleteTree), enqueue(setDbh, deleteTree))
  }

  @Test
  fun submissionFieldEntriesAndPolygons_coalescePerKey() {
    val first =
      submission(
        SubmissionRecord(
          field_entries =
            listOf(
              SubmissionFieldEntryDef(question_name = "species", answer_value = "oak"),
              SubmissionFieldEntryDef(question_name = "height", answer_value = "10"),
            ),
          geometry_polygons =
            listOf(
              SubmissionGeometryPolygonDef(id = "p1", area_hectares = 1.0),
              SubmissionGeometryPolygonDef(id = "p2", area_hectares = 2.0),
            ),
        )
      )
    val second =
      submission(
        SubmissionRecord(
          field_entries =
            listOf(SubmissionFieldEntryDef(question_name = "species", answer_value = "pine")),
          geometry_polygons = listOf(SubmissionGeometryPolygonDef(id = "p1", area_hectares = 1.5)),
        )
      )

    val outbox = enqueue(first, second)
    assertEquals(2, outbox.size)
    val remaining = (outbox.first().payload as MutationPayload.Data).mutation.submission_mutation!!
    assertEquals(listOf("height"), remaining.upsert!!.field_entries.map { it.question_name })
    assertEquals(listOf("p2"), remaining.upsert!!.geometry_polygons.map { it.id })
    assertEquals(second, outbox.last())
  }

  @Test
  fun submissionRawPayload_supersedesQueuedRecordPatch_andViceVersa() {
    val recordPatch =
      submission(
        SubmissionRecord(
          record =
            RecordInstance(
              data_ =
                RecordNode(
                  fields = mapOf("a" to FieldValue(scalar_value = TypedValue(string_value = "1")))
                )
            )
        )
      )
    val rawPatch = submission(SubmissionRecord(raw_payload = "<x/>".encodeUtf8()))

    assertEquals(listOf(rawPatch), enqueue(recordPatch, rawPatch))
    assertEquals(listOf(recordPatch), enqueue(rawPatch, recordPatch))
  }

  @Test
  fun entityMetadataAndOrgQuotaLimits_coalescePerField() {
    val e1 = entity(EntityRecord(dataset_name = "Old", area_hectares = 1.0))
    val e2 = entity(EntityRecord(dataset_name = "New"))
    val entityOutbox = enqueue(e1, e2)
    assertEquals(
      EntityRecord(area_hectares = 1.0),
      (entityOutbox.first().payload as MutationPayload.Data).mutation.entity_mutation!!.upsert,
    )

    val q1 = org(upsert = Organization(quota_limits = QuotaLimits(max_acl_users = 5)))
    val q2 = org(upsert = Organization(quota_limits = QuotaLimits(max_forms_per_survey = 3)))
    val q3 = org(upsert = Organization(quota_limits = QuotaLimits(max_acl_users = 10)))
    assertEquals(listOf(q2, q3), enqueue(q1, q2, q3))
  }
}
