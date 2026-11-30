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
package org.openforis.collectone.v2.web.ui.organization

import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.OrganizationType
import org.openforis.collectone.v2.app.domain.model.QuotaLimitsConfig
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.web.domain.model.withDetails
import org.openforis.collectone.v2.web.domain.usecase.CreateOrganizationUseCase
import org.openforis.collectone.v2.web.domain.usecase.UpdateOrganizationUseCase
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.org_notice_create_failed
import org.openforis.collectone.v2.web.resources.org_notice_create_failed_country
import org.openforis.collectone.v2.web.resources.org_notice_created
import org.openforis.collectone.v2.web.resources.org_notice_deleted
import org.openforis.collectone.v2.web.resources.org_notice_save_failed_country
import org.openforis.collectone.v2.web.ui.text.OrganizationMessage
import org.openforis.collectone.v2.web.ui.text.organizationMessage

/** Creating, updating, and deleting organizations. */
internal class OrganizationLifecycleHandler(
  private val core: OrganizationStore,
  private val navigationHandler: OrganizationNavigationHandler,
  private val organizationRepository: OrganizationRepository,
  private val createOrganizationUseCase: CreateOrganizationUseCase,
  private val updateOrganizationUseCase: UpdateOrganizationUseCase,
) : OrganizationLifecycleActions {
  private val data
    get() = core.data

  private fun launchSaving(block: suspend () -> Unit): Job = core.launchSaving(block)

  private fun organization(organizationId: String): Organization? =
    core.organization(organizationId)

  private fun returnToOrganizations(notice: OrganizationMessage?) =
    core.returnToOrganizations(notice)

  private val signedInEmail
    get() = core.signedInEmail

  private val signedInProfile
    get() = core.signedInProfile

  private fun openOrganization(organizationId: String) =
    navigationHandler.openOrganization(organizationId)

  // --- Organization lifecycle ---

  override fun createOrganization(
    name: String,
    description: String,
    isListed: Boolean,
    organizationType: OrganizationType?,
    countryCode: String?,
  ): String {
    val organization =
      createOrganizationUseCase.newOrganization(
        name = name,
        description = description,
        isListed = isListed,
        existingOrganizations = data.value.organizations,
        organizationType = organizationType,
        countryCode = countryCode,
      )
    launchSaving {
      val failure =
        when (createOrganizationUseCase.create(organization, signedInEmail, signedInProfile)) {
          is CreateOrganizationUseCase.Creation.Created -> null
          CreateOrganizationUseCase.Creation.InvalidCountry ->
            organizationMessage(Res.string.org_notice_create_failed_country, organization.name)
          CreateOrganizationUseCase.Creation.NotStored ->
            organizationMessage(Res.string.org_notice_create_failed, organization.name)
        }
      if (failure != null) {
        core.update { it.copy(notice = failure) }
        return@launchSaving
      }
      // Open it only once it's in the store, so the organization page never sees it missing.
      openOrganization(organization.id)
      core.update {
        it.copy(notice = organizationMessage(Res.string.org_notice_created, organization.name))
      }
    }
    return organization.id
  }

  /** Applies [transform] to the stored organization with [organizationId]. */
  fun updateOrganization(organizationId: String, transform: (Organization) -> Organization) {
    launchSaving { updateOrganizationUseCase(organizationId, transform) }
  }

  override fun updateOrganizationDetails(
    organizationId: String,
    name: String,
    description: String,
    websiteUrl: String,
    isListed: Boolean,
    organizationType: OrganizationType?,
    countryCode: String?,
    logoUrl: String?,
  ) {
    if (updateOrganizationUseCase.detailsError(countryCode) != null) {
      core.update {
        it.copy(notice = organizationMessage(Res.string.org_notice_save_failed_country))
      }
      return
    }
    updateOrganization(organizationId) {
      it.withDetails(
        name = name,
        description = description,
        websiteUrl = websiteUrl,
        isListed = isListed,
        organizationType = organizationType,
        countryCode = countryCode,
        logoUrl = logoUrl,
      )
    }
  }

  override fun setExcludeFromPlatformAggregates(organizationId: String, exclude: Boolean) {
    val organization = organization(organizationId) ?: return
    if (!updateOrganizationUseCase.canExcludeFromPlatformAggregates(organization, signedInEmail)) {
      return
    }
    launchSaving {
      updateOrganizationUseCase.setExcludeFromPlatformAggregates(organizationId, exclude)
    }
  }

  override fun updateOrganizationQuotaLimits(organizationId: String, limits: QuotaLimitsConfig) {
    launchSaving { updateOrganizationUseCase.setQuotaLimits(organizationId, limits) }
  }

  override fun deleteOrganization(organizationId: String) {
    val name = organization(organizationId)?.name
    launchSaving { organizationRepository.deleteOrganization(organizationId) }
    returnToOrganizations(
      notice = name?.let { organizationMessage(Res.string.org_notice_deleted, it) }
    )
  }
}
