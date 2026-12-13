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
import org.openforis.collectone.app.data.datasource.local.store.OutboxState
import org.openforis.collectone.app.data.datasource.local.store.PendingMutation
import org.openforis.collectone.core.mutation.MutationKeys
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.TranslationCatalog
import org.openforis.collectone.proto.library.LibraryMutation
import org.openforis.collectone.proto.survey.MapConfig
import org.openforis.collectone.proto.survey.OrganizationCreationPolicy
import org.openforis.collectone.proto.survey.OrganizationMutation
import org.openforis.collectone.proto.survey.OrganizationType
import org.openforis.collectone.proto.survey.PeerDataVisibility
import org.openforis.collectone.proto.survey.Role
import org.openforis.collectone.proto.survey.SharingPolicy
import org.openforis.collectone.proto.survey.SurveyMutation
import org.openforis.collectone.proto.survey.SurveyState

/**
 * Coalesces a newly recorded mutation with the queued (not yet sent) mutations for the same record,
 * so the outbox holds at most one pending value per field or collection item (see
 * `docs/technical/sync-engine.md`, "The Offline Flow"):
 * - A sparse field/item mutation replaces queued mutations to the same path and to paths beneath it
 *   (for example a `FormDef` delete for `f1` drops queued component edits inside `f1`).
 * - A whole-record operation (creating or deleting an entity, submission, organization, library, or
 *   survey) replaces every queued sparse field mutation for the record.
 * - Deleting an entity or submission that was created locally and never sent cancels both.
 * - Discarding a survey's working copy drops queued (unsent) working-copy mutations.
 *
 * Mutations that are in flight, retrying, or rejected are never changed: the server may already
 * have applied them. Sparse mutations to different fields commute, so appending the new mutation
 * after the remaining queued ones preserves the result.
 */
object OutboxCoalescer {
  /** Returns [outbox] with [new] recorded: coalesced, appended, or cancelled. */
  fun coalesce(outbox: List<PendingMutation>, new: PendingMutation): List<PendingMutation> {
    val sameRecord = { m: PendingMutation ->
      m.target == new.target && m.recordKey == new.recordKey
    }
    val queued = { m: PendingMutation -> m.state == OutboxState.QUEUED && sameRecord(m) }
    cancelLocalCreateIfDeleted(outbox, new, sameRecord)?.let {
      return it
    }

    return when {
      isDiscardWorkingCopy(new.payload) ->
        // Unsent working-copy edits would only be discarded again.
        outbox.filterNot { queued(it) && it.target == new.target && isFieldPatch(it.payload) } + new
      isWholeRecord(new.payload) ->
        outbox.filterNot { queued(it) && isFieldPatch(it.payload) } + new
      else -> coalesceFieldPatch(outbox, new, queued)
    }
  }

  private fun cancelLocalCreateIfDeleted(
    outbox: List<PendingMutation>,
    new: PendingMutation,
    sameRecord: (PendingMutation) -> Boolean,
  ): List<PendingMutation>? =
    when {
      isDataDelete(new.payload) -> outbox.cancelIfLocalCreate(sameRecord, ::isDataUpsert)
      isSurveyDelete(new.payload) ->
        outbox.cancelIfLocalCreate({ it.target.scope == new.target.scope }, ::isSurveyCreate)
      else -> null
    }

  private fun List<PendingMutation>.cancelIfLocalCreate(
    matches: (PendingMutation) -> Boolean,
    isLocalCreate: (MutationPayload) -> Boolean,
  ): List<PendingMutation>? {
    val group = filter(matches)
    val createdLocally =
      group.isNotEmpty() &&
        group.all { it.state == OutboxState.QUEUED } &&
        isLocalCreate(group.first().payload)
    return if (createdLocally) filterNot(matches) else null
  }

  private fun coalesceFieldPatch(
    outbox: List<PendingMutation>,
    new: PendingMutation,
    queued: (PendingMutation) -> Boolean,
  ): List<PendingMutation> {
    val newKeys = fieldKeys(new.payload)
    if (newKeys.isEmpty()) return outbox + new
    val coalesced = outbox.mapNotNull { existing ->
      if (!queued(existing)) existing else withoutKeys(existing, newKeys)
    }
    return coalesced + new
  }

  /** True when [old] is [new] or a path beneath it. */
  internal fun supersedes(new: String, old: String): Boolean = old == new || old.startsWith("$new/")

  /**
   * [mutation] without the sparse fields/items that any of [newKeys] supersedes, or `null` when
   * nothing is left of it.
   */
  private fun withoutKeys(mutation: PendingMutation, newKeys: Set<String>): PendingMutation? {
    fun superseded(key: String) = newKeys.any { supersedes(it, key) }
    return when (val payload = mutation.payload) {
      is MutationPayload.Survey,
      is MutationPayload.Organization,
      is MutationPayload.Library -> {
        val keys = fieldKeys(payload)
        if (keys.isNotEmpty() && keys.all(::superseded)) null else mutation
      }
      is MutationPayload.Data -> stripDataMutation(mutation, payload, ::superseded)
      is MutationPayload.Feedback -> mutation
    }
  }

  private fun stripDataMutation(
    mutation: PendingMutation,
    payload: MutationPayload.Data,
    superseded: (String) -> Boolean,
  ): PendingMutation? {
    if (isDataUpsert(payload) || isDataDelete(payload)) return mutation
    val m = payload.mutation
    val em = m.entity_mutation
    if (em != null) {
      val del = em.delete?.let { DataPatchCoalescer.stripEntity(it, superseded) }
      val up = em.upsert?.let { DataPatchCoalescer.stripEntity(it, superseded) }
      return if (del == null && up == null) null
      else
        mutation.copy(
          payload =
            MutationPayload.Data(m.copy(entity_mutation = em.copy(delete = del, upsert = up)))
        )
    }
    val sm = m.submission_mutation ?: return mutation
    val del = sm.delete?.let { DataPatchCoalescer.stripSubmission(it, superseded) }
    val up = sm.upsert?.let { DataPatchCoalescer.stripSubmission(it, superseded) }
    return if (del == null && up == null) null
    else
      mutation.copy(
        payload =
          MutationPayload.Data(m.copy(submission_mutation = sm.copy(delete = del, upsert = up)))
      )
  }

  /** Logical paths a sparse mutation touches; empty for whole-record/lifecycle mutations. */
  internal fun fieldKeys(payload: MutationPayload): Set<String> =
    when (payload) {
      is MutationPayload.Survey ->
        if (isWholeRecord(payload)) emptySet() else surveyKeys(payload.mutation)
      is MutationPayload.Organization ->
        if (isWholeRecord(payload)) emptySet() else organizationKeys(payload.mutation)
      is MutationPayload.Library ->
        if (isWholeRecord(payload)) emptySet() else libraryKeys(payload.mutation)
      is MutationPayload.Data ->
        if (isWholeRecord(payload)) emptySet() else dataKeys(payload.mutation)
      is MutationPayload.Feedback -> emptySet()
    }

  private fun surveyKeys(m: SurveyMutation): Set<String> {
    val keys = mutableSetOf<String>()
    for (s in listOfNotNull(m.delete, m.upsert)) {
      surveyScalarKeys(s, keys)
      surveyCollectionKeys(s, keys)
      s.map_config?.let { surveyMapConfigKeys(it, keys) }
      s.quota_limits?.let { DataPatchCoalescer.quotaLimitsKeys(it, keys) }
    }
    m.delete?.translations?.let { translationCatalogKeys(it, isDelete = true, out = keys) }
    m.upsert?.translations?.let { translationCatalogKeys(it, isDelete = false, out = keys) }
    for (a in listOfNotNull(m.acl_delete, m.acl_upsert)) {
      surveyAclKeys(a, keys)
    }
    return keys
  }

  private fun surveyScalarKeys(
    s: org.openforis.collectone.proto.survey.SurveyDef,
    keys: MutableSet<String>,
  ) {
    if (s.title.isNotEmpty()) keys += "title"
    if (s.description.isNotEmpty()) keys += "description"
    if (s.organization_id.isNotEmpty()) keys += "organization_id"
    if (s.owner_id.isNotEmpty()) keys += "owner_id"
    if (s.default_language.isNotEmpty()) keys += "default_language"
    if (s.state != SurveyState.SURVEY_STATE_UNSPECIFIED) keys += "state"
    if (s.closed_at != null) keys += "closed_at"
    if (s.outcome != null) keys += "outcome"
    if (s.trash_time != null) keys += "trash_time"
    if (s.supported_languages.isNotEmpty()) keys += "supported_languages"
    if (s.purpose_ids.isNotEmpty()) keys += "purpose_ids"
    if (s.program_ids.isNotEmpty()) keys += "program_ids"
  }

  private fun surveyCollectionKeys(
    s: org.openforis.collectone.proto.survey.SurveyDef,
    keys: MutableSet<String>,
  ) {
    for (o in s.form_template_origins) keys += "form_template_origins/${o.form_id}"
    for (f in s.forms) {
      val components = f.view?.components.orEmpty()
      if (components.isNotEmpty() && f.copy(view = null) == FormDef(form_id = f.form_id)) {
        for (c in components) {
          keys += "forms/${f.form_id}/components/${MutationKeys.componentKey(c)}"
        }
      } else {
        keys += "forms/${f.form_id}"
      }
    }
    for (d in s.entity_datasets) keys += "entity_datasets/${d.id}"
    for (c in s.form_launch_configs) keys += "form_launch_configs/${c.form_id}"
    for (c in s.form_concept_links) keys += "form_concept_links/${c.form_id}"
  }

  private fun surveyMapConfigKeys(mc: MapConfig, keys: MutableSet<String>) {
    for (l in mc.layers) keys += "map_config/layers/${l.id}"
    for (p in mc.offline_tile_packages) keys += "map_config/offline_tile_packages/${p.id}"
    if (mc.survey_area != null) keys += "map_config/survey_area"
    if (mc.imagery_source_ids.isNotEmpty()) keys += "map_config/imagery_source_ids"
    if (
      mc == MapConfig() ||
        mc.copy(
          layers = emptyList(),
          offline_tile_packages = emptyList(),
          survey_area = null,
          imagery_source_ids = emptyList(),
        ) != MapConfig()
    ) {
      keys += "map_config"
    }
  }

  private fun surveyAclKeys(
    a: org.openforis.collectone.proto.survey.SurveyAcl,
    keys: MutableSet<String>,
  ) {
    for (e in a.entries) keys += aclKey(MutationKeys.aclEntryKey(e))
    if (a.hasAccessRuleFields()) keys += "acl/access_rules"
  }

  private fun org.openforis.collectone.proto.survey.SurveyAcl.hasAccessRuleFields(): Boolean {
    val hasPolicy =
      sharing_policy != SharingPolicy.SHARING_POLICY_UNSPECIFIED ||
        peer_data_visibility != PeerDataVisibility.PEER_DATA_VISIBILITY_UNSPECIFIED ||
        default_role != Role.ROLE_UNSPECIFIED
    val hasConsentOrOwner =
      collector_consent_required ||
        collector_consent_text.isNotEmpty() ||
        care_sovereignty_applied ||
        owner_id.isNotEmpty()
    return hasPolicy || hasConsentOrOwner
  }

  private fun organizationKeys(m: OrganizationMutation): Set<String> {
    val keys = mutableSetOf<String>()
    for (o in listOfNotNull(m.delete, m.upsert)) {
      if (o.name.isNotEmpty()) keys += "name"
      if (o.description.isNotEmpty()) keys += "description"
      if (o.website_url.isNotEmpty()) keys += "website_url"
      if (o.logo_url.isNotEmpty()) keys += "logo_url"
      if (o.country_code.isNotEmpty()) keys += "country_code"
      if (o.listed) keys += "listed"
      if (o.exclude_from_platform_aggregates) keys += "exclude_from_platform_aggregates"
      if (o.organization_type != OrganizationType.ORGANIZATION_TYPE_UNSPECIFIED) {
        keys += "organization_type"
      }
      if (
        o.organization_creation_policy !=
          OrganizationCreationPolicy.ORGANIZATION_CREATION_POLICY_UNSPECIFIED
      ) {
        keys += "organization_creation_policy"
      }
      for (src in o.imagery_sources) keys += "imagery_sources/${src.imagery_source_id}"
      for (mem in o.members) keys += "members/${MutationKeys.memberKey(mem)}"
      o.quota_limits?.let { DataPatchCoalescer.quotaLimitsKeys(it, keys) }
    }
    return keys
  }

  private fun libraryKeys(m: LibraryMutation): Set<String> {
    val keys = mutableSetOf<String>()
    for (r in listOfNotNull(m.delete, m.upsert)) {
      if (r.settings != null) keys += "settings"
      val b = r.bundle
      if (b != null) {
        for (c in b.concepts) keys += "concepts/${c.id}"
        for (t in b.form_templates) keys += "form_templates/${t.id}"
        for (p in b.purpose_packs) keys += "purpose_packs/${p.id}"
        for (e in b.export_profiles) keys += "export_profiles/${e.id}"
      }
    }
    return keys
  }

  private fun dataKeys(m: DataMutation): Set<String> {
    val keys = mutableSetOf<String>()
    val em = m.entity_mutation
    if (em != null) {
      em.delete?.let { DataPatchCoalescer.entityKeys(it, keys) }
      em.upsert?.let { DataPatchCoalescer.entityKeys(it, keys) }
    }
    val sm = m.submission_mutation
    if (sm != null) {
      sm.delete?.let { DataPatchCoalescer.submissionKeys(it, isUpsert = false, out = keys) }
      sm.upsert?.let { DataPatchCoalescer.submissionKeys(it, isUpsert = true, out = keys) }
    }
    return keys
  }

  private fun isFieldPatch(payload: MutationPayload): Boolean = fieldKeys(payload).isNotEmpty()

  /**
   * True when [payload] is a guarded whole-record replacement (`upsert` with its root record ID
   * populated, not a soft-delete, and `delete` unset) — the exact shape subject to server
   * `base_revision` / `base_version` precondition checks.
   */
  internal fun isWholeRecordUpsert(payload: MutationPayload): Boolean =
    when (payload) {
      is MutationPayload.Survey ->
        (payload.mutation.upsert?.survey_id?.isNotEmpty() == true &&
          payload.mutation.upsert?.trash_time == null &&
          payload.mutation.delete == null) ||
          (payload.mutation.acl_upsert?.survey_id?.isNotEmpty() == true &&
            payload.mutation.acl_delete == null)
      is MutationPayload.Organization ->
        payload.mutation.delete == null &&
          payload.mutation.upsert?.organization_id?.isNotEmpty() == true &&
          payload.mutation.upsert?.is_deleted != true
      is MutationPayload.Library ->
        payload.mutation.delete == null &&
          payload.mutation.upsert?.organization_id?.isNotEmpty() == true &&
          payload.mutation.upsert?.is_deleted != true
      is MutationPayload.Data -> isDataUpsert(payload)
      is MutationPayload.Feedback -> false
    }

  private fun isWholeRecord(payload: MutationPayload): Boolean =
    when (payload) {
      is MutationPayload.Survey ->
        payload.mutation.upsert?.survey_id?.isNotEmpty() == true ||
          payload.mutation.acl_upsert?.let { it.survey_id.isNotEmpty() && it.entries.isEmpty() } ==
            true
      is MutationPayload.Organization ->
        payload.mutation.upsert?.organization_id?.isNotEmpty() == true ||
          payload.mutation.upsert?.is_deleted == true
      is MutationPayload.Library ->
        payload.mutation.upsert?.organization_id?.isNotEmpty() == true ||
          payload.mutation.upsert?.is_deleted == true
      is MutationPayload.Data -> isDataUpsert(payload) || isDataDelete(payload)
      is MutationPayload.Feedback -> true
    }

  private fun isDiscardWorkingCopy(payload: MutationPayload): Boolean =
    payload is MutationPayload.Survey && payload.mutation.discard_working_copy

  private fun isSurveyCreate(payload: MutationPayload): Boolean =
    payload is MutationPayload.Survey && payload.mutation.upsert?.survey_id?.isNotEmpty() == true

  private fun isSurveyDelete(payload: MutationPayload): Boolean =
    payload is MutationPayload.Survey &&
      payload.mutation.upsert?.trash_time != null &&
      payload.mutation.upsert?.survey_id.isNullOrEmpty()

  private fun isDataUpsert(payload: MutationPayload): Boolean =
    payload is MutationPayload.Data &&
      (payload.mutation.entity_mutation?.let {
        it.delete == null &&
          it.upsert?.entity_id?.isNotEmpty() == true &&
          it.upsert?.is_deleted != true
      } == true ||
        payload.mutation.submission_mutation?.let {
          it.delete == null &&
            it.upsert?.submission_id?.isNotEmpty() == true &&
            it.upsert?.is_deleted != true
        } == true)

  private fun isDataDelete(payload: MutationPayload): Boolean =
    payload is MutationPayload.Data && payload.mutation.isDelete()

  private fun DataMutation.isDelete(): Boolean =
    entity_mutation?.upsert?.is_deleted == true || submission_mutation?.upsert?.is_deleted == true

  /** Pseudo key path for ACL role mutations, so later mutations for the same user coalesce. */
  private fun aclKey(userId: String): String = "acl/${userId.lowercase()}"

  private fun translationCatalogKeys(
    catalog: TranslationCatalog,
    isDelete: Boolean,
    out: MutableSet<String>,
  ) {
    if (catalog.languages.isEmpty()) {
      out += if (isDelete) "translations" else "translations/@init"
      return
    }
    for (lang in catalog.languages) {
      val prefix = "translations/${lang.language}"
      val hasFields = lang.is_default || lang.strings.isNotEmpty() || lang.sort_order != 0
      if (!hasFields) {
        out += if (isDelete) prefix else "$prefix/@init"
      } else {
        if (lang.is_default) out += "$prefix/is_default"
        if (lang.sort_order != 0) out += "$prefix/sort_order"
        for (key in lang.strings.keys) out += "$prefix/strings/$key"
      }
    }
  }
}
