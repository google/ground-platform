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

import org.openforis.collectone.core.mutation.MutationKeys
import org.openforis.collectone.proto.library.ConceptDef
import org.openforis.collectone.proto.library.ExportProfileDef
import org.openforis.collectone.proto.library.FormTemplateDef
import org.openforis.collectone.proto.library.LibraryBundle
import org.openforis.collectone.proto.library.LibraryMutation
import org.openforis.collectone.proto.library.OrganizationLibraryRecord
import org.openforis.collectone.proto.library.OrganizationLibrarySettings
import org.openforis.collectone.proto.library.PurposePackDef
import org.openforis.collectone.proto.survey.ImagerySource
import org.openforis.collectone.proto.survey.Organization
import org.openforis.collectone.proto.survey.OrganizationCreationPolicy
import org.openforis.collectone.proto.survey.OrganizationMember
import org.openforis.collectone.proto.survey.OrganizationMutation
import org.openforis.collectone.proto.survey.OrganizationType
import org.openforis.collectone.proto.survey.QuotaLimits
import org.openforis.collectone.proto.survey.QuotaTier

/** Sparse mutations for an organization and for its library. */
internal object OrganizationMutationDiffs {
  /** Sparse mutations for an organization, and whether other fields changed too. */
  data class OrganizationDiff(
    val mutations: List<OrganizationMutation>,
    val requiresUpsert: Boolean,
  )

  /** One mutation per changed profile field, imagery source, or member (keyed by email or ID). */
  fun organization(old: Organization, new: Organization): OrganizationDiff {
    val mutations = mutableListOf<OrganizationMutation>()
    fun emit(delete: Organization? = null, upsert: Organization? = null) {
      mutations += OrganizationMutation(delete = delete, upsert = upsert)
    }
    fun string(a: String, b: String, build: (String) -> Organization) {
      if (a != b) {
        if (b.isEmpty()) emit(delete = build(a)) else emit(upsert = build(b))
      }
    }
    fun bool(a: Boolean, b: Boolean, build: (Boolean) -> Organization) {
      if (a != b) {
        if (b) emit(upsert = build(true)) else emit(delete = build(true))
      }
    }
    string(old.name, new.name) { Organization(name = it) }
    string(old.description, new.description) { Organization(description = it) }
    string(old.website_url, new.website_url) { Organization(website_url = it) }
    string(old.logo_url, new.logo_url) { Organization(logo_url = it) }
    string(old.country_code, new.country_code) { Organization(country_code = it) }
    bool(old.listed, new.listed) { Organization(listed = it) }
    bool(old.exclude_from_platform_aggregates, new.exclude_from_platform_aggregates) {
      Organization(exclude_from_platform_aggregates = it)
    }
    if (old.organization_type != new.organization_type) {
      if (new.organization_type == OrganizationType.ORGANIZATION_TYPE_UNSPECIFIED) {
        emit(delete = Organization(organization_type = old.organization_type))
      } else {
        emit(upsert = Organization(organization_type = new.organization_type))
      }
    }
    if (old.organization_creation_policy != new.organization_creation_policy) {
      if (
        new.organization_creation_policy ==
          OrganizationCreationPolicy.ORGANIZATION_CREATION_POLICY_UNSPECIFIED
      ) {
        emit(delete = Organization(organization_creation_policy = old.organization_creation_policy))
      } else {
        emit(upsert = Organization(organization_creation_policy = new.organization_creation_policy))
      }
    }
    MutationDiffs.keyed(old.imagery_sources, new.imagery_sources, { it.imagery_source_id }) { id, v
      ->
      if (v != null) emit(upsert = Organization(imagery_sources = listOf(v)))
      else
        emit(delete = Organization(imagery_sources = listOf(ImagerySource(imagery_source_id = id))))
    }
    MutationDiffs.keyed(old.members, new.members, { MutationKeys.memberKey(it) }) { email, v ->
      if (v != null) emit(upsert = Organization(members = listOf(v)))
      else emit(delete = Organization(members = listOf(OrganizationMember(email = email))))
    }
    diffQuotaLimits(old.quota_limits, new.quota_limits, ::emit)
    val patchable = { o: Organization ->
      o.copy(
        name = "",
        description = "",
        website_url = "",
        logo_url = "",
        country_code = "",
        listed = false,
        exclude_from_platform_aggregates = false,
        organization_type = Organization().organization_type,
        organization_creation_policy = Organization().organization_creation_policy,
        imagery_sources = emptyList(),
        members = emptyList(),
        quota_limits = null,
        version = 0L,
        is_deleted = false,
        commit_timestamp = null,
      )
    }
    return OrganizationDiff(mutations, patchable(old) != patchable(new))
  }

  private fun diffQuotaLimits(
    old: QuotaLimits?,
    new: QuotaLimits?,
    emit: (delete: Organization?, upsert: Organization?) -> Unit,
  ) {
    if (old == new) return
    if (new == null) {
      emit(Organization(quota_limits = QuotaLimits()), null)
      return
    }
    if (old == null) {
      emit(null, Organization(quota_limits = new))
      return
    }
    if (old.tier != new.tier) {
      if (new.tier == QuotaTier.QUOTA_TIER_UNSPECIFIED) {
        emit(Organization(quota_limits = QuotaLimits(tier = old.tier)), null)
      } else {
        emit(null, Organization(quota_limits = QuotaLimits(tier = new.tier)))
      }
    }
    fun intLimit(a: Int, b: Int, build: (Int) -> QuotaLimits) {
      if (a == b) return
      if (b == 0) emit(Organization(quota_limits = build(a)), null)
      else emit(null, Organization(quota_limits = build(b)))
    }
    intLimit(old.max_surveys_per_owner, new.max_surveys_per_owner) {
      QuotaLimits(max_surveys_per_owner = it)
    }
    intLimit(old.max_forms_per_survey, new.max_forms_per_survey) {
      QuotaLimits(max_forms_per_survey = it)
    }
    intLimit(old.max_questions_per_form, new.max_questions_per_form) {
      QuotaLimits(max_questions_per_form = it)
    }
    intLimit(old.max_photo_questions_per_form, new.max_photo_questions_per_form) {
      QuotaLimits(max_photo_questions_per_form = it)
    }
    intLimit(old.max_predefined_entities, new.max_predefined_entities) {
      QuotaLimits(max_predefined_entities = it)
    }
    intLimit(old.max_acl_users, new.max_acl_users) { QuotaLimits(max_acl_users = it) }
    intLimit(old.max_surveys_per_user, new.max_surveys_per_user) {
      QuotaLimits(max_surveys_per_user = it)
    }
    intLimit(old.max_adhoc_entities_per_user, new.max_adhoc_entities_per_user) {
      QuotaLimits(max_adhoc_entities_per_user = it)
    }
    intLimit(old.max_submissions_per_entity_per_user, new.max_submissions_per_entity_per_user) {
      QuotaLimits(max_submissions_per_entity_per_user = it)
    }
    intLimit(old.max_generated_entities, new.max_generated_entities) {
      QuotaLimits(max_generated_entities = it)
    }
    intLimit(old.max_area_vertices, new.max_area_vertices) { QuotaLimits(max_area_vertices = it) }
  }

  /** Sparse mutations for an organization library. */
  fun library(
    old: OrganizationLibraryRecord,
    new: OrganizationLibraryRecord,
  ): List<LibraryMutation> {
    val mutations = mutableListOf<LibraryMutation>()
    fun emit(delete: OrganizationLibraryRecord? = null, upsert: OrganizationLibraryRecord? = null) {
      mutations += LibraryMutation(delete = delete, upsert = upsert)
    }
    if (old.settings != new.settings) {
      val s = new.settings
      if (s == null || s == OrganizationLibrarySettings()) {
        emit(delete = OrganizationLibraryRecord(settings = OrganizationLibrarySettings()))
      } else {
        emit(upsert = OrganizationLibraryRecord(settings = s))
      }
    }
    val a = old.bundle
    val b = new.bundle
    MutationDiffs.keyed(a?.concepts.orEmpty(), b?.concepts.orEmpty(), { it.id }) { id, v ->
      if (v != null) {
        emit(upsert = OrganizationLibraryRecord(bundle = LibraryBundle(concepts = listOf(v))))
      } else {
        emit(
          delete =
            OrganizationLibraryRecord(
              bundle = LibraryBundle(concepts = listOf(ConceptDef(id = id)))
            )
        )
      }
    }
    MutationDiffs.keyed(a?.form_templates.orEmpty(), b?.form_templates.orEmpty(), { it.id }) { id, v
      ->
      if (v != null) {
        emit(upsert = OrganizationLibraryRecord(bundle = LibraryBundle(form_templates = listOf(v))))
      } else {
        emit(
          delete =
            OrganizationLibraryRecord(
              bundle = LibraryBundle(form_templates = listOf(FormTemplateDef(id = id)))
            )
        )
      }
    }
    MutationDiffs.keyed(a?.purpose_packs.orEmpty(), b?.purpose_packs.orEmpty(), { it.id }) { id, v
      ->
      if (v != null) {
        emit(upsert = OrganizationLibraryRecord(bundle = LibraryBundle(purpose_packs = listOf(v))))
      } else {
        emit(
          delete =
            OrganizationLibraryRecord(
              bundle = LibraryBundle(purpose_packs = listOf(PurposePackDef(id = id)))
            )
        )
      }
    }
    MutationDiffs.keyed(a?.export_profiles.orEmpty(), b?.export_profiles.orEmpty(), { it.id }) {
      id,
      v ->
      if (v != null) {
        emit(
          upsert = OrganizationLibraryRecord(bundle = LibraryBundle(export_profiles = listOf(v)))
        )
      } else {
        emit(
          delete =
            OrganizationLibraryRecord(
              bundle = LibraryBundle(export_profiles = listOf(ExportProfileDef(id = id)))
            )
        )
      }
    }
    return mutations
  }
}
