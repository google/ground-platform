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

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import org.openforis.collectone.v2.app.domain.model.ImagerySourceType
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.OrganizationRole
import org.openforis.collectone.v2.app.domain.model.OrganizationType
import org.openforis.collectone.v2.app.domain.model.QuotaLimitsConfig
import org.openforis.collectone.v2.app.domain.repository.AuthRepository
import org.openforis.collectone.v2.app.domain.repository.LibraryRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.v2.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.v2.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.v2.web.domain.usecase.CreateOrganizationUseCase
import org.openforis.collectone.v2.web.domain.usecase.InviteOrganizationMemberUseCase
import org.openforis.collectone.v2.web.domain.usecase.ManageImagerySourcesUseCase
import org.openforis.collectone.v2.web.domain.usecase.ManageLibraryUseCase
import org.openforis.collectone.v2.web.domain.usecase.ManageOrganizationMembersUseCase
import org.openforis.collectone.v2.web.domain.usecase.SearchConceptsUseCase
import org.openforis.collectone.v2.web.domain.usecase.UpdateOrganizationUseCase
import org.openforis.collectone.v2.web.ui.text.OrganizationMessage

/** Moving between the organizations directory and an organization's page, and its notices. */
interface OrganizationNavigationActions {
  /** Shows [organizationId] on the organization page. */
  fun openOrganization(organizationId: String)

  /** Shows the platform admin panel. */
  fun openAdminPanel()

  /** Shows the organizations directory. */
  fun openOrganizations()

  fun dismissNotice()
}

/** Creating, updating, and deleting organizations. */
interface OrganizationLifecycleActions {
  /**
   * Creates an organization managed by the signed-in user, opens it once it's stored, and returns
   * its ID. [organizationType] and the ISO 3166-1 alpha-2 [countryCode] are optional (`null` or
   * blank means not specified); an unknown country code stores nothing and shows a notice instead.
   */
  fun createOrganization(
    name: String,
    description: String,
    isListed: Boolean,
    organizationType: OrganizationType? = null,
    countryCode: String? = null,
  ): String

  /**
   * Saves the organization's profile fields. Only Managers may call this. A blank [countryCode]
   * clears the country; an unknown one saves nothing and shows a notice instead. A null or blank
   * [logoUrl] clears the organization's logo so it falls back to its letter badge. Type, country,
   * and logo are ignored for the synthetic `"All users"` organization.
   */
  fun updateOrganizationDetails(
    organizationId: String,
    name: String,
    description: String,
    websiteUrl: String,
    isListed: Boolean,
    organizationType: OrganizationType?,
    countryCode: String?,
    logoUrl: String? = null,
  )

  /**
   * Keeps organization [organizationId]'s data out of platform-wide impact numbers when [exclude]
   * is true (`Organization.exclude_from_platform_aggregates`). Only Managers may call this; ignored
   * for the synthetic `"All users"` organization.
   */
  fun setExcludeFromPlatformAggregates(organizationId: String, exclude: Boolean)

  /** Updates fine-grained cost and quota limits for [organizationId]. */
  fun updateOrganizationQuotaLimits(organizationId: String, limits: QuotaLimitsConfig)

  /** Deletes the organization; its surveys become personal surveys. Returns to the directory. */
  fun deleteOrganization(organizationId: String)
}

/** An organization's members: invitations, requests to join, and roles. */
interface OrganizationMembershipActions {
  /**
   * Invites [email] to [organizationId] with [role]. Returns an error message for an invalid or
   * already-present address, or `null` when the invite was sent.
   */
  fun inviteMember(
    organizationId: String,
    email: String,
    role: OrganizationRole,
  ): OrganizationMessage?

  /** Issues a new invite link for a pending invite, invalidating the old one. */
  fun resetInviteLink(organizationId: String, email: String)

  /**
   * Simulates the invitee opening their link and accepting. Returns an error message, or `null`.
   */
  fun acceptInvite(
    organizationId: String,
    email: String,
    displayName: String,
    photoUrl: String?,
  ): OrganizationMessage?

  /** Asks to join a listed organization as the signed-in user. */
  fun requestToJoin(organizationId: String)

  fun approveRequest(organizationId: String, email: String)

  /** Changes a member's role. Refusals (demoting the last Manager) surface as a notice. */
  fun setMemberRole(organizationId: String, email: String, role: OrganizationRole)

  /**
   * Removes a member, declines a join request, or revokes an invite. Refusals (removing the last
   * Manager) surface as a notice. Removing yourself returns to the directory.
   */
  fun removeMember(organizationId: String, email: String)
}

/** The imagery sources an organization offers its surveys. */
interface OrganizationImageryActions {
  /** Adds an imagery source to [organizationId]. Returns a validation error message, or `null`. */
  fun addImagerySource(
    organizationId: String,
    name: String,
    urlTemplate: String = "",
    type: ImagerySourceType = ImagerySourceType.XYZ_TILES,
    allowOfflineDownload: Boolean = false,
    expression: google.earthengine.v1main.Expression? = null,
  ): OrganizationMessage?

  /** Edits an imagery source of [organizationId]. Returns a validation error message, or `null`. */
  fun updateImagerySource(
    organizationId: String,
    sourceId: String,
    name: String,
    urlTemplate: String,
    allowOfflineDownload: Boolean,
  ): OrganizationMessage?

  /** Toggles whether offline download on mobile is permitted for [sourceId] in [organizationId]. */
  fun setImagerySourceOfflineAllowed(
    organizationId: String,
    sourceId: String,
    allowOfflineDownload: Boolean,
  )

  /** Removes the imagery source with [sourceId] from [organizationId]. */
  fun removeImagerySource(organizationId: String, sourceId: String)
}

/**
 * User intents of the web organizations directory and organization page. Implemented by
 * [OrganizationViewModel].
 */
interface OrganizationActions :
  OrganizationLibraryActions,
  OrganizationNavigationActions,
  OrganizationLifecycleActions,
  OrganizationMembershipActions,
  OrganizationImageryActions

/**
 * ViewModel of the web organizations directory and organization page.
 *
 * This class only assembles the pages' logic and exposes it. The screen state is
 * [OrganizationStore]'s; each group of user intents in [OrganizationActions] is implemented by its
 * own handler: [OrganizationNavigationHandler], [OrganizationLifecycleHandler] (through
 * [CreateOrganizationUseCase] and [UpdateOrganizationUseCase]), [OrganizationMembershipHandler]
 * (through [InviteOrganizationMemberUseCase] and [ManageOrganizationMembersUseCase]),
 * [OrganizationImageryHandler] (through [ManageImagerySourcesUseCase]), and
 * [OrganizationLibraryEditor] (library edits through [OrganizationLibraryEditor]). Page navigation
 * and map side effects are published as [OrganizationEvent]s for the app shell.
 */
class OrganizationViewModel private constructor(private val parts: OrganizationParts) :
  ViewModel(parts.core.scope),
  OrganizationActions,
  OrganizationNavigationActions by parts.navigation,
  OrganizationLifecycleActions by parts.lifecycle,
  OrganizationMembershipActions by parts.membership,
  OrganizationImageryActions by parts.imagery,
  OrganizationLibraryActions by parts.core.libraryEditor {

  constructor(
    organizationRepository: OrganizationRepository,
    surveyRepository: SurveyRepository,
    authRepository: AuthRepository,
    createOrganizationUseCase: CreateOrganizationUseCase,
    inviteMemberUseCase: InviteOrganizationMemberUseCase,
    manageImagerySourcesUseCase: ManageImagerySourcesUseCase,
    libraryRepository: LibraryRepository,
    manageLibraryUseCase: ManageLibraryUseCase,
    resolveLibraryUseCase: ResolveLibraryUseCase,
    searchConceptsUseCase: SearchConceptsUseCase,
    dispatcher: CoroutineDispatcher = ViewModelDispatcher,
  ) : this(
    OrganizationStore(
        scope = viewModelScopeOn(dispatcher),
        organizationRepository = organizationRepository,
        surveyRepository = surveyRepository,
        authRepository = authRepository,
        libraryRepository = libraryRepository,
        manageLibraryUseCase = manageLibraryUseCase,
        resolveLibraryUseCase = resolveLibraryUseCase,
        searchConceptsUseCase = searchConceptsUseCase,
      )
      .let { core ->
        val navigation = OrganizationNavigationHandler(core)
        val lifecycle =
          OrganizationLifecycleHandler(
            core,
            navigationHandler = navigation,
            organizationRepository = organizationRepository,
            createOrganizationUseCase = createOrganizationUseCase,
            updateOrganizationUseCase = UpdateOrganizationUseCase(organizationRepository),
          )
        val membership =
          OrganizationMembershipHandler(
            core,
            manageMembersUseCase = ManageOrganizationMembersUseCase(organizationRepository),
            inviteMemberUseCase = inviteMemberUseCase,
          )
        val imagery =
          OrganizationImageryHandler(
            core,
            manageImagerySourcesUseCase = manageImagerySourcesUseCase,
          )
        OrganizationParts(core, navigation, lifecycle, membership, imagery)
      }
  )

  /** Outcomes of organization actions that the app shell applies outside this slice. */
  val events: Flow<OrganizationEvent>
    get() = parts.core.events

  val uiState: StateFlow<OrganizationUiState>
    get() = parts.core.uiState

  /** Returns session state to its defaults (used by session resets). */
  fun reset() = parts.core.reset()

  /** Applies [transform] to the stored organization with [organizationId]. */
  fun updateOrganization(organizationId: String, transform: (Organization) -> Organization) =
    parts.lifecycle.updateOrganization(organizationId, transform)
}
