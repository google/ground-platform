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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.usecase.ResolvedLibrary
import org.openforis.collectone.v2.app.ui.common.AdminOnlyBadge
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.org_admin_panel
import org.openforis.collectone.v2.web.resources.org_admin_panel_subtitle
import org.openforis.collectone.v2.web.resources.org_back_to_organizations
import org.openforis.collectone.v2.web.resources.org_cost_controls_subtitle_global
import org.openforis.collectone.v2.web.resources.org_cost_controls_subtitle_manager
import org.openforis.collectone.v2.web.resources.org_cost_controls_subtitle_member
import org.openforis.collectone.v2.web.resources.org_cost_controls_title_global
import org.openforis.collectone.v2.web.resources.org_cost_tracking_subtitle
import org.openforis.collectone.v2.web.resources.org_cost_tracking_title
import org.openforis.collectone.v2.web.resources.org_details_subtitle_manager
import org.openforis.collectone.v2.web.resources.org_details_subtitle_member
import org.openforis.collectone.v2.web.resources.org_dictionary_subtitle
import org.openforis.collectone.v2.web.resources.org_dictionary_subtitle_admins
import org.openforis.collectone.v2.web.resources.org_imagery_subtitle_admins
import org.openforis.collectone.v2.web.resources.org_imagery_subtitle_manager
import org.openforis.collectone.v2.web.resources.org_imagery_subtitle_member
import org.openforis.collectone.v2.web.resources.org_members_subtitle
import org.openforis.collectone.v2.web.resources.org_members_subtitle_admins
import org.openforis.collectone.v2.web.resources.org_missing_body
import org.openforis.collectone.v2.web.resources.org_missing_title
import org.openforis.collectone.v2.web.resources.org_mobile_version_subtitle
import org.openforis.collectone.v2.web.resources.org_mobile_version_title
import org.openforis.collectone.v2.web.resources.org_nav_cost_quotas
import org.openforis.collectone.v2.web.resources.org_nav_global_library
import org.openforis.collectone.v2.web.resources.org_nav_governance
import org.openforis.collectone.v2.web.resources.org_organization_label
import org.openforis.collectone.v2.web.resources.org_platform_admins
import org.openforis.collectone.v2.web.resources.org_purposes_subtitle
import org.openforis.collectone.v2.web.resources.org_purposes_subtitle_admins
import org.openforis.collectone.v2.web.resources.org_surveys_subtitle_manager
import org.openforis.collectone.v2.web.resources.org_surveys_subtitle_member
import org.openforis.collectone.v2.web.resources.org_tab_cost_controls
import org.openforis.collectone.v2.web.resources.org_tab_details
import org.openforis.collectone.v2.web.resources.org_tab_dictionary
import org.openforis.collectone.v2.web.resources.org_tab_imagery
import org.openforis.collectone.v2.web.resources.org_tab_members
import org.openforis.collectone.v2.web.resources.org_tab_purposes
import org.openforis.collectone.v2.web.resources.org_tab_surveys
import org.openforis.collectone.v2.web.resources.org_tab_templates
import org.openforis.collectone.v2.web.resources.org_templates_subtitle
import org.openforis.collectone.v2.web.resources.org_templates_subtitle_admins
import org.openforis.collectone.v2.web.ui.common.ImageFilePicker
import org.openforis.collectone.v2.web.ui.common.NavItem
import org.openforis.collectone.v2.web.ui.common.OrganizationAvatar
import org.openforis.collectone.v2.web.ui.common.PaneScaffold
import org.openforis.collectone.v2.web.ui.common.SectionLabel
import org.openforis.collectone.v2.web.ui.common.SidePanelSeparator
import org.openforis.collectone.v2.web.ui.common.SidePanelSeparatorWidth
import org.openforis.collectone.v2.web.ui.common.WebHeaderContext
import org.openforis.collectone.v2.web.ui.common.WebHeaderSupportingText
import org.openforis.collectone.v2.web.ui.common.openPlatformImageFilePicker
import org.openforis.collectone.v2.web.ui.surveys.CreateSurveyDialog
import org.openforis.collectone.v2.web.ui.surveys.CreateSurveyRequest
import org.openforis.collectone.v2.web.ui.text.OrganizationMessage

/** The organization's logo, name, and summary line in the web header. */
@Composable
fun OrganizationHeaderContext(organization: Organization, surveyCount: Int) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (organization.isSynthetic) {
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(32.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Outlined.AdminPanelSettings,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(20.dp),
          )
        }
      }
      WebHeaderContext(title = stringResource(Res.string.org_admin_panel)) {
        WebHeaderSupportingText(
          stringResource(Res.string.org_admin_panel_subtitle),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    } else {
      OrganizationAvatar(name = organization.name, logoUrl = organization.logoUrl, size = 32.dp)
      WebHeaderContext(title = organization.name) {
        WebHeaderSupportingText(
          stringResource(Res.string.org_organization_label),
          color = MaterialTheme.colorScheme.primary,
        )
        WebHeaderSupportingText("·")
        WebHeaderSupportingText(
          organizationCountsText(
            memberCount = organization.activeMembers.size,
            surveyCount = surveyCount,
            isUnlisted = !organization.isListed,
          )
        )
      }
    }
  }
}

/**
 * One organization, laid out like the survey editor: a resizable left panel switches between
 * Organization details, Surveys, Members, Imagery, and the library's Purposes, Dictionary, and
 * Templates, and the content pane shows the selected section. Its impact numbers, which every
 * organization publishes, are on the Impact page (stringResource(Res.string.org_view_impact)).
 * Members can create surveys in it; Managers can also edit and delete the organization, invite
 * people, approve join requests, change roles, remove members, and edit its library. The last
 * Manager can't be demoted or removed.
 *
 * The page shows the open organization of [uiState] with its navigation panel, section panes,
 * notice banner, and stringResource(Res.string.org_create_survey) dialog; [library] is that
 * organization's library, edited through [libraryActions], and [imageryActions] edit its imagery
 * sources.
 *
 * @param sidePanelWidthDp width of the left panel, shared with the dashboard and Survey editor.
 * @param header the page header; it receives the click handler of its
 *   stringResource(Res.string.org_create_survey) button.
 * @param onOpenImpact opens the Impact page on an organization's published numbers.
 * @param initialTab the section to open on, instead of the default one.
 * @param onTabChange receives each section the user switches to.
 * @param isSaving whether a write to the organization, its imagery sources, or its library is in
 *   flight; saving the details waits for it.
 */
@Composable
fun OrganizationPage(
  uiState: OrganizationUiState,
  library: OrganizationLibraryUiState,
  actions: OrganizationActions,
  membershipActions: OrganizationMembershipActions,
  imageryActions: OrganizationImageryActions,
  libraryActions: OrganizationLibraryActions,
  sidePanelWidthDp: Float,
  onSidePanelWidthChange: (Float) -> Unit,
  onOpenSurvey: (surveyId: String) -> Unit,
  onCreateSurvey: (CreateSurveyRequest) -> Unit,
  surveyLibrary: (organizationId: String?) -> ResolvedLibrary,
  header: @Composable (onCreateSurveyClick: () -> Unit) -> Unit,
  onOpenCreateSurveyWizard: ((organizationId: String?) -> Unit)? = null,
  onOpenImpact: (organizationId: String) -> Unit = {},
  isLoading: Boolean = false,
  initialTab: OrganizationTab? = null,
  onTabChange: (OrganizationTab) -> Unit = {},
  imageFilePicker: ImageFilePicker = ::openPlatformImageFilePicker,
  isSaving: Boolean = uiState.isSaving,
) {
  val organization = uiState.openOrganization
  val isManager = organization != null && uiState.managesOrganization(organization)
  val isMember = organization != null && uiState.isMemberOf(organization)
  var tab by rememberOrganizationTab(organization, isManager, initialTab)
  var isCreatingSurvey by remember { mutableStateOf(false) }

  val triggerCreateSurvey: () -> Unit = {
    if (onOpenCreateSurveyWizard != null) {
      onOpenCreateSurveyWizard(organization?.id)
    } else {
      isCreatingSurvey = true
    }
  }

  Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
    header(triggerCreateSurvey)
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    if (organization == null) {
      OrganizationEmptyOrLoading(isLoading = isLoading, onBack = actions::openOrganizations)
      return@Column
    }

    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
      OrganizationNavigation(
        organization = organization,
        surveyCount = uiState.surveyCountInOrganization(organization.id),
        library = library,
        isManager = isManager,
        selected = tab,
        onSelect = {
          tab = it
          onTabChange(it)
        },
        modifier = Modifier.width(sidePanelWidthDp.dp).fillMaxHeight(),
      )
      SidePanelSeparator(
        widthDp = sidePanelWidthDp,
        onWidthChange = onSidePanelWidthChange,
        modifier = Modifier.width(SidePanelSeparatorWidth).fillMaxHeight(),
      )
      Surface(
        modifier = Modifier.weight(1f).fillMaxHeight(),
        color = MaterialTheme.colorScheme.surface,
      ) {
        OrganizationTabContent(
          tab = tab,
          uiState = uiState,
          library = library,
          isSaving = isSaving,
          actions = actions,
          membershipActions = membershipActions,
          imageryActions = imageryActions,
          libraryActions = libraryActions,
          organization = organization,
          isManager = isManager,
          isMember = isMember,
          onOpenSurvey = onOpenSurvey,
          onCreateSurvey = triggerCreateSurvey,
          onOpenImpact = onOpenImpact,
          isLoading = isLoading,
          imageFilePicker = imageFilePicker,
        )
      }
    }
  }

  if (isCreatingSurvey && organization != null) {
    CreateSurveyDialog(
      organizations = listOf(organization),
      surveyLibrary = surveyLibrary,
      onCreate = { request ->
        isCreatingSurvey = false
        onCreateSurvey(request)
      },
      onDismiss = { isCreatingSurvey = false },
      organization = organization,
    )
  }
}

@Composable
private fun rememberOrganizationTab(
  organization: Organization?,
  isManager: Boolean,
  initialTab: OrganizationTab?,
) =
  remember(organization?.id) {
    val defaultTab =
      if (organization?.isSynthetic == true) OrganizationTab.MEMBERS else OrganizationTab.DETAILS
    val shownInitialTab = initialTab?.takeIf {
      organization != null && it.isShownFor(organization, isManager)
    }
    mutableStateOf(shownInitialTab ?: defaultTab)
  }

@Composable
private fun OrganizationEmptyOrLoading(isLoading: Boolean, onBack: () -> Unit) {
  if (isLoading) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      CircularProgressIndicator()
    }
  } else {
    MissingOrganization(onBack = onBack)
  }
}

@Composable
private fun OrganizationTabContent(
  tab: OrganizationTab,
  uiState: OrganizationUiState,
  library: OrganizationLibraryUiState,
  isSaving: Boolean,
  actions: OrganizationActions,
  membershipActions: OrganizationMembershipActions,
  imageryActions: OrganizationImageryActions,
  libraryActions: OrganizationLibraryActions,
  organization: Organization,
  isManager: Boolean,
  isMember: Boolean,
  onOpenSurvey: (surveyId: String) -> Unit,
  onCreateSurvey: () -> Unit,
  onOpenImpact: (organizationId: String) -> Unit,
  isLoading: Boolean,
  imageFilePicker: ImageFilePicker,
) {
  PaneScaffold(
    title = organizationTabTitle(tab, organization),
    subtitle = organizationTabSubtitle(tab, organization, isManager),
    titleTrailing =
      if (organizationTabShowsAdminBadge(tab, organization)) ({ AdminOnlyBadge() }) else null,
  ) {
    NoticeSlot(uiState.notice, onDismiss = actions::dismissNotice)
    when (tab) {
      OrganizationTab.DETAILS ->
        DetailsPane(
          uiState = uiState,
          actions = actions,
          organization = organization,
          isManager = isManager,
          onOpenImpact = onOpenImpact,
          imageFilePicker = imageFilePicker,
          isSaving = isSaving,
        )
      OrganizationTab.SURVEYS ->
        SurveysPane(uiState, organization, isMember, onOpenSurvey, onCreateSurvey, isLoading)
      OrganizationTab.MEMBERS -> MembersPane(uiState, membershipActions, organization, isManager)
      OrganizationTab.IMAGERY_SOURCES -> ImagerySourcesPane(imageryActions, organization, isManager)
      OrganizationTab.PURPOSES -> PurposesPane(library, libraryActions, organization, isLoading)
      OrganizationTab.DICTIONARY -> DictionaryPane(library, libraryActions, organization, isLoading)
      OrganizationTab.TEMPLATES -> TemplatesPane(library, libraryActions, organization, isLoading)
      OrganizationTab.COST_CONTROLS -> CostControlsPane(organization, isManager, actions)
      OrganizationTab.COST_TRACKING -> CostTrackingPane(uiState, isLoading)
      OrganizationTab.MOBILE_APP -> MobileClientVersionPane(LocalClientVersionRepository.current)
    }
  }
}

private fun organizationTabShowsAdminBadge(
  tab: OrganizationTab,
  organization: Organization,
): Boolean =
  when (tab) {
    OrganizationTab.COST_TRACKING,
    OrganizationTab.MOBILE_APP -> true
    OrganizationTab.DETAILS,
    OrganizationTab.SURVEYS -> false
    else -> organization.isSynthetic
  }

@Composable
private fun organizationTabTitle(tab: OrganizationTab, organization: Organization): String =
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
  }

@Composable
private fun organizationTabSubtitle(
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
  }

/** Shows the pending organization notice, if any, at the top of a pane. */
@Composable
private fun NoticeSlot(notice: OrganizationMessage?, onDismiss: () -> Unit) {
  if (notice != null) {
    Box(modifier = Modifier.widthIn(max = OrganizationPaneMaxWidth)) {
      OrganizationNotice(notice, onDismiss = onDismiss)
    }
  }
}

/** Left panel listing the page's sections, styled like the survey editor's navigation. */
@Composable
private fun OrganizationNavigation(
  organization: Organization,
  surveyCount: Int,
  library: OrganizationLibraryUiState,
  isManager: Boolean,
  selected: OrganizationTab,
  onSelect: (OrganizationTab) -> Unit,
  modifier: Modifier = Modifier,
) {
  val memberCount =
    organization.activeMembers.size + (if (isManager) organization.pendingRequests.size else 0)
  Surface(modifier = modifier, color = MaterialTheme.colorScheme.surface) {
    Column(
      modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      if (!organization.isSynthetic) {
        NavItem(
          label = stringResource(OrganizationTab.DETAILS.label),
          icon = Icons.Outlined.Info,
          selected = selected == OrganizationTab.DETAILS,
          onClick = { onSelect(OrganizationTab.DETAILS) },
        )
        NavItem(
          label = stringResource(OrganizationTab.SURVEYS.label),
          icon = Icons.Outlined.Map,
          selected = selected == OrganizationTab.SURVEYS,
          onClick = { onSelect(OrganizationTab.SURVEYS) },
          trailing = "$surveyCount",
        )
      }
      NavItem(
        label =
          if (organization.isSynthetic) stringResource(Res.string.org_platform_admins)
          else stringResource(OrganizationTab.MEMBERS.label),
        icon =
          if (organization.isSynthetic) Icons.Outlined.AdminPanelSettings else Icons.Outlined.Group,
        selected = selected == OrganizationTab.MEMBERS,
        onClick = { onSelect(OrganizationTab.MEMBERS) },
        trailing = "$memberCount",
      )
      NavItem(
        label = stringResource(OrganizationTab.IMAGERY_SOURCES.label),
        icon = Icons.Outlined.Layers,
        selected = selected == OrganizationTab.IMAGERY_SOURCES,
        onClick = { onSelect(OrganizationTab.IMAGERY_SOURCES) },
        trailing = "${organization.imagerySources.size}",
      )
      if (organization.isSynthetic) {
        Spacer(Modifier.height(8.dp))
        SectionLabel(stringResource(Res.string.org_nav_global_library))
      }
      NavItem(
        label = stringResource(OrganizationTab.PURPOSES.label),
        icon = Icons.Outlined.Flag,
        selected = selected == OrganizationTab.PURPOSES,
        onClick = { onSelect(OrganizationTab.PURPOSES) },
        trailing = "${library.purposePacks.size}",
      )
      NavItem(
        label = stringResource(OrganizationTab.TEMPLATES.label),
        icon = Icons.Outlined.Description,
        selected = selected == OrganizationTab.TEMPLATES,
        onClick = { onSelect(OrganizationTab.TEMPLATES) },
        trailing = "${library.formTemplates.size}",
      )
      NavItem(
        label = stringResource(OrganizationTab.DICTIONARY.label),
        icon = Icons.Outlined.Book,
        selected = selected == OrganizationTab.DICTIONARY,
        onClick = { onSelect(OrganizationTab.DICTIONARY) },
        trailing = "${library.totalConceptCount}",
      )
      if (organization.isSynthetic) {
        Spacer(Modifier.height(8.dp))
        SectionLabel(stringResource(Res.string.org_nav_cost_quotas))
        NavItem(
          label = stringResource(OrganizationTab.COST_CONTROLS.label),
          icon = Icons.Outlined.Tune,
          selected = selected == OrganizationTab.COST_CONTROLS,
          onClick = { onSelect(OrganizationTab.COST_CONTROLS) },
        )
        NavItem(
          label = stringResource(OrganizationTab.COST_TRACKING.label),
          icon = Icons.Outlined.Insights,
          selected = selected == OrganizationTab.COST_TRACKING,
          onClick = { onSelect(OrganizationTab.COST_TRACKING) },
        )
        NavItem(
          label = stringResource(OrganizationTab.MOBILE_APP.label),
          icon = Icons.Outlined.SystemUpdate,
          selected = selected == OrganizationTab.MOBILE_APP,
          onClick = { onSelect(OrganizationTab.MOBILE_APP) },
        )
      } else if (isManager) {
        Spacer(Modifier.height(8.dp))
        SectionLabel(stringResource(Res.string.org_nav_governance))
        NavItem(
          label = stringResource(OrganizationTab.COST_CONTROLS.label),
          icon = Icons.Outlined.Tune,
          selected = selected == OrganizationTab.COST_CONTROLS,
          onClick = { onSelect(OrganizationTab.COST_CONTROLS) },
        )
      }
    }
  }
}

/** Whether [OrganizationNavigation] offers this section for [organization]. */
private fun OrganizationTab.isShownFor(organization: Organization, isManager: Boolean): Boolean =
  when (this) {
    OrganizationTab.DETAILS,
    OrganizationTab.SURVEYS -> !organization.isSynthetic
    OrganizationTab.COST_CONTROLS -> organization.isSynthetic || isManager
    OrganizationTab.COST_TRACKING,
    OrganizationTab.MOBILE_APP -> organization.isSynthetic
    OrganizationTab.MEMBERS,
    OrganizationTab.IMAGERY_SOURCES,
    OrganizationTab.PURPOSES,
    OrganizationTab.DICTIONARY,
    OrganizationTab.TEMPLATES -> true
  }

@Composable
private fun MissingOrganization(onBack: () -> Unit) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(48.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(stringResource(Res.string.org_missing_title), style = MaterialTheme.typography.titleMedium)
    Text(
      stringResource(Res.string.org_missing_body),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(onClick = onBack) { Text(stringResource(Res.string.org_back_to_organizations)) }
  }
}

// ---------------------------------------------------------------------------------------------
// Surveys
// ---------------------------------------------------------------------------------------------
