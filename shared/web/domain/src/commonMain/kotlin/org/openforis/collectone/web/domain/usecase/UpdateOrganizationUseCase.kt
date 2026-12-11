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

import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.OrganizationCreationPolicy
import org.openforis.collectone.app.domain.model.QuotaLimitsConfig
import org.openforis.collectone.app.domain.repository.OrganizationRepository

/**
 * Changes a stored organization's own fields: its profile, whether its data counts toward
 * platform-wide numbers, and its cost and quota limits.
 *
 * The rules ([detailsError], [canExcludeFromPlatformAggregates]) are pure so the page can check
 * them before it starts a write; the writes go through [OrganizationRepository.updateOrganization]
 * and return the stored organization, or `null` if it doesn't exist.
 */
class UpdateOrganizationUseCase(private val organizationRepository: OrganizationRepository) {
  /** Replaces the stored organization [organizationId] with [transform] of it. */
  suspend operator fun invoke(
    organizationId: String,
    transform: (Organization) -> Organization,
  ): Organization? = organizationRepository.updateOrganization(organizationId, transform)

  /**
   * Why an organization's profile can't be saved with [countryCode], or `null` if it can: the
   * country must be blank or an ISO 3166-1 alpha-2 code (see
   * [CreateOrganizationUseCase.countryCodeError]).
   */
  fun detailsError(countryCode: String?): CreateOrganizationUseCase.CountryCodeError? =
    CreateOrganizationUseCase.countryCodeError(countryCode)

  /**
   * Whether [email] may change if [organization]'s data counts toward platform-wide numbers: its
   * Managers only, and never for the synthetic `"All users"` organization.
   */
  fun canExcludeFromPlatformAggregates(organization: Organization, email: String): Boolean =
    !organization.isSynthetic && organization.isManager(email)

  /**
   * Keeps [organizationId]'s data out of platform-wide numbers when [exclude] is true (after
   * [canExcludeFromPlatformAggregates]).
   */
  suspend fun setExcludeFromPlatformAggregates(
    organizationId: String,
    exclude: Boolean,
  ): Organization? =
    organizationRepository.updateOrganization(organizationId) {
      it.copy(excludeFromPlatformAggregates = exclude)
    }

  /** Replaces [organizationId]'s cost and quota limits with [limits]. */
  suspend fun setQuotaLimits(organizationId: String, limits: QuotaLimitsConfig): Organization? =
    organizationRepository.updateOrganization(organizationId) { it.copy(quotaLimits = limits) }

  /**
   * Updates the platform-wide [OrganizationCreationPolicy] on [organizationId] (only honored on the
   * synthetic `"All users"` organization).
   */
  suspend fun setOrganizationCreationPolicy(
    organizationId: String,
    policy: OrganizationCreationPolicy,
  ): Organization? =
    organizationRepository.updateOrganization(organizationId) {
      it.copy(organizationCreationPolicy = policy)
    }

  /**
   * Atomically updates both quota [limits] and, when [creationPolicy] is non-null, the platform
   * [OrganizationCreationPolicy] on [organizationId].
   */
  suspend fun setCostControls(
    organizationId: String,
    limits: QuotaLimitsConfig,
    creationPolicy: OrganizationCreationPolicy? = null,
  ): Organization? =
    organizationRepository.updateOrganization(organizationId) { existing ->
      existing.copy(
        quotaLimits = limits,
        organizationCreationPolicy = creationPolicy ?: existing.organizationCreationPolicy,
      )
    }
}
