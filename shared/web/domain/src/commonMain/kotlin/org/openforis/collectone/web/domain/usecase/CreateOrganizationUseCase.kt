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
package org.openforis.collectone.web.domain.usecase

import org.openforis.collectone.app.domain.model.CachedProfile
import org.openforis.collectone.app.domain.model.Countries
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.OrganizationType
import org.openforis.collectone.app.domain.repository.OrganizationRepository
import org.openforis.collectone.core.ids.RecordIds

/**
 * Creates an organization managed by the signed-in user.
 *
 * Building the organization ([newOrganization]) is pure, so callers can hand out its ID right away;
 * persisting it ([invoke]) stores it with the creator as its first Manager. The optional profile
 * fields (type and ISO 3166-1 alpha-2 country code) are stored as given; an unknown country code is
 * refused (see [countryCodeError]). [create] says why nothing was stored; [invoke] only that it
 * wasn't.
 */
class CreateOrganizationUseCase(
  private val organizationRepository: OrganizationRepository,
  /** IDs of new organizations (random UUIDs). */
  private val newOrganizationId: () -> String = RecordIds::newId,
) {
  /**
   * A new listed-or-unlisted organization named [name] (or `"Untitled organization"` when blank)
   * with a new random ID and no initial logo (the UI shows a letter badge until a manager uploads a
   * logo). [countryCode] is trimmed and upper-cased; blank means not specified.
   */
  fun newOrganization(
    name: String,
    description: String,
    isListed: Boolean,
    @Suppress("UNUSED_PARAMETER") existingOrganizations: List<Organization> = emptyList(),
    organizationType: OrganizationType? = null,
    countryCode: String? = null,
  ): Organization {
    val trimmedName = name.trim().ifBlank { DEFAULT_NAME }
    return Organization(
      id = newOrganizationId(),
      name = trimmedName,
      description = description.trim(),
      isListed = isListed,
      logoUrl = null,
      organizationType = organizationType,
      countryCode = Countries.normalizeCode(countryCode),
    )
  }

  /**
   * Stores [organization] (from [newOrganization]) with [creatorEmail] as its first Manager.
   * Returns `null` without storing anything if the ID is taken or [Organization.countryCode] isn't
   * an ISO 3166-1 alpha-2 code.
   */
  suspend operator fun invoke(
    organization: Organization,
    creatorEmail: String,
    creatorProfile: CachedProfile?,
  ): Organization? =
    (create(organization, creatorEmail, creatorProfile) as? Creation.Created)?.organization

  /**
   * Stores [organization] like [invoke], and says what became of it: [Creation.InvalidCountry]
   * without storing anything if [Organization.countryCode] isn't an ISO 3166-1 alpha-2 code,
   * [Creation.NotStored] if the repository refused it (its ID is taken), otherwise
   * [Creation.Created].
   */
  suspend fun create(
    organization: Organization,
    creatorEmail: String,
    creatorProfile: CachedProfile?,
  ): Creation {
    if (countryCodeError(organization.countryCode) != null) return Creation.InvalidCountry
    val normalized =
      organization.copy(countryCode = Countries.normalizeCode(organization.countryCode))
    val stored = organizationRepository.createOrganization(normalized, creatorEmail, creatorProfile)
    return if (stored == null) Creation.NotStored else Creation.Created(stored)
  }

  /** What became of storing a new organization. */
  sealed interface Creation {
    /** It was stored as [organization], with its creator as first Manager. */
    data class Created(val organization: Organization) : Creation

    /** Nothing was stored: its country code isn't on the ISO 3166-1 alpha-2 list. */
    data object InvalidCountry : Creation

    /** Nothing was stored: the repository refused it, which it does when the ID is taken. */
    data object NotStored : Creation
  }

  /** Why a country code was refused when creating or editing an organization. */
  enum class CountryCodeError {
    /** The value is neither blank nor an assigned ISO 3166-1 alpha-2 code. */
    INVALID
  }

  companion object {
    const val DEFAULT_NAME = "Untitled organization"

    /**
     * [CountryCodeError.INVALID] if [countryCode] is neither blank (not specified) nor an assigned
     * ISO 3166-1 alpha-2 code, otherwise `null`. Also used to validate edits on the Details tab.
     */
    fun countryCodeError(countryCode: String?): CountryCodeError? =
      CountryCodeError.INVALID.takeIf {
        Countries.normalizeCode(countryCode) != null && !Countries.isValidCode(countryCode)
      }
  }
}
