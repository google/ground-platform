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
package org.openforis.collectone.server.service

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.openforis.collectone.proto.survey.AclEntry
import org.openforis.collectone.proto.survey.MembershipStatus
import org.openforis.collectone.proto.survey.MutateOrganizationRequest
import org.openforis.collectone.proto.survey.MutateSurveyRequest
import org.openforis.collectone.proto.survey.Organization
import org.openforis.collectone.proto.survey.OrganizationMember
import org.openforis.collectone.proto.survey.OrganizationMutation
import org.openforis.collectone.proto.survey.OrganizationRole
import org.openforis.collectone.proto.survey.Role
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyMutation
import org.openforis.collectone.proto.userdata.UserDataSeed
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.auth.CallerElement
import org.openforis.collectone.server.data.InMemoryDataStore
import org.openforis.collectone.server.messaging.InviteNotifier
import org.openforis.collectone.server.messaging.OrganizationInviteNotification
import org.openforis.collectone.server.messaging.SurveyInviteNotification

class InviteNotificationTest {

  private class RecordingInviteNotifier : InviteNotifier {
    val surveyInvites = mutableListOf<SurveyInviteNotification>()
    val organizationInvites = mutableListOf<OrganizationInviteNotification>()

    override fun notifySurveyInvites(invites: List<SurveyInviteNotification>) {
      surveyInvites += invites
    }

    override fun notifyOrganizationInvites(invites: List<OrganizationInviteNotification>) {
      organizationInvites += invites
    }
  }

  private fun pendingCollectorAcl(inviteToken: String) =
    SurveyAcl(
      entries =
        listOf(
          AclEntry(
            email = "field1@example.org",
            role = Role.ROLE_DATA_COLLECTOR,
            invitation_status = AclEntry.InvitationStatus.INVITATION_STATUS_PENDING,
            invite_token = inviteToken,
          )
        )
    )

  private suspend fun CollectOneBackend.mutateInviteSurvey(
    clientSeq: Long,
    upsert: SurveyDef? = null,
    aclUpsert: SurveyAcl? = null,
  ) {
    MutateSurvey(
      MutateSurveyRequest(
        survey_id = "s-invite-1",
        mutations =
          listOf(
            SurveyMutation(
              client_id = "c1",
              client_seq = clientSeq,
              upsert = upsert,
              acl_upsert = aclUpsert,
            )
          ),
      )
    )
  }

  @Test
  fun mutateSurvey_notifiesOnlyNewlyAddedOrRotatedPendingInvites() = runTest {
    val store = InMemoryDataStore(UserDataSeed())
    val notifier = RecordingInviteNotifier()
    val backend = CollectOneBackend(store = store, inviteNotifier = notifier)
    val caller =
      Caller(
        userId = "uid-owner",
        email = "owner@example.org",
        emailVerified = true,
        displayName = "Survey Owner",
        isAdmin = true,
      )

    withContext(CallerElement(caller)) {
      backend.registerCaller(caller)
      // Create survey and invite first collaborator.
      backend.mutateInviteSurvey(
        clientSeq = 1L,
        upsert = SurveyDef(survey_id = "s-invite-1", title = "Canopy Monitoring"),
        aclUpsert = pendingCollectorAcl("tok-initial"),
      )
      assertEquals(1, notifier.surveyInvites.size)
      val first = notifier.surveyInvites.single()
      assertEquals("s-invite-1", first.surveyId)
      assertEquals("Canopy Monitoring", first.surveyTitle)
      assertEquals("field1@example.org", first.recipientEmail)
      assertEquals(Role.ROLE_DATA_COLLECTOR, first.role)
      assertEquals("tok-initial", first.inviteToken)
      assertEquals("owner@example.org", first.inviterEmail)
      assertEquals("Survey Owner", first.inviterDisplayName)

      // Updating the survey title without changing the ACL token does not resend the invite.
      backend.mutateInviteSurvey(clientSeq = 2L, upsert = SurveyDef(title = "Canopy Monitoring v2"))
      assertEquals(1, notifier.surveyInvites.size)

      // Rotating the invite link token sends a new notification.
      backend.mutateInviteSurvey(clientSeq = 3L, aclUpsert = pendingCollectorAcl("tok-rotated"))
      assertEquals(2, notifier.surveyInvites.size)
      assertEquals("tok-rotated", notifier.surveyInvites.last().inviteToken)
    }
  }

  @Test
  fun mutateOrganization_notifiesOnlyNewlyAddedOrRotatedPendingMemberInvites() = runTest {
    val store = InMemoryDataStore(UserDataSeed())
    val notifier = RecordingInviteNotifier()
    val backend = CollectOneBackend(store = store, inviteNotifier = notifier)
    val caller =
      Caller(
        userId = "uid-admin",
        email = "admin@example.org",
        emailVerified = true,
        displayName = "Org Admin",
        isAdmin = true,
      )

    withContext(CallerElement(caller)) {
      backend.registerCaller(caller)
      backend.MutateOrganization(
        MutateOrganizationRequest(
          organization_id = "org-1",
          mutations =
            listOf(
              OrganizationMutation(
                client_id = "c1",
                client_seq = 1L,
                upsert =
                  Organization(
                    organization_id = "org-1",
                    name = "Earth Engine Partners",
                    members =
                      listOf(
                        OrganizationMember(
                          email = "partner@example.org",
                          role = OrganizationRole.ORGANIZATION_ROLE_MANAGER,
                          status = MembershipStatus.MEMBERSHIP_STATUS_INVITED,
                          invite_token = "org-tok-1",
                        )
                      ),
                  ),
              )
            ),
        )
      )
      assertEquals(1, notifier.organizationInvites.size)
      val invite = notifier.organizationInvites.single()
      assertEquals("org-1", invite.organizationId)
      assertEquals("Earth Engine Partners", invite.organizationName)
      assertEquals("partner@example.org", invite.recipientEmail)
      assertEquals(OrganizationRole.ORGANIZATION_ROLE_MANAGER, invite.role)
      assertEquals("org-tok-1", invite.inviteToken)
      assertEquals("admin@example.org", invite.inviterEmail)

      // Unrelated organization description update does not resend the invite.
      backend.MutateOrganization(
        MutateOrganizationRequest(
          organization_id = "org-1",
          mutations =
            listOf(
              OrganizationMutation(
                client_id = "c1",
                client_seq = 2L,
                upsert = Organization(description = "Updated description"),
              )
            ),
        )
      )
      assertEquals(1, notifier.organizationInvites.size)
    }
  }
}
