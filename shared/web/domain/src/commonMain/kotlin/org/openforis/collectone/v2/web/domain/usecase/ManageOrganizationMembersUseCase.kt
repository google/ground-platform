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
package org.openforis.collectone.v2.web.domain.usecase

import org.openforis.collectone.v2.app.domain.model.CachedProfile
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.OrganizationRole
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository

/**
 * Changes who belongs to an organization once they're known to it: requests to join and their
 * approval, role changes, and removals. Invitations are [InviteOrganizationMemberUseCase]'s.
 *
 * The writes go through [OrganizationRepository], which refuses a change by returning `null`
 * without saying why. [roleChangeRefusal] and [MemberRemoval.Refused] name the reason the
 * organization page reports for such a refusal.
 */
class ManageOrganizationMembersUseCase(private val organizationRepository: OrganizationRepository) {
  /** Why a role change or removal was refused. */
  sealed interface RoleChangeRefusal {
    /**
     * Everyone is implicitly a Member of the synthetic organization named [organizationName], so
     * nobody is given a role other than Manager in it.
     */
    data class EveryoneIsMember(val organizationName: String) : RoleChangeRefusal

    /** The change would leave the organization without an active Manager. */
    data object LastManager : RoleChangeRefusal

    /** The target organization no longer exists. */
    data object NotFound : RoleChangeRefusal
  }

  /** What became of removing a member, a pending invite, or a request to join. */
  sealed interface MemberRemoval {
    /**
     * They were removed from [organization] (as stored afterwards). [wasSelf] is true when the
     * signed-in user removed themselves, which is leaving the organization.
     */
    data class Removed(val organization: Organization, val wasSelf: Boolean) : MemberRemoval

    /** Nothing was removed because doing so would leave the organization without a Manager. */
    data object Refused : MemberRemoval

    /** The target organization no longer exists. */
    data object NotFound : MemberRemoval
  }

  /** Asks to join the listed organization [organizationId] as [email], recording [profile]. */
  suspend fun requestToJoin(
    organizationId: String,
    email: String,
    profile: CachedProfile?,
  ): Organization? = organizationRepository.requestToJoin(organizationId, email, profile)

  /** Makes [email], who asked to join [organizationId], an active Member. */
  suspend fun approveRequest(organizationId: String, email: String): Organization? =
    organizationRepository.approveRequest(organizationId, email)

  /**
   * Gives [email] the [role] in [organizationId]. Returns the stored organization, or `null` if the
   * change was refused (see [roleChangeRefusal]).
   */
  suspend fun setMemberRole(
    organizationId: String,
    email: String,
    role: OrganizationRole,
  ): Organization? = organizationRepository.setMemberRole(organizationId, email, role)

  /**
   * The reason reported when [setMemberRole] refused to give someone [role] in [organization]:
   * [RoleChangeRefusal.EveryoneIsMember] for a role other than Manager in the synthetic
   * organization, otherwise [RoleChangeRefusal.LastManager], including when [organization] is
   * `null` because it no longer exists.
   */
  fun roleChangeRefusal(organization: Organization?, role: OrganizationRole): RoleChangeRefusal =
    when {
      organization == null -> RoleChangeRefusal.NotFound
      organization.isSynthetic && role != OrganizationRole.MANAGER ->
        RoleChangeRefusal.EveryoneIsMember(organization.name)
      else -> RoleChangeRefusal.LastManager
    }

  /**
   * Removes [email]'s membership, pending invite, or request to join from [organizationId].
   * [signedInEmail] is the person doing it; addresses are compared ignoring case to tell whether
   * they removed themselves.
   */
  suspend fun removeMember(
    organizationId: String,
    email: String,
    signedInEmail: String,
  ): MemberRemoval {
    if (organizationRepository.getOrganization(organizationId) == null) {
      return MemberRemoval.NotFound
    }
    val wasSelf = email.equals(signedInEmail, ignoreCase = true)
    val updated = organizationRepository.removeMember(organizationId, email)
    return if (updated == null) MemberRemoval.Refused else MemberRemoval.Removed(updated, wasSelf)
  }
}
