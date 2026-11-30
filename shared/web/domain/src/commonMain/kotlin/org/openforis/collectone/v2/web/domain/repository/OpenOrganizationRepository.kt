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
package org.openforis.collectone.v2.web.domain.repository

import kotlinx.coroutines.flow.StateFlow
import org.openforis.collectone.v2.web.domain.model.OrganizationNotice

/** Session state of the web console's organization pages. */
data class OrganizationSessionState(
  val openOrganizationId: String? = null,
  val notice: OrganizationNotice? = null,
  val isSaving: Boolean = false,
)

/**
 * Which organization the web console's organization page shows, along with its session notice and
 * saving flag. The organization and members pages read and update it atomically; whatever lists
 * that organization's content (its library) follows [openOrganizationId].
 *
 * Each client session has its own; it isn't stored.
 */
interface OpenOrganizationRepository {
  val session: StateFlow<OrganizationSessionState>

  /** ID of the organization the organization page shows, or `null` when it shows none. */
  val openOrganizationId: StateFlow<String?>

  /** Atomically replaces the session state with [transform] of the current state. */
  fun update(transform: (OrganizationSessionState) -> OrganizationSessionState)

  /** Records that the organization page shows [organizationId] (`null` for none). */
  fun setOpenOrganization(organizationId: String?) = update {
    it.copy(openOrganizationId = organizationId)
  }

  /** Resets session state to its defaults. */
  fun clear()
}
