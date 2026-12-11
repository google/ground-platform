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
package org.openforis.collectone.web.ui.organization

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.org_cost_controls_subtitle_global
import org.openforis.collectone.web.resources.org_cost_controls_subtitle_manager
import org.openforis.collectone.web.resources.org_cost_controls_subtitle_member
import org.openforis.collectone.web.resources.org_cost_controls_title_global
import org.openforis.collectone.web.resources.org_cost_tracking_subtitle
import org.openforis.collectone.web.resources.org_cost_tracking_title
import org.openforis.collectone.web.resources.org_details_subtitle_manager
import org.openforis.collectone.web.resources.org_details_subtitle_member
import org.openforis.collectone.web.resources.org_dictionary_subtitle
import org.openforis.collectone.web.resources.org_dictionary_subtitle_admins
import org.openforis.collectone.web.resources.org_feedback_subtitle
import org.openforis.collectone.web.resources.org_feedback_title
import org.openforis.collectone.web.resources.org_imagery_subtitle_admins
import org.openforis.collectone.web.resources.org_imagery_subtitle_manager
import org.openforis.collectone.web.resources.org_imagery_subtitle_member
import org.openforis.collectone.web.resources.org_members_subtitle
import org.openforis.collectone.web.resources.org_members_subtitle_admins
import org.openforis.collectone.web.resources.org_mobile_version_subtitle
import org.openforis.collectone.web.resources.org_mobile_version_title
import org.openforis.collectone.web.resources.org_platform_admins
import org.openforis.collectone.web.resources.org_purposes_subtitle
import org.openforis.collectone.web.resources.org_purposes_subtitle_admins
import org.openforis.collectone.web.resources.org_surveys_subtitle_manager
import org.openforis.collectone.web.resources.org_surveys_subtitle_member
import org.openforis.collectone.web.resources.org_tab_cost_controls
import org.openforis.collectone.web.resources.org_tab_details
import org.openforis.collectone.web.resources.org_tab_dictionary
import org.openforis.collectone.web.resources.org_tab_imagery
import org.openforis.collectone.web.resources.org_tab_members
import org.openforis.collectone.web.resources.org_tab_purposes
import org.openforis.collectone.web.resources.org_tab_surveys
import org.openforis.collectone.web.resources.org_tab_templates
import org.openforis.collectone.web.resources.org_templates_subtitle
import org.openforis.collectone.web.resources.org_templates_subtitle_admins

internal fun organizationTabShowsAdminBadge(
  tab: OrganizationTab,
  organization: Organization,
): Boolean =
  when (tab) {
    OrganizationTab.COST_TRACKING,
    OrganizationTab.MOBILE_APP,
    OrganizationTab.FEEDBACK -> true
    OrganizationTab.DETAILS,
    OrganizationTab.SURVEYS -> false
    else -> organization.isSynthetic
  }

@Composable
internal fun organizationTabTitle(tab: OrganizationTab, organization: Organization): String =
  when (tab) {
    OrganizationTab.DETAILS -> stringResource(Res.string.org_tab_details)
    OrganizationTab.SURVEYS -> stringResource(Res.string.org_tab_surveys)
    OrganizationTab.MEMBERS ->
      if (organization.isSynthetic) stringResource(Res.string.org_platform_admins)
      else stringResource(Res.string.org_tab_members)
    OrganizationTab.IMAGERY_SOURCES -> stringResource(Res.string.org_tab_imagery)
    OrganizationTab.PURPOSES -> stringResource(Res.string.org_tab_purposes)
    OrganizationTab.DICTIONARY -> stringResource(Res.string.org_tab_dictionary)
    OrganizationTab.TEMPLATES -> stringResource(Res.string.org_tab_templates)
    OrganizationTab.COST_CONTROLS ->
      if (organization.isSynthetic) stringResource(Res.string.org_cost_controls_title_global)
      else stringResource(Res.string.org_tab_cost_controls)
    OrganizationTab.COST_TRACKING -> stringResource(Res.string.org_cost_tracking_title)
    OrganizationTab.MOBILE_APP -> stringResource(Res.string.org_mobile_version_title)
    OrganizationTab.FEEDBACK -> stringResource(Res.string.org_feedback_title)
  }

@Composable
internal fun organizationTabSubtitle(
  tab: OrganizationTab,
  organization: Organization,
  isManager: Boolean,
): String =
  if (organization.isSynthetic) {
    syntheticOrganizationTabSubtitle(tab)
  } else {
    regularOrganizationTabSubtitle(tab, organization.name, isManager)
  }

@Composable
private fun syntheticOrganizationTabSubtitle(tab: OrganizationTab): String =
  when (tab) {
    OrganizationTab.MEMBERS -> stringResource(Res.string.org_members_subtitle_admins)
    OrganizationTab.IMAGERY_SOURCES -> stringResource(Res.string.org_imagery_subtitle_admins)
    OrganizationTab.PURPOSES -> stringResource(Res.string.org_purposes_subtitle_admins)
    OrganizationTab.DICTIONARY -> stringResource(Res.string.org_dictionary_subtitle_admins)
    OrganizationTab.TEMPLATES -> stringResource(Res.string.org_templates_subtitle_admins)
    OrganizationTab.COST_CONTROLS -> stringResource(Res.string.org_cost_controls_subtitle_global)
    OrganizationTab.COST_TRACKING -> stringResource(Res.string.org_cost_tracking_subtitle)
    OrganizationTab.MOBILE_APP -> stringResource(Res.string.org_mobile_version_subtitle)
    OrganizationTab.FEEDBACK -> stringResource(Res.string.org_feedback_subtitle)
    OrganizationTab.DETAILS,
    OrganizationTab.SURVEYS -> ""
  }

@Composable
private fun regularOrganizationTabSubtitle(
  tab: OrganizationTab,
  organizationName: String,
  isManager: Boolean,
): String =
  when (tab) {
    OrganizationTab.DETAILS ->
      stringResource(
        if (isManager) Res.string.org_details_subtitle_manager
        else Res.string.org_details_subtitle_member,
        organizationName,
      )
    OrganizationTab.SURVEYS ->
      stringResource(
        if (isManager) Res.string.org_surveys_subtitle_manager
        else Res.string.org_surveys_subtitle_member,
        organizationName,
      )
    OrganizationTab.MEMBERS -> stringResource(Res.string.org_members_subtitle, organizationName)
    OrganizationTab.IMAGERY_SOURCES ->
      stringResource(
        if (isManager) Res.string.org_imagery_subtitle_manager
        else Res.string.org_imagery_subtitle_member,
        organizationName,
      )
    OrganizationTab.PURPOSES -> stringResource(Res.string.org_purposes_subtitle, organizationName)
    OrganizationTab.DICTIONARY ->
      stringResource(Res.string.org_dictionary_subtitle, organizationName)
    OrganizationTab.TEMPLATES -> stringResource(Res.string.org_templates_subtitle, organizationName)
    OrganizationTab.COST_CONTROLS ->
      stringResource(
        if (isManager) Res.string.org_cost_controls_subtitle_manager
        else Res.string.org_cost_controls_subtitle_member,
        organizationName,
      )
    OrganizationTab.COST_TRACKING -> stringResource(Res.string.org_cost_tracking_subtitle)
    OrganizationTab.MOBILE_APP -> stringResource(Res.string.org_mobile_version_subtitle)
    OrganizationTab.FEEDBACK -> stringResource(Res.string.org_feedback_subtitle)
  }
