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
import org.openforis.collectone.app.domain.model.InvitationStatus
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.editor.SharingSettings
import org.openforis.collectone.app.domain.repository.OrganizationRepository

/** Result of simulating a collaborator invite acceptance in tests. */
sealed interface SimulatedCollaboratorAcceptance {
  data class Updated(val sharing: SharingSettings) : SimulatedCollaboratorAcceptance

  data class Rejected(val reason: Rejection) : SimulatedCollaboratorAcceptance

  enum class Rejection {
    NAME_REQUIRED,
    NOT_INVITED,
    ALREADY_JOINED,
  }
}

/** Deterministic stand-in account ID for [email] (`uid-<local part>`), for tests only. */
fun simulatedInviteUserId(email: String): String =
  "uid-${email.substringBefore('@').replace('.', '-')}"

/**
 * Test helper that simulates invitee [email] opening their survey invite link, signing in, and
 * accepting. Moved out of production [InviteCollaboratorUseCase] so production code never fakes
 * invite acceptance.
 */
fun SharingSettings.simulateAcceptInvite(
  email: String,
  displayName: String,
  photoUrl: String? = null,
  cachedOn: String = "",
): SimulatedCollaboratorAcceptance {
  val name = displayName.trim()
  val person = collaborators.firstOrNull { it.email == email }
  return when {
    name.isEmpty() ->
      SimulatedCollaboratorAcceptance.Rejected(
        SimulatedCollaboratorAcceptance.Rejection.NAME_REQUIRED
      )
    person == null ->
      SimulatedCollaboratorAcceptance.Rejected(
        SimulatedCollaboratorAcceptance.Rejection.NOT_INVITED
      )
    person.status == InvitationStatus.ACCEPTED ->
      SimulatedCollaboratorAcceptance.Rejected(
        SimulatedCollaboratorAcceptance.Rejection.ALREADY_JOINED
      )
    else ->
      SimulatedCollaboratorAcceptance.Updated(
        copy(
          collaborators =
            collaborators.map {
              if (it.email == email) {
                it.copy(
                  status = InvitationStatus.ACCEPTED,
                  inviteToken = null,
                  userId = simulatedInviteUserId(email),
                  profile = CachedProfile(name, photoUrl, cachedOn),
                )
              } else {
                it
              }
            }
        )
      )
  }
}

/**
 * Test helper that simulates invitee [email] accepting their pending invite to [organizationId]
 * directly in [OrganizationRepository]. Returns `null` when [displayName] is blank or the
 * repository refuses the update.
 */
suspend fun OrganizationRepository.simulateAcceptInvite(
  organizationId: String,
  email: String,
  displayName: String,
  photoUrl: String? = null,
): Organization? {
  val trimmed = displayName.trim()
  if (trimmed.isEmpty()) return null
  return acceptInvite(
    organizationId = organizationId,
    email = email,
    userId = simulatedInviteUserId(email),
    profile = CachedProfile(trimmed, photoUrl, ""),
  )
}
