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

/**
 * The invite tokens an access list held before a change, by invitee, to tell which invitations the
 * change adds or renews. Surveys and organizations both notify the invitees of those.
 */
internal class PreviousInviteTokens
private constructor(private val tokensByEmail: Map<String, String>) {
  /**
   * Whether [inviteToken] for [email] is an invitation to send: both are set, and the invitee had
   * no token or a different one before.
   */
  fun isNewInvite(email: String, inviteToken: String): Boolean =
    email.isNotBlank() &&
      inviteToken.isNotBlank() &&
      tokensByEmail[normalizedInviteEmail(email)] != inviteToken

  companion object {
    /** The tokens of [entries] (none when `null`), read with [email] and [inviteToken]. */
    fun <T> of(
      entries: List<T>?,
      email: (T) -> String,
      inviteToken: (T) -> String,
    ): PreviousInviteTokens =
      PreviousInviteTokens(
        entries
          .orEmpty()
          .filter { email(it).isNotBlank() }
          .associate { normalizedInviteEmail(email(it)) to inviteToken(it) }
      )
  }
}

/** [email] as invitations compare it: trimmed and lowercased. */
internal fun normalizedInviteEmail(email: String): String = email.trim().lowercase()
