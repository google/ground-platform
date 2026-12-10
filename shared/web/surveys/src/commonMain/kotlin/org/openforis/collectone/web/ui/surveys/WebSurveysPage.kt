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
package org.openforis.collectone.web.ui.surveys

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.ui.common.FlatFilterChip
import org.openforis.collectone.app.ui.dashboard.DashboardSurveysUiState
import org.openforis.collectone.ui.controls.Button
import org.openforis.collectone.ui.controls.IconButton
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.web_clear_search
import org.openforis.collectone.web.resources.web_create_survey
import org.openforis.collectone.web.resources.web_no_surveys_match_search
import org.openforis.collectone.web.resources.web_no_surveys_yet
import org.openforis.collectone.web.resources.web_search_surveys
import org.openforis.collectone.web.resources.web_search_surveys_placeholder
import org.openforis.collectone.web.ui.common.WizardOverviewHeroGraphic
import org.openforis.collectone.web.ui.common.people.OrganizationAvatar
import org.openforis.collectone.web.ui.surveyoutcome.SurveyOutcomeDialog

private const val SURVEY_CARDS_PER_ROW = 3

/**
 * Width of the page content: exactly [SURVEY_CARDS_PER_ROW] cards across. The content keeps this
 * width however many surveys are listed, so the page doesn't change width between an empty list, a
 * few surveys, and full rows.
 */
private val PageContentWidth =
  SurveyCardWidth * SURVEY_CARDS_PER_ROW + SurveyCardSpacing * (SURVEY_CARDS_PER_ROW - 1)

/**
 * Landing page of the Collect One web app: every survey the signed-in user can open, grouped by
 * organization, with search and filter chips (`All`, `My surveys`, one per organization). Selecting
 * a card opens the survey in the dashboard; the "Create survey" action card opens a new survey in
 * the Survey editor.
 *
 * The page shows the survey cards grouped by organization from [uiState], with search and filter
 * chips and the "Create survey" dialog. Each organization section (where the user is a member) and
 * the Personal surveys section ends with a "Create survey" card that pre-selects that organization
 * (or personal) in the wizard; when no survey is listed, a "Create survey" button sits under the
 * empty-list message.
 *
 * Closed surveys whose outcome question is due again ([SurveyOutcomePromptUiState.dueSurveyIds])
 * show a "Was this data used?" badge that opens the "What happened with this data?" card.
 *
 * @param header the page header.
 */
@Composable
fun WebSurveysPage(
  uiState: DashboardSurveysUiState,
  onOpenSurvey: (surveyId: String) -> Unit,
  onCreateSurvey: (CreateSurveyRequest) -> Unit,
  header: @Composable () -> Unit,
  onOpenCreateSurveyWizard: ((organizationId: String?, personal: Boolean) -> Unit)? = null,
  outcomePrompt: SurveyOutcomePromptUiState = SurveyOutcomePromptUiState(),
  outcomeActions: SurveyOutcomePromptActions? = null,
  isLoading: Boolean = false,
) {
  var filter by remember { mutableStateOf<SurveyListFilter>(SurveyListFilter.All) }
  var query by remember { mutableStateOf("") }
  var isCreating by remember { mutableStateOf(false) }
  var creatingOrganization by remember { mutableStateOf<Organization?>(null) }

  val userEmail = uiState.signedInUserEmail
  val organizations = uiState.organizations
  val chips = SurveyListFilter.chipsFor(organizations, userEmail)
  val visible = WebSurveysList.filter(uiState.surveys, organizations, userEmail, filter, query)
  val sections = WebSurveysList.sections(visible, organizations)
  val openCreateSurvey: (organization: Organization?, personal: Boolean) -> Unit =
    { organization, personal ->
      if (onOpenCreateSurveyWizard != null) {
        onOpenCreateSurveyWizard(organization?.id, personal)
      } else {
        creatingOrganization = organization
        isCreating = true
      }
    }

  Surface(
    modifier = Modifier.fillMaxSize(),
    color = MaterialTheme.colorScheme.surfaceContainer,
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      header()
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      Box(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(
          modifier =
            Modifier.align(Alignment.TopCenter)
              .padding(horizontal = 32.dp, vertical = 24.dp)
              .widthIn(max = PageContentWidth)
              .fillMaxWidth()
              .semantics { isTraversalGroup = true },
          verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
          SurveysToolbar(
            query = query,
            onQueryChange = { query = it },
            chips = chips,
            selected = filter,
            onSelect = { filter = it },
          )

          SurveysSectionsContent(
            sections = sections,
            filter = filter,
            isLoading = isLoading,
            hasQuery = query.isNotBlank(),
            uiState = uiState,
            onOpenSurvey = onOpenSurvey,
            outcomePrompt = outcomePrompt,
            outcomeActions = outcomeActions,
            onCreateSurvey = openCreateSurvey,
          )
        }
      }
    }
  }

  if (isCreating) {
    CreateSurveyDialog(
      organizations = uiState.signedInUserOrganizations,
      surveyLibrary = uiState::surveyLibrary,
      onCreate = { request ->
        isCreating = false
        creatingOrganization = null
        onCreateSurvey(request)
      },
      onDismiss = {
        isCreating = false
        creatingOrganization = null
      },
      organization = creatingOrganization,
    )
  }

  val card = outcomePrompt.card
  if (card != null && outcomeActions != null) SurveyOutcomeDialog(card, outcomeActions)
}

@Composable
private fun SurveysSectionsContent(
  sections: List<SurveyListSection>,
  filter: SurveyListFilter,
  isLoading: Boolean,
  hasQuery: Boolean,
  uiState: DashboardSurveysUiState,
  onOpenSurvey: (surveyId: String) -> Unit,
  outcomePrompt: SurveyOutcomePromptUiState,
  outcomeActions: SurveyOutcomePromptActions?,
  onCreateSurvey: (organization: Organization?, personal: Boolean) -> Unit,
) {
  if (sections.isEmpty()) {
    if (isLoading) {
      Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
        contentAlignment = Alignment.Center,
      ) {
        CircularProgressIndicator()
      }
    } else {
      val filteredOrg = (filter as? SurveyListFilter.InOrganization)?.organization
      EmptySurveysMessage(
        hasQuery = hasQuery,
        onCreateSurvey = { onCreateSurvey(filteredOrg, false) },
      )
    }
    return
  }

  sections.forEachIndexed { index, section ->
    val canCreateInSection =
      section.organization == null || section.organization.isMember(uiState.signedInUserEmail)
    SurveySection(
      section = section,
      userEmail = uiState.signedInUserEmail,
      organizations = uiState.organizations,
      activeSurveyId = uiState.activeSurveyId,
      onOpenSurvey = onOpenSurvey,
      outcomePromptSurveyIds =
        if (outcomeActions != null) outcomePrompt.dueSurveyIds else emptySet(),
      onOutcomePromptClick = { surveyId -> outcomeActions?.openOutcomeCard(surveyId) },
      traversalIndex = (index + 1).toFloat(),
      onCreateSurvey =
        if (canCreateInSection) {
          { onCreateSurvey(section.organization, section.organization == null) }
        } else {
          null
        },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SurveysToolbar(
  query: String,
  onQueryChange: (String) -> Unit,
  chips: List<SurveyListFilter>,
  selected: SurveyListFilter,
  onSelect: (SurveyListFilter) -> Unit,
) {
  Column(
    modifier =
      Modifier.semantics {
        isTraversalGroup = true
        traversalIndex = 0f
      },
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    val searchSurveysLabel = stringResource(Res.string.web_search_surveys)
    OutlinedTextField(
      value = query,
      onValueChange = onQueryChange,
      placeholder = { Text(stringResource(Res.string.web_search_surveys_placeholder)) },
      leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
      trailingIcon =
        query
          .takeIf { it.isNotEmpty() }
          ?.let {
            {
              IconButton(onClick = { onQueryChange("") }) {
                Icon(
                  Icons.Outlined.Close,
                  contentDescription = stringResource(Res.string.web_clear_search),
                )
              }
            }
          },
      singleLine = true,
      shape = MaterialTheme.shapes.extraLarge,
      colors =
        OutlinedTextFieldDefaults.colors(
          focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
          unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
          focusedBorderColor = MaterialTheme.colorScheme.primary,
          unfocusedBorderColor = Color.Transparent,
        ),
      modifier =
        Modifier.widthIn(max = 560.dp).fillMaxWidth().semantics {
          contentDescription = searchSurveysLabel
          traversalIndex = 0f
        },
    )
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        chips.forEachIndexed { index, chip ->
          val chipLabel = chip.label
          FlatFilterChip(
            selected = chip == selected,
            onClick = { onSelect(chip) },
            label = chipLabel,
            containerColor = Color.Transparent,
            modifier =
              Modifier.semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = chipLabel
                traversalIndex = (index + 1).toFloat()
              },
            leadingIcon =
              (chip as? SurveyListFilter.InOrganization)?.let { org ->
                {
                  OrganizationAvatar(
                    name = org.organization.name,
                    logoUrl = org.organization.logoUrl,
                    size = 18.dp,
                  )
                }
              },
          )
        }
      }
    }
  }
}

@Composable
private fun EmptySurveysMessage(
  hasQuery: Boolean,
  onCreateSurvey: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    WizardOverviewHeroGraphic(modifier = Modifier.widthIn(max = 460.dp))
    Text(
      text =
        stringResource(
          if (hasQuery) Res.string.web_no_surveys_match_search else Res.string.web_no_surveys_yet
        ),
      style = MaterialTheme.typography.bodyLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    Button(onClick = onCreateSurvey) {
      Icon(
        imageVector = Icons.Outlined.Add,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(8.dp))
      Text(stringResource(Res.string.web_create_survey))
    }
  }
}
