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

import org.openforis.collectone.v2.web.domain.model.OrganizationNotice
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.org_error_library_managers_only
import org.openforis.collectone.v2.web.resources.org_error_not_found
import org.openforis.collectone.v2.web.resources.org_notice_create_failed
import org.openforis.collectone.v2.web.resources.org_notice_create_failed_country
import org.openforis.collectone.v2.web.resources.org_notice_created
import org.openforis.collectone.v2.web.resources.org_notice_deleted
import org.openforis.collectone.v2.web.resources.org_notice_last_manager_leave
import org.openforis.collectone.v2.web.resources.org_notice_last_manager_role
import org.openforis.collectone.v2.web.resources.org_notice_left
import org.openforis.collectone.v2.web.resources.org_notice_role_all_users
import org.openforis.collectone.v2.web.resources.org_notice_save_failed_country
import org.openforis.collectone.v2.web.ui.text.OrganizationMessage
import org.openforis.collectone.v2.web.ui.text.organizationMessage

internal fun OrganizationNotice.toOrganizationMessage(): OrganizationMessage =
  when (this) {
    is OrganizationNotice.Created ->
      organizationMessage(Res.string.org_notice_created, organizationName)
    is OrganizationNotice.CreateFailed ->
      organizationMessage(Res.string.org_notice_create_failed, organizationName)
    is OrganizationNotice.CreateFailedCountry ->
      organizationMessage(Res.string.org_notice_create_failed_country, organizationName)
    OrganizationNotice.SaveFailedCountry ->
      organizationMessage(Res.string.org_notice_save_failed_country)
    is OrganizationNotice.Deleted ->
      organizationMessage(Res.string.org_notice_deleted, organizationName)
    is OrganizationNotice.RoleAllUsers ->
      organizationMessage(Res.string.org_notice_role_all_users, organizationName)
    OrganizationNotice.LastManagerRole ->
      organizationMessage(Res.string.org_notice_last_manager_role)
    OrganizationNotice.LastManagerLeave ->
      organizationMessage(Res.string.org_notice_last_manager_leave)
    OrganizationNotice.NotFound -> organizationMessage(Res.string.org_error_not_found)
    is OrganizationNotice.LibraryManagersOnly ->
      organizationMessage(Res.string.org_error_library_managers_only, organizationName)
    is OrganizationNotice.Left -> organizationMessage(Res.string.org_notice_left, organizationName)
  }
