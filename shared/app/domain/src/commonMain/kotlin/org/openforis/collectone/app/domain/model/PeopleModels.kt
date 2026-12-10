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
package org.openforis.collectone.app.domain.model

import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Identity primitives shared by survey ACLs (`Collaborator`) and organization memberships
 * (`OrganizationMember`): invitation state, cached account profiles, and invite links.
 */

/** Mirrors `AclEntry.InvitationStatus`. */
enum class InvitationStatus {
  PENDING,
  ACCEPTED,
}

/**
 * Name and photo copied from the invitee's account when they accept the invite link, so people
 * lists can show them by name without querying the identity provider every time.
 *
 * [photoUrl] is normally an HTTPS URL. The sample data uses `avatar:<n>` placeholders, which are
 * drawn as illustrated portraits (see `ProfileAvatar`).
 */
data class CachedProfile(
  val displayName: String,
  val photoUrl: String? = null,
  val cachedOn: String = "",
)

/** Invite links and the name suggested on the demo acceptance screen. */
object InviteLinks {
  const val DEFAULT_WEB_BASE_URL = "https://collect-one.example.org"
  const val BASE_URL = "$DEFAULT_WEB_BASE_URL/join/"

  fun url(token: String) = BASE_URL + token

  fun surveyInviteUrl(
    surveyId: String,
    token: String,
    baseUrl: String = DEFAULT_WEB_BASE_URL,
  ): String = "${baseUrl.trimEnd('/')}/#join/${surveyId.ifBlank { "draft" }}/$token"

  fun organizationInviteUrl(
    organizationId: String,
    token: String,
    baseUrl: String = DEFAULT_WEB_BASE_URL,
  ): String = "${baseUrl.trimEnd('/')}/#org-join/$organizationId/$token"

  /**
   * A fresh random invite token such as `k7q2-mx4p-9tgh-w3nd` (no ambiguous characters). Whoever
   * holds it can accept the invitation, so it comes from the platform's secure random source
   * (through [Uuid.random]) and is long enough not to be guessed.
   */
  @OptIn(ExperimentalUuidApi::class)
  fun newToken(): String {
    val alphabet = "abcdefghjkmnpqrstuvwxyz23456789"
    return Uuid.random()
      .toByteArray()
      .map { alphabet[(it.toInt() and 0xFF) % alphabet.length] }
      .chunked(4) { it.joinToString("") }
      .joinToString("-")
  }

  /** Guesses a display name from an email local part, e.g. `grace.njeri@…` → "Grace Njeri". */
  fun suggestedName(email: String): String =
    email
      .substringBefore('@')
      .split('.', '_', '-', '+')
      .filter { it.isNotBlank() }
      .joinToString(" ") { part -> part.replaceFirstChar { it.uppercaseChar() } }

  /** Up to two initials from a full name or email. */
  fun initials(nameOrEmail: String): String {
    val base = if ('@' in nameOrEmail) suggestedName(nameOrEmail) else nameOrEmail
    val words = base.split(' ').filter { it.isNotBlank() }
    return when {
      words.isEmpty() -> "?"
      words.size == 1 -> words[0].take(1).uppercase()
      else -> (words.first().take(1) + words.last().take(1)).uppercase()
    }
  }
}
