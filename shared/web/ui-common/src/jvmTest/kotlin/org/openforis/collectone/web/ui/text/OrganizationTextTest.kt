/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.web.ui.text

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.datasource.local.store.seededStore
import org.openforis.collectone.app.data.repository.LibraryRepositoryImpl
import org.openforis.collectone.app.data.repository.OrganizationRepositoryImpl
import org.openforis.collectone.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.app.domain.model.CachedProfile
import org.openforis.collectone.app.domain.model.DomainMessage
import org.openforis.collectone.app.domain.model.MembershipStatus
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.OrganizationMember
import org.openforis.collectone.web.domain.model.OrganizationRelation
import org.openforis.collectone.web.domain.usecase.InviteOrganizationMemberUseCase
import org.openforis.collectone.web.domain.usecase.ManageImagerySourcesUseCase
import org.openforis.collectone.web.domain.usecase.ManageLibraryUseCase
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.org_error_concept_blank_code_label
import org.openforis.collectone.web.resources.org_error_concept_duplicate_code_value
import org.openforis.collectone.web.resources.org_error_concept_duplicate_id
import org.openforis.collectone.web.resources.org_error_concept_empty_code_list
import org.openforis.collectone.web.resources.org_error_concept_invalid_code_value
import org.openforis.collectone.web.resources.org_error_concept_invalid_global_id
import org.openforis.collectone.web.resources.org_error_concept_invalid_org_id
import org.openforis.collectone.web.resources.org_error_concept_label_required
import org.openforis.collectone.web.resources.org_error_concept_missing
import org.openforis.collectone.web.resources.org_error_concept_removed_code_values
import org.openforis.collectone.web.resources.org_error_concept_stable_meaning_changed
import org.openforis.collectone.web.resources.org_error_enter_title
import org.openforis.collectone.web.resources.org_error_imagery_invalid_xyz_url
import org.openforis.collectone.web.resources.org_error_imagery_name_required

/** The English text of the organization pages' relation badges and refusals. */
class OrganizationTextTest {
  private val store = seededStore()
  private val inviteMember = InviteOrganizationMemberUseCase(OrganizationRepositoryImpl(store))
  private val manageLibrary = ManageLibraryUseCase(LibraryRepositoryImpl(store))

  private val organization =
    Organization(
      id = "org-x",
      name = "Mangrove Watch",
      members =
        listOf(
          OrganizationMember("amy@example.org", profile = CachedProfile("Amy Adams")),
          OrganizationMember("inv@example.org", status = MembershipStatus.INVITED),
          OrganizationMember(
            "req@example.org",
            status = MembershipStatus.REQUESTED,
            profile = CachedProfile("Req Person"),
          ),
        ),
    )

  private fun english(domainMessage: DomainMessage?): String? = runBlocking {
    when (val message = domainMessage?.toOrganizationMessage()) {
      null -> null
      is OrganizationMessage.Resource -> getString(message.resource, *message.args.toTypedArray())
      is OrganizationMessage.Text -> message.text
    }
  }

  @Test
  fun relationBadges() {
    assertEquals(
      listOf("You manage", "Member", "Invited", "Requested to join", null),
      OrganizationRelation.entries.map { relation ->
        relation.labelRes?.let { runBlocking { getString(it) } }
      },
    )
  }

  @Test
  fun inviteRefusals() {
    assertEquals(
      "Enter a valid email address.",
      english(inviteMember.inviteError(organization, "nope")),
    )
    assertEquals(
      "Organization not found.",
      english(inviteMember.inviteError(null, "new@example.org")),
    )
    assertEquals(
      "Everyone is already a member of All users. Invite people as Managers.",
      english(
        inviteMember.inviteError(
          organization.copy(name = "All users", isSynthetic = true),
          "new@example.org",
        )
      ),
    )
    assertEquals(
      "Amy Adams is already a member.",
      english(inviteMember.inviteError(organization, "amy@example.org")),
    )
    assertEquals(
      "inv@example.org has already been invited.",
      english(inviteMember.inviteError(organization, "inv@example.org")),
    )
    assertEquals(
      "Req Person has asked to join. Approve their request instead.",
      english(inviteMember.inviteError(organization, "req@example.org")),
    )
  }

  @Test
  fun conceptDeletionRefusals() = runNow {
    val library =
      LibraryRepositoryImpl(store).getLibrary(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    assertEquals(
      "This concept no longer exists.",
      english(manageLibrary.deleteConceptError(library, "org.missing")),
    )
    assertEquals(
      "Only draft concepts can be deleted. Deprecate it instead, so existing links keep working.",
      english(
        manageLibrary.deleteConceptError(
          library,
          "org.00000013-31cc-5c95-90ea-379f624a5c72.cherry_delivery_kg",
        )
      ),
    )
  }

  private fun resolveMessage(message: OrganizationMessage): String = runBlocking {
    when (message) {
      is OrganizationMessage.Resource -> getString(message.resource, *message.args.toTypedArray())
      is OrganizationMessage.Text -> message.text
    }
  }

  @Test
  fun imageryAndLibraryValidationErrorsResolveToLocalizedResources() {
    val nameRequired =
      ManageImagerySourcesUseCase.ValidationError.NAME_REQUIRED.toOrganizationMessage()
    assertEquals(
      OrganizationMessage.Resource(Res.string.org_error_imagery_name_required),
      nameRequired,
    )
    assertEquals("Enter a name for the imagery source.", resolveMessage(nameRequired))

    val invalidUrl =
      ManageImagerySourcesUseCase.ValidationError.INVALID_XYZ_URL.toOrganizationMessage()
    assertEquals(
      OrganizationMessage.Resource(Res.string.org_error_imagery_invalid_xyz_url),
      invalidUrl,
    )
    assertEquals(
      "Enter an http(s):// XYZ tile URL containing {z}, {x}, and {y}.",
      resolveMessage(invalidUrl),
    )

    val titleRequired = ManageLibraryUseCase.TitleError.TITLE_REQUIRED.toOrganizationMessage()
    assertEquals(OrganizationMessage.Resource(Res.string.org_error_enter_title), titleRequired)
    assertEquals("Enter a title.", resolveMessage(titleRequired))

    val conceptCases =
      listOf(
        ManageLibraryUseCase.ConceptError.InvalidGlobalId to
          OrganizationMessage.Resource(Res.string.org_error_concept_invalid_global_id),
        ManageLibraryUseCase.ConceptError.InvalidOrganizationId("kfs") to
          organizationMessage(Res.string.org_error_concept_invalid_org_id, "kfs"),
        ManageLibraryUseCase.ConceptError.LabelRequired to
          OrganizationMessage.Resource(Res.string.org_error_concept_label_required),
        ManageLibraryUseCase.ConceptError.DuplicateId("org.kfs.tree") to
          organizationMessage(Res.string.org_error_concept_duplicate_id, "org.kfs.tree"),
        ManageLibraryUseCase.ConceptError.NotFound to
          OrganizationMessage.Resource(Res.string.org_error_concept_missing),
        ManageLibraryUseCase.ConceptError.EmptyCodeList to
          OrganizationMessage.Resource(Res.string.org_error_concept_empty_code_list),
        ManageLibraryUseCase.ConceptError.InvalidCodeListValue to
          OrganizationMessage.Resource(Res.string.org_error_concept_invalid_code_value),
        ManageLibraryUseCase.ConceptError.DuplicateCodeListValue to
          OrganizationMessage.Resource(Res.string.org_error_concept_duplicate_code_value),
        ManageLibraryUseCase.ConceptError.BlankCodeListLabel to
          OrganizationMessage.Resource(Res.string.org_error_concept_blank_code_label),
        ManageLibraryUseCase.ConceptError.RemovedCodeListValues(listOf("oak", "pine")) to
          organizationMessage(Res.string.org_error_concept_removed_code_values, "oak, pine"),
        ManageLibraryUseCase.ConceptError.StableMeaningChanged to
          OrganizationMessage.Resource(Res.string.org_error_concept_stable_meaning_changed),
      )
    for ((error, expectedResource) in conceptCases) {
      val resolved = error.toOrganizationMessage()
      assertEquals(expectedResource, resolved)
      assertEquals(error.toFallbackEnglish(), resolveMessage(resolved))
    }
  }
}
