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

import org.openforis.collectone.app.domain.model.InvitationStatus
import org.openforis.collectone.app.domain.model.InviteLinks
import org.openforis.collectone.app.domain.model.editor.Collaborator
import org.openforis.collectone.app.domain.model.editor.CollaboratorRole
import org.openforis.collectone.app.domain.model.editor.SharingSettings

/**
 * Rules for the people on a survey's access list: inviting them (with a fresh invite link) and
 * reissuing links. Pure transformations of [SharingSettings]; the Survey editor keeps the result in
 * its draft until it's published.
 */
class InviteCollaboratorUseCase(private val newInviteToken: () -> String = InviteLinks::newToken) {

  /** Result of a change to the access list. */
  sealed interface Outcome {
    data class Updated(val sharing: SharingSettings) : Outcome

    /** The change was refused, for [reason]. */
    data class Rejected(val reason: Rejection) : Outcome
  }

  /** Why a change to the access list was refused. */
  enum class Rejection {
    INVALID_EMAIL,
    /** The address is the survey owner's. */
    IS_OWNER,
  }

  /**
   * Adds [email] to [sharing] with [role], or updates their role if they're already listed. New
   * people get a pending invite with a fresh invite link token.
   */
  fun invite(sharing: SharingSettings, email: String, role: CollaboratorRole): Outcome {
    val normalized = email.trim().lowercase()
    if (!EMAIL.matches(normalized)) return Outcome.Rejected(Rejection.INVALID_EMAIL)
    if (normalized == sharing.ownerEmail.lowercase()) {
      return Outcome.Rejected(Rejection.IS_OWNER)
    }
    val existing = sharing.collaborators.indexOfFirst { it.email.lowercase() == normalized }
    val updated = sharing.collaborators.toMutableList()
    if (existing >= 0) {
      updated[existing] = updated[existing].copy(role = role)
    } else {
      updated += Collaborator(normalized, role, inviteToken = newInviteToken())
    }
    return Outcome.Updated(sharing.copy(collaborators = updated))
  }

  /** Invalidates the old invite link of pending collaborator [email] and issues a new one. */
  fun resetInviteLink(sharing: SharingSettings, email: String): SharingSettings =
    sharing.copy(
      collaborators =
        sharing.collaborators.map {
          if (it.email == email && it.status == InvitationStatus.PENDING) {
            it.copy(inviteToken = newInviteToken())
          } else {
            it
          }
        }
    )

  private companion object {
    val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
  }
}
