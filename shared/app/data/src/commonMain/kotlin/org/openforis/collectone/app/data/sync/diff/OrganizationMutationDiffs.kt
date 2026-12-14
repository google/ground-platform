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
import org.openforis.collectone.proto.survey.Organization
import org.openforis.collectone.proto.survey.OrganizationCreationPolicy
import org.openforis.collectone.proto.survey.OrganizationMember
import org.openforis.collectone.proto.survey.OrganizationMutation
import org.openforis.collectone.proto.survey.OrganizationType

/** Sparse mutations for an organization and for its library. */
internal object OrganizationMutationDiffs {
  /** Sparse mutations for an organization, and whether other fields changed too. */
  data class OrganizationDiff(
    val mutations: List<OrganizationMutation>,
    val requiresUpsert: Boolean,
  )

  /** One mutation per changed profile field or member (keyed by email or ID). */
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
        organization_type = Organization().organization_type,
        organization_creation_policy = Organization().organization_creation_policy,
        members = emptyList(),
        version = 0L,
        is_deleted = false,
        commit_timestamp = null,
      )
    }
    return OrganizationDiff(mutations, patchable(old) != patchable(new))
  }
}
