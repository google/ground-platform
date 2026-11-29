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

import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.app.domain.model.Organization

/** Moving between the organizations directory and an organization's page, and its notices. */
internal class OrganizationNavigationHandler(private val core: OrganizationStore) :
  OrganizationNavigationActions {
  // --- Navigation & notices ---

  override fun openAdminPanel() {
    core.update { it.copy(openOrganizationId = Organization.ALL_USERS_ID, notice = null) }
    core.emit(OrganizationEvent.AdminPanelOpened)
  }

  override fun openOrganization(organizationId: String) {
    if (organizationId == Organization.ALL_USERS_ID) {
      openAdminPanel()
      return
    }
    core.update { it.copy(openOrganizationId = organizationId, notice = null) }
    core.emit(OrganizationEvent.OrganizationOpened(organizationId))
  }

  override fun openOrganizations() {
    core.update { it.copy(notice = null) }
    core.emit(OrganizationEvent.OrganizationsOpened)
  }

  override fun dismissNotice() {
    core.update { it.copy(notice = null) }
  }
}
