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
package org.openforis.collectone.app.data.sync

import org.openforis.collectone.app.data.datasource.local.store.MutationPayload
import org.openforis.collectone.app.data.datasource.local.store.MutationTarget
import org.openforis.collectone.app.data.datasource.local.store.OutboxState
import org.openforis.collectone.app.data.datasource.local.store.PendingMutation
import org.openforis.collectone.app.data.datasource.local.store.SurveyBase
import org.openforis.collectone.core.mutation.DataMutations
import org.openforis.collectone.core.mutation.LibraryMutations
import org.openforis.collectone.core.mutation.OrganizationMutations
import org.openforis.collectone.core.mutation.SurveyMutations
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.library.OrganizationLibraryRecord
import org.openforis.collectone.proto.survey.Organization
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyState

/**
 * The local copy of a record: its server base with pending mutations applied in order, plus the
 * queued mutations that turned out not to change anything (they can be dropped from the outbox).
 */
data class Folded<T>(val value: T?, val noOpMutationIds: Set<String> = emptySet())

/**
 * Applies pending outbox mutations on top of server bases with the same patch functions the server
 * uses (`org.openforis.collectone.core.mutation`), so the local copy previews what the server will
 * store. Rejected mutations are skipped. Server bookkeeping (revisions, commit timestamps) is kept
 * from the base.
 */
object RecordFolds {
  private fun PendingMutation.applies(): Boolean = state != OutboxState.REJECTED

  private fun PendingMutation.isQueued(): Boolean = state == OutboxState.QUEUED

  /** The entity [entityId] after [pending] (deleted or never created: `null`). */
  fun entity(
    base: EntityRecord?,
    entityId: String,
    pending: List<PendingMutation>,
  ): Folded<EntityRecord> {
    var current = base?.takeUnless { it.is_deleted }
    val noOps = mutableSetOf<String>()
    for (m in pending.filter { it.applies() }) {
      val em =
        (m.payload as? MutationPayload.Data)?.mutation?.entity_mutation?.takeIf {
          it.entity_id == entityId
        } ?: continue
      current = applyEntityMutation(base, current, entityId, m, em, noOps)
    }
    return Folded(current?.takeUnless { it.is_deleted }, noOps)
  }

  private fun applyEntityMutation(
    base: EntityRecord?,
    current: EntityRecord?,
    entityId: String,
    mutation: PendingMutation,
    em: org.openforis.collectone.proto.data.EntityMutation,
    noOps: MutableSet<String>,
  ): EntityRecord? {
    val delete = em.delete
    val upsert = em.upsert
    return when {
      upsert?.is_deleted == true -> null
      delete != null || upsert != null -> {
        val from = current ?: EntityRecord(entity_id = entityId, dataset_id = em.dataset_id)
        val next =
          DataMutations.applyEntity(from, delete, upsert)
            .copy(
              entity_id = entityId,
              dataset_id =
                em.dataset_id.ifBlank { upsert?.dataset_id.orEmpty().ifBlank { from.dataset_id } },
              revision = current?.revision ?: base?.revision ?: 0L,
              commit_timestamp = current?.commit_timestamp ?: base?.commit_timestamp,
            )
        if (current != null && next == current && mutation.isQueued()) noOps += mutation.mutationId
        next
      }
      else -> current
    }
  }

  /** The submission [submissionId] after [pending] (deleted or never created: `null`). */
  fun submission(
    base: SubmissionRecord?,
    submissionId: String,
    pending: List<PendingMutation>,
  ): Folded<SubmissionRecord> {
    var current = base?.takeUnless { it.is_deleted }
    val noOps = mutableSetOf<String>()
    for (m in pending.filter { it.applies() }) {
      val sm =
        (m.payload as? MutationPayload.Data)?.mutation?.submission_mutation?.takeIf {
          it.submission_id == submissionId
        } ?: continue
      current = applySubmissionMutation(base, current, submissionId, m, sm, noOps)
    }
    return Folded(current?.takeUnless { it.is_deleted }, noOps)
  }

  private fun applySubmissionMutation(
    base: SubmissionRecord?,
    current: SubmissionRecord?,
    submissionId: String,
    mutation: PendingMutation,
    sm: org.openforis.collectone.proto.data.SubmissionMutation,
    noOps: MutableSet<String>,
  ): SubmissionRecord? {
    val delete = sm.delete
    val upsert = sm.upsert
    return when {
      upsert?.is_deleted == true -> null
      delete != null || upsert != null -> {
        val from = current ?: SubmissionRecord(submission_id = submissionId, form_id = sm.form_id)
        val next =
          DataMutations.applySubmission(from, delete, upsert)
            .copy(
              submission_id = submissionId,
              form_id = sm.form_id.ifBlank { upsert?.form_id.orEmpty().ifBlank { from.form_id } },
              revision = current?.revision ?: base?.revision ?: 0L,
              commit_timestamp = current?.commit_timestamp ?: base?.commit_timestamp,
            )
        if (current != null && next == current && mutation.isQueued()) noOps += mutation.mutationId
        next
      }
      else -> current
    }
  }

  /** The organization after [pending] (deleted: `null`). */
  fun organization(
    base: Organization?,
    organizationId: String,
    pending: List<PendingMutation>,
  ): Folded<Organization> {
    var current = base?.takeUnless { it.is_deleted }
    val noOps = mutableSetOf<String>()
    for (m in pending.filter { it.applies() }) {
      val om = (m.payload as? MutationPayload.Organization)?.mutation ?: continue
      current = applyOrganizationMutation(base, current, organizationId, m, om, noOps)
    }
    return Folded(current?.takeUnless { it.is_deleted }, noOps)
  }

  private fun applyOrganizationMutation(
    base: Organization?,
    current: Organization?,
    organizationId: String,
    mutation: PendingMutation,
    om: org.openforis.collectone.proto.survey.OrganizationMutation,
    noOps: MutableSet<String>,
  ): Organization? {
    val delete = om.delete
    val upsert = om.upsert
    return when {
      upsert?.is_deleted == true -> null
      delete != null || upsert != null -> {
        val from = current ?: Organization(organization_id = organizationId)
        val next =
          OrganizationMutations.apply(from, delete, upsert)
            .copy(
              organization_id = organizationId,
              version = current?.version ?: base?.version ?: 0L,
              commit_timestamp = current?.commit_timestamp ?: base?.commit_timestamp,
            )
        if (current != null && next == current && mutation.isQueued()) noOps += mutation.mutationId
        next
      }
      else -> current
    }
  }

  /** The organization library after [pending]. */
  fun library(
    base: OrganizationLibraryRecord?,
    organizationId: String,
    pending: List<PendingMutation>,
  ): Folded<OrganizationLibraryRecord> {
    var current = base?.takeUnless { it.is_deleted }
    val noOps = mutableSetOf<String>()
    for (m in pending.filter { it.applies() }) {
      val lm = (m.payload as? MutationPayload.Library)?.mutation ?: continue
      current = applyLibraryMutation(base, current, organizationId, m, lm, noOps)
    }
    return Folded(current, noOps)
  }

  private fun applyLibraryMutation(
    base: OrganizationLibraryRecord?,
    current: OrganizationLibraryRecord?,
    organizationId: String,
    mutation: PendingMutation,
    lm: org.openforis.collectone.proto.library.LibraryMutation,
    noOps: MutableSet<String>,
  ): OrganizationLibraryRecord? {
    val delete = lm.delete
    val upsert = lm.upsert
    if (delete == null && upsert == null) return current
    val from = current ?: OrganizationLibraryRecord(organization_id = organizationId)
    val next =
      LibraryMutations.apply(from, delete, upsert)
        .copy(
          organization_id = organizationId,
          version = current?.version ?: base?.version ?: 0L,
          commit_timestamp = current?.commit_timestamp ?: base?.commit_timestamp,
        )
    if (current != null && next == current && mutation.isQueued()) noOps += mutation.mutationId
    return next
  }

  /**
   * The survey's saved revision, working copy, and ACL after [pending], following `MutateSurvey`:
   * sparse `delete` and `upsert` mutations apply to the working copy (starting from the saved
   * revision) when sent with `working_copy`, saving promotes the working copy, and discarding drops
   * it.
   */
  fun survey(
    base: SurveyBase?,
    surveyId: String,
    pending: List<PendingMutation>,
  ): Folded<SurveyBase> {
    var state = SurveyBase(base?.saved, base?.workingCopy, base?.acl)
    val noOps = mutableSetOf<String>()
    for (m in pending.filter { it.applies() }) {
      val target = (m.target as? MutationTarget.Survey)?.takeIf { it.surveyId == surveyId }
      val sm = (m.payload as? MutationPayload.Survey)?.mutation
      if (target != null && sm != null) {
        val next = applySurveyMutation(state, surveyId, target.workingCopy, m, sm)
        if (isNoOpSurveyMutation(state, next, m, sm)) noOps += m.mutationId
        state = next
      }
    }
    if (state.saved == null && state.workingCopy == null && state.acl == null) {
      return Folded(null, noOps)
    }
    return Folded(state, noOps)
  }

  private fun applySurveyMutation(
    state: SurveyBase,
    surveyId: String,
    workingCopyTarget: Boolean,
    mutation: PendingMutation,
    sm: org.openforis.collectone.proto.survey.SurveyMutation,
  ): SurveyBase {
    val delSurvey = sm.delete
    val upSurvey = sm.upsert
    return when {
      // Locally, a trashed survey disappears at once, as it does from the server's survey list.
      upSurvey?.trash_time != null ->
        state.copy(
          saved =
            state.saved?.copy(
              state = SurveyState.SURVEY_STATE_DELETED,
              trash_time = mutation.clientTimestamp ?: upSurvey.trash_time,
            ),
          workingCopy = null,
        )
      isUntrashMutation(delSurvey, upSurvey) ->
        state.copy(saved = state.saved?.copy(trash_time = null))
      sm.save_working_copy -> saveWorkingCopy(state)
      sm.discard_working_copy -> state.copy(workingCopy = null)
      else -> applySurveyPatches(state, surveyId, workingCopyTarget, sm)
    }
  }

  private fun isUntrashMutation(delSurvey: SurveyDef?, upSurvey: SurveyDef?): Boolean =
    delSurvey?.trash_time != null &&
      delSurvey == SurveyDef(trash_time = delSurvey.trash_time) &&
      upSurvey == null

  private fun saveWorkingCopy(state: SurveyBase): SurveyBase {
    val toSave = state.workingCopy ?: return state
    val number = (state.saved?.saved_revision_number ?: 0L) + 1L
    return state.copy(
      saved = toSave.copy(saved_revision_number = number, version = number.toString()),
      workingCopy = null,
    )
  }

  private fun applySurveyPatches(
    state: SurveyBase,
    surveyId: String,
    workingCopyTarget: Boolean,
    sm: org.openforis.collectone.proto.survey.SurveyMutation,
  ): SurveyBase {
    var saved = state.saved
    var workingCopy = state.workingCopy
    var acl = state.acl
    if (sm.delete != null || sm.upsert != null) {
      val existingTarget = if (workingCopyTarget) workingCopy ?: saved else saved
      if (existingTarget != null || sm.upsert?.survey_id?.isNotEmpty() == true) {
        // A new survey starts at saved revision 1: the server stamps it, not the mutation.
        val from = existingTarget ?: SurveyDef(survey_id = surveyId, saved_revision_number = 1L)
        val patched = SurveyMutations.apply(from, sm.delete, sm.upsert).copy(survey_id = surveyId)
        if (workingCopyTarget) workingCopy = patched else saved = patched
      }
    }
    if (sm.acl_delete != null || sm.acl_upsert != null) {
      val from = acl ?: SurveyAcl(survey_id = surveyId)
      acl = SurveyMutations.applyAcl(from, sm.acl_delete, sm.acl_upsert).copy(survey_id = surveyId)
    }
    return SurveyBase(saved, workingCopy, acl)
  }

  private fun isNoOpSurveyMutation(
    before: SurveyBase,
    after: SurveyBase,
    mutation: PendingMutation,
    sm: org.openforis.collectone.proto.survey.SurveyMutation,
  ): Boolean {
    if (!mutation.isQueued() || before != after) return false
    val isPatch =
      sm.upsert != null || sm.delete != null || sm.acl_upsert != null || sm.acl_delete != null
    val isInitialCreate =
      before.saved == null &&
        before.workingCopy == null &&
        (sm.upsert?.survey_id?.isNotEmpty() == true ||
          sm.acl_upsert?.survey_id?.isNotEmpty() == true)
    return isPatch && !isInitialCreate
  }
}
