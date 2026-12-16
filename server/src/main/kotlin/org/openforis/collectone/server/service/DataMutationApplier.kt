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
package org.openforis.collectone.server.service

import org.openforis.collectone.core.access.SurveyRole
import org.openforis.collectone.core.geo.GeometryProtos
import org.openforis.collectone.core.geo.geoid.AgStackGeoId
import org.openforis.collectone.core.model.EntityPropertyKeys
import org.openforis.collectone.core.mutation.DataMutations
import org.openforis.collectone.proto.common.Geometry
import org.openforis.collectone.proto.data.ConflictResolutionStatus
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.data.DataMutationResult
import org.openforis.collectone.proto.data.EntityMutation
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.SubmissionMutation
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.data.SyncStatus
import org.openforis.collectone.server.data.CollectOneStoreWriter
import org.openforis.collectone.server.web.invalidArgumentQuotingRequest

/**
 * Applies the mutations of one `MutateData` request to survey [surveyId] in its write transaction
 * [tx]. The caller ([access]) already holds [role] on the survey, at least data collector.
 *
 * For each new mutation it checks the caller may change the target record ([apply]), applies the
 * entity or submission change with its version and quota rules, and stamps the record's
 * server-owned audit info for [creator]. The transaction reads data as of its start, so the records
 * this request changed are kept here, and [writeChanges] writes them once at the end.
 */
internal class DataMutationApplier(
  internal val tx: CollectOneStoreWriter,
  internal val surveyId: String,
  internal val access: Access,
  private val role: SurveyRole,
  /** The authenticated user changes are attributed to, or null for the default caller. */
  internal val creator: String?,
) {
  private val entities = LinkedHashMap<String, EntityRecord>()
  private val initialEntities = LinkedHashMap<String, EntityRecord?>()
  internal val submissions = LinkedHashMap<String, SubmissionRecord>()
  internal val isOrganizer = role.atLeast(SurveyRole.SURVEY_ORGANIZER)
  internal val ownRecordsOnly by lazy { access.seesOwnRecordsOnly(surveyId, role) }
  private val stamp = AuditStamp(creator.orEmpty(), tx.now)

  /** What the caller sees of contributor identities, which is also what it can change of them. */
  private val identities = access.contributorIdentities(role)

  internal fun storedEntity(entityId: String): EntityRecord? =
    entities[entityId] ?: tx.entity(surveyId, entityId)

  internal fun storedSubmission(submissionId: String): SubmissionRecord? =
    submissions[submissionId] ?: tx.submission(surveyId, submissionId)

  /**
   * The ID of the entity [em] changes: the one it names, or its upsert's when it names none. The
   * permission checks and the write both use it, so they always agree on the record.
   */
  internal fun targetIdOf(em: EntityMutation): String =
    em.entity_id.ifBlank { em.upsert?.entity_id.orEmpty() }

  /** The ID of the submission [sm] changes, as [targetIdOf] an entity mutation. */
  internal fun targetIdOf(sm: SubmissionMutation): String =
    sm.submission_id.ifBlank { sm.upsert?.submission_id.orEmpty() }

  /**
   * Result for a replayed mutation: the target record's current state, unchanged, when the caller
   * could read that record through `GetEntity` / `GetSubmission`. A replay isn't checked like a new
   * mutation ([apply]), so for any other record the result only says the mutation was a replay,
   * which a client handles like any result without a record.
   */
  fun duplicate(mutation: DataMutation): DataMutationResult {
    val entity =
      mutation.entity_mutation
        ?.let { storedEntity(targetIdOf(it)) }
        ?.takeIf { mayRead(it.audit_info?.created_by.orEmpty()) }
    val submission =
      mutation.submission_mutation
        ?.takeIf { mutation.entity_mutation == null }
        ?.let { storedSubmission(targetIdOf(it)) }
        ?.takeIf { mayRead(it.audit_info?.created_by.orEmpty()) }
    return DataMutationResult(
      entity = entity,
      submission = submission,
      conflict_status = ConflictResolutionStatus.CONFLICT_RESOLUTION_STATUS_CLEAN,
      commit_timestamp = entity?.commit_timestamp ?: submission?.commit_timestamp,
      duplicate = true,
    )
  }

  /**
   * Whether the caller, who can view the survey, sees a record created by user [createdBy]: any
   * record, or only its own where collectors see their own records only ([ownRecordsOnly]).
   */
  private fun mayRead(createdBy: String): Boolean = !ownRecordsOnly || createdBy == access.userId

  /**
   * Applies [mutation] on top of the stored records and this request's earlier changes, after
   * checking the caller may change its target record, and stamps the record's server-owned audit
   * info. The store stamps the commit timestamp.
   */
  fun apply(mutation: DataMutation): DataMutationResult {
    checkMayChange(mutation)
    val em = mutation.entity_mutation
    val sm = mutation.submission_mutation
    return when {
      em != null -> {
        val prior = storedEntity(targetIdOf(em))
        stampEntity(prior, applyEntity(em))
      }
      sm != null -> {
        val prior = storedSubmission(targetIdOf(sm))
        stampSubmission(prior, applySubmission(sm))
      }
      else ->
        DataMutationResult(
          conflict_status = ConflictResolutionStatus.CONFLICT_RESOLUTION_STATUS_CLEAN
        )
    }
  }

  /** Writes the records this request changed. Returns whether any entity changed. */
  fun writeChanges(): Boolean {
    entities.values.forEach(tx::putEntity)
    submissions.values.forEach(tx::putSubmission)
    return entities.isNotEmpty()
  }

  /**
   * Entities whose geometry was newly created or changed relative to the start of the transaction.
   */
  fun enrichmentCandidates(): List<EntityEnrichmentCandidate> =
    entities.values.mapNotNull { updated ->
      if (updated.is_deleted) return@mapNotNull null
      val newGeometry = GeometryProtos.of(updated) ?: return@mapNotNull null
      val priorGeometry =
        initialEntities[updated.entity_id]?.takeIf { !it.is_deleted }?.let(GeometryProtos::of)
      if (priorGeometry == newGeometry) return@mapNotNull null
      EntityEnrichmentCandidate(
        surveyId = surveyId,
        entityId = updated.entity_id,
        geometry = newGeometry,
      )
    }

  /**
   * Non-deleted entities whose geometry was created or changed (or whose GeoID was newly computed)
   * in this request, to be registered with the AgStack Asset Registry after commit.
   */
  fun geoIdCandidates(): List<GeoIdRegistrationCandidate> =
    entities.values.mapNotNull { updated ->
      if (updated.is_deleted) return@mapNotNull null
      val geometry = GeometryProtos.of(updated) ?: return@mapNotNull null
      val initial = initialEntities[updated.entity_id]
      val initialGeometry = initial?.let(GeometryProtos::of)
      val initialGeoId = initial?.geo_id.orEmpty()
      val needsRegistration =
        initial == null ||
          initial.is_deleted ||
          initialGeometry != geometry ||
          !AgStackGeoId.matchesGeometry(initialGeoId, geometry)
      if (!needsRegistration) return@mapNotNull null
      GeoIdRegistrationCandidate(
        surveyId = surveyId,
        datasetId = updated.dataset_id,
        entityId = updated.entity_id,
        geometry = geometry,
        provisionalGeoId = updated.geo_id,
      )
    }

  private fun applyEntity(em: EntityMutation): DataMutationResult {
    val targetId = targetIdOf(em)
    if (targetId !in initialEntities) {
      initialEntities[targetId] = tx.entity(surveyId, targetId)
    }
    val stored = storedEntity(targetId)
    val existing =
      stored
        ?: EntityRecord(
          entity_id = targetId,
          dataset_id = em.dataset_id,
          survey_id = surveyId,
          revision = 0L,
        )
    val emDelete = em.delete
    val emUpsert =
      em.upsert?.let {
        if (shouldMarkFieldCreated(stored, it)) {
          it.copy(is_field_created = true)
        } else {
          it
        }
      }
    checkPropertyKeys(emUpsert, stored)
    val isEntityWholeUpsert =
      emUpsert != null &&
        emUpsert.entity_id.isNotEmpty() &&
        !emUpsert.is_deleted &&
        emDelete == null
    if (isEntityWholeUpsert) {
      checkBaseVersion(em.base_revision, stored?.revision, "entity $targetId")
      if (existing.revision == 0L) checkNewEntityQuotas(em, emUpsert)
    }
    val mutated: EntityRecord =
      when {
        emUpsert?.is_deleted == true ->
          EntityRecord(
            entity_id = existing.entity_id,
            dataset_id = existing.dataset_id,
            survey_id = surveyId,
            audit_info = existing.audit_info,
            revision = existing.revision + 1L,
            is_deleted = true,
            sync_status = SyncStatus.SYNC_STATUS_SYNCED,
          )
        isEntityWholeUpsert ->
          emUpsert.copy(
            entity_id = targetId,
            dataset_id = em.dataset_id.ifBlank { emUpsert.dataset_id },
            survey_id = surveyId,
            revision = existing.revision + 1L,
            sync_status = SyncStatus.SYNC_STATUS_SYNCED,
          )
        else ->
          // A patch can't move the record: the merge copies the upsert's IDs, so they're set back.
          DataMutations.applyEntity(existing, emDelete, emUpsert)
            .copy(
              entity_id = targetId,
              survey_id = surveyId,
              revision = existing.revision + 1L,
              sync_status = SyncStatus.SYNC_STATUS_SYNCED,
            )
      }
    val updated = withValidatedSpatialIdentity(mutated, stored)
    entities[updated.entity_id] = updated
    return DataMutationResult(
      entity = updated,
      conflict_status = patchConflictStatus(em.base_revision, existing.revision),
    )
  }

  private fun shouldMarkFieldCreated(stored: EntityRecord?, upsert: EntityRecord): Boolean {
    val isNewByCollector = stored == null && !isOrganizer
    return isNewByCollector && !upsert.is_deleted && !upsert.is_field_created
  }

  /**
   * Rejects non-XForms-safe property keys (such as human-readable labels with spaces or
   * punctuation) on entity writes, while allowing deletes to clean up legacy keys.
   *
   * Entities written before this rule can hold such keys. A whole-record upsert carries every
   * property of the record, and the survey editor writes the cells of such a column back under the
   * key it found. So a key that [stored], the record as this transaction sees it, already holds is
   * accepted, with the same value or a new one: the write adds no key. A key the record doesn't
   * hold is checked, and so is the reserved geometry key, which no write may carry.
   */
  private fun checkPropertyKeys(upsert: EntityRecord?, stored: EntityRecord?) {
    if (upsert == null || upsert.is_deleted) return
    val storedKeys = stored?.takeUnless { it.is_deleted }?.properties?.keys.orEmpty()
    val invalid =
      upsert.properties.keys.filter { key ->
        !isValidPropertyKey(key) && (key == EntityPropertyKeys.GEOMETRY || key !in storedKeys)
      }
    if (invalid.isNotEmpty()) {
      // The keys are the client's text, so the server's log gets their number only.
      throw invalidArgumentQuotingRequest(
        message =
          "Invalid entity property key(s): ${invalid.joinToString(", ")}. $PROPERTY_KEY_RULE",
        logDescription = "${invalid.size} invalid entity property key(s). $PROPERTY_KEY_RULE",
      )
    }
  }

  /**
   * Recomputes `s2_cell_token` and validates or resolves `geo_id` against [entity]'s geometry and
   * any existing entities in the survey that share a level-13 primary candidate.
   */
  private fun withValidatedSpatialIdentity(
    entity: EntityRecord,
    prior: EntityRecord?,
  ): EntityRecord {
    if (entity.is_deleted) return entity
    val geometry = GeometryProtos.of(entity)
    if (geometry == null) {
      return if (entity.geo_id.isEmpty() && entity.s2_cell_token.isEmpty()) {
        entity
      } else {
        entity.copy(geo_id = "", s2_cell_token = "")
      }
    }
    val s2CellToken = AgStackGeoId.s2CellToken(geometry)
    val priorGeometry = prior?.let(GeometryProtos::of)
    val resolvedGeoId = resolveGeoId(entity, geometry, priorGeometry)
    return entity.copy(geo_id = resolvedGeoId, s2_cell_token = s2CellToken)
  }

  private fun resolveGeoId(
    entity: EntityRecord,
    geometry: Geometry,
    priorGeometry: Geometry?,
  ): String {
    val candidates = AgStackGeoId.forGeometry(geometry) ?: return ""
    if (candidates.primary != candidates.fallback) {
      val colliding =
        allEntities().values.mapNotNull { other ->
          if (other.is_deleted || other.entity_id == entity.entity_id) return@mapNotNull null
          val otherGeom = GeometryProtos.of(other) ?: return@mapNotNull null
          val otherPrimary = AgStackGeoId.computeCandidate(otherGeom)
          if (otherPrimary == candidates.primary || other.geo_id == candidates.primary) {
            other to otherGeom
          } else {
            null
          }
        }
      if (colliding.isNotEmpty()) {
        val duplicateMatch = colliding.firstOrNull { (_, otherGeom) ->
          AgStackGeoId.level20OverlapFraction(geometry, otherGeom) >=
            AgStackGeoId.DUPLICATE_OVERLAP_THRESHOLD
        }
        return if (duplicateMatch != null) {
          val (other, otherGeom) = duplicateMatch
          other.geo_id.takeIf { AgStackGeoId.matchesGeometry(it, otherGeom) } ?: candidates.primary
        } else {
          candidates.fallback
        }
      }
    }
    if (priorGeometry == geometry && AgStackGeoId.matchesGeometry(entity.geo_id, geometry)) {
      return entity.geo_id
    }
    return candidates.primary
  }

  private fun applySubmission(sm: SubmissionMutation): DataMutationResult {
    val targetId = targetIdOf(sm)
    val stored = storedSubmission(targetId)
    val existing =
      stored
        ?: SubmissionRecord(
          submission_id = targetId,
          form_id = sm.form_id,
          survey_id = surveyId,
          revision = 0L,
        )
    val smDelete = sm.delete
    val smUpsert = sm.upsert
    val isSubmissionWholeUpsert =
      smUpsert != null &&
        smUpsert.submission_id.isNotEmpty() &&
        !smUpsert.is_deleted &&
        smDelete == null
    if (isSubmissionWholeUpsert) {
      checkBaseVersion(sm.base_revision, stored?.revision, "submission $targetId")
      if (existing.revision == 0L) checkNewSubmissionQuota(smUpsert)
    }
    val updated: SubmissionRecord =
      when {
        smUpsert?.is_deleted == true ->
          SubmissionRecord(
            submission_id = existing.submission_id,
            form_id = existing.form_id,
            survey_id = surveyId,
            entity_id = existing.entity_id,
            audit_info = existing.audit_info,
            revision = existing.revision + 1L,
            is_deleted = true,
            sync_status = SyncStatus.SYNC_STATUS_SYNCED,
          )
        isSubmissionWholeUpsert ->
          identities.keepingHidden(
            stored,
            smUpsert.copy(
              submission_id = targetId,
              form_id = sm.form_id.ifBlank { smUpsert.form_id },
              survey_id = surveyId,
              revision = existing.revision + 1L,
              sync_status = SyncStatus.SYNC_STATUS_SYNCED,
            ),
          )
        else ->
          // A patch can't move the record: the merge copies the upsert's IDs, so they're set back.
          identities.keepingHidden(
            stored,
            DataMutations.applySubmission(existing, smDelete, smUpsert)
              .copy(
                submission_id = targetId,
                survey_id = surveyId,
                revision = existing.revision + 1L,
                sync_status = SyncStatus.SYNC_STATUS_SYNCED,
              ),
          )
      }.copy(server_updated_at = tx.now)
    submissions[updated.submission_id] = updated
    return DataMutationResult(
      submission = updated,
      conflict_status = patchConflictStatus(sm.base_revision, existing.revision),
    )
  }

  /** Every entity of the survey, with this request's changes. */
  internal fun allEntities(): Map<String, EntityRecord> =
    tx.entities(surveyId).associateBy { it.entity_id } + entities

  /**
   * Stamps the audit info of the entity [result] wrote, in the result and buffers: created when
   * there was no [prior] record, otherwise modified. Attributed to [creator], or unknown for the
   * development fallback caller.
   */
  private fun stampEntity(prior: EntityRecord?, result: DataMutationResult): DataMutationResult {
    val entity = result.entity ?: return result
    val by = creator.orEmpty()
    val audit = if (prior == null) stamp.created(by) else stamp.modified(prior.audit_info, by)
    val stamped = entity.copy(audit_info = audit)
    entities[stamped.entity_id] = stamped
    return result.copy(entity = stamped)
  }

  /**
   * Stamps the audit info of the submission [result] wrote, like [stampEntity]. For the development
   * fallback caller, the submission's collector email stands in for the user.
   */
  private fun stampSubmission(
    prior: SubmissionRecord?,
    result: DataMutationResult,
  ): DataMutationResult {
    val submission = result.submission ?: return result
    val by = creator ?: submission.collector_email
    val audit = if (prior == null) stamp.created(by) else stamp.modified(prior.audit_info, by)
    val stamped = submission.copy(audit_info = audit)
    submissions[stamped.submission_id] = stamped
    return result.copy(submission = stamped)
  }

  /**
   * Conflict status for a field patch based on [baseRevision] against the stored [currentRevision]:
   * patches always apply (last writer wins), but report `AUTO_MERGED` when based on an older
   * revision.
   */
  private fun patchConflictStatus(baseRevision: Long, currentRevision: Long) =
    if (baseRevision in 1L until currentRevision) {
      ConflictResolutionStatus.CONFLICT_RESOLUTION_STATUS_AUTO_MERGED
    } else {
      ConflictResolutionStatus.CONFLICT_RESOLUTION_STATUS_CLEAN
    }

  companion object {
    private const val PROPERTY_KEY_RULE =
      "Property keys must start with a letter or '_' and contain only letters, digits, '_', '.', or '-'."

    /** The rule the clients follow when they write properties ([EntityPropertyKeys]). */
    internal fun isValidPropertyKey(key: String): Boolean = EntityPropertyKeys.isValid(key)
  }
}
