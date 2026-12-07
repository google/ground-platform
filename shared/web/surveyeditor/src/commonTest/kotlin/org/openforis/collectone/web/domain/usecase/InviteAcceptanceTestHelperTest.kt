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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.datasource.local.store.seededStore
import org.openforis.collectone.app.data.repository.OrganizationRepositoryImpl
import org.openforis.collectone.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.app.domain.model.InvitationStatus
import org.openforis.collectone.app.domain.model.MembershipStatus
import org.openforis.collectone.app.domain.model.OrganizationRole
import org.openforis.collectone.app.domain.model.editor.Collaborator
import org.openforis.collectone.app.domain.model.editor.CollaboratorRole
import org.openforis.collectone.app.domain.model.editor.SharingSettings
import org.openforis.collectone.web.domain.usecase.SimulatedCollaboratorAcceptance.Rejection

class InviteAcceptanceTestHelperTest {
  @Test
  fun simulateAcceptInvite_onSharingSettings_requiresNameAndPendingInvite() {
    val pending = Collaborator("p@example.org", CollaboratorRole.DATA_COLLECTOR, inviteToken = "t")
    val withPending =
      SharingSettings(ownerEmail = "owner@example.org", collaborators = listOf(pending))

    assertEquals(
      SimulatedCollaboratorAcceptance.Rejected(Rejection.NAME_REQUIRED),
      withPending.simulateAcceptInvite("p@example.org", "  "),
    )
    assertEquals(
      SimulatedCollaboratorAcceptance.Rejected(Rejection.NOT_INVITED),
      withPending.simulateAcceptInvite("x@example.org", "X"),
    )

    val accepted =
      assertIs<SimulatedCollaboratorAcceptance.Updated>(
        withPending.simulateAcceptInvite("p@example.org", "Pat", "avatar:1", "2026-01-01")
      )
    val person = accepted.sharing.collaborators.single()
    assertEquals(InvitationStatus.ACCEPTED, person.status)
    assertNull(person.inviteToken)
    assertEquals("uid-p", person.userId)
    assertEquals("Pat", person.profile?.displayName)
    assertEquals(
      SimulatedCollaboratorAcceptance.Rejected(Rejection.ALREADY_JOINED),
      accepted.sharing.simulateAcceptInvite("p@example.org", "Pat"),
    )
  }

  @Test
  fun simulateAcceptInvite_onOrganizationRepository_activatesPendingMember() = runNow {
    val repository = OrganizationRepositoryImpl(seededStore())
    val useCase = InviteOrganizationMemberUseCase(repository)
    val orgId = SampleOrganizationsData.KENYA_FOREST_SERVICE

    assertNotNull(useCase(orgId, "grace.njeri@example.org", OrganizationRole.MANAGER))
    assertNull(repository.simulateAcceptInvite(orgId, "grace.njeri@example.org", "  "))

    val accepted =
      assertNotNull(
          repository.simulateAcceptInvite(orgId, "grace.njeri@example.org", " Grace ", "avatar:4")
        )
        .member("grace.njeri@example.org")
    assertNotNull(accepted)
    assertEquals(MembershipStatus.ACTIVE, accepted.status)
    assertEquals("Grace", accepted.displayName)
    assertEquals("avatar:4", accepted.profile?.photoUrl)
    assertEquals("uid-grace-njeri", accepted.userId)
    assertNull(accepted.inviteToken)
  }
}
