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
package org.openforis.collectone.v2.app.data.sync.diff

import openforis.collectone.v1.library.ConceptDef
import openforis.collectone.v1.library.ExportProfileDef
import openforis.collectone.v1.library.FormTemplateDef
import openforis.collectone.v1.library.LibraryBundle
import openforis.collectone.v1.library.LibraryMutation
import openforis.collectone.v1.library.OrganizationLibraryRecord
import openforis.collectone.v1.library.OrganizationLibrarySettings
import openforis.collectone.v1.library.PurposePackDef
import openforis.collectone.v1.survey.ImagerySource
import openforis.collectone.v1.survey.Organization
import openforis.collectone.v1.survey.OrganizationMember
import openforis.collectone.v1.survey.OrganizationMutation
import openforis.collectone.v1.survey.OrganizationType
import org.openforis.collectone.v2.core.mutation.MutationKeys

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
        imagery_sources = emptyList(),
        members = emptyList(),
        version = 0L,
        is_deleted = false,
        commit_timestamp = null,
      )
    }
    return OrganizationDiff(mutations, patchable(old) != patchable(new))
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
