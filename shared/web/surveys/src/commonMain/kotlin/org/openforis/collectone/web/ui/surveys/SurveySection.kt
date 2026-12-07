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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.OrganizationRole
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.web_organization_role_member
import org.openforis.collectone.web.resources.web_organization_role_you_manage
import org.openforis.collectone.web.ui.common.people.OrganizationAvatar

internal val SurveyCardSpacing = 16.dp

/** Reads the "Create survey" card after the section heading (0) and before its surveys (1...). */
private const val CREATE_SURVEY_CARD_TRAVERSAL_INDEX = 0.5f

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SurveySection(
  section: SurveyListSection,
  userEmail: String,
  organizations: List<Organization>,
  activeSurveyId: String,
  onOpenSurvey: (String) -> Unit,
  outcomePromptSurveyIds: Set<String>,
  onOutcomePromptClick: (String) -> Unit,
  traversalIndex: Float = 0f,
  /**
   * Starts a new survey from a placeholder card ahead of the section's surveys; `null` hides it.
   */
  onCreateSurvey: (() -> Unit)? = null,
) {
  Column(
    modifier =
      Modifier.semantics {
        isTraversalGroup = true
        this.traversalIndex = traversalIndex
      },
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    SectionHeading(section = section, userEmail = userEmail)
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(SurveyCardSpacing),
      verticalArrangement = Arrangement.spacedBy(SurveyCardSpacing),
    ) {
      if (onCreateSurvey != null) {
        CreateSurveyCard(
          onClick = onCreateSurvey,
          modifier = Modifier.fillMaxRowHeight(),
          traversalIndex = CREATE_SURVEY_CARD_TRAVERSAL_INDEX,
        )
      }
      section.surveys.forEachIndexed { index, survey ->
        WebSurveyCard(
          survey = survey,
          access = WebSurveysList.accessLabel(survey, organizations, userEmail),
          isActive = survey.id == activeSurveyId,
          onClick = { onOpenSurvey(survey.id) },
          modifier = Modifier.fillMaxRowHeight(),
          showOutcomePrompt = survey.id in outcomePromptSurveyIds,
          onOutcomePromptClick = { onOutcomePromptClick(survey.id) },
          traversalIndex = (index + 1).toFloat(),
        )
      }
    }
  }
}

@Composable
private fun SectionHeading(section: SurveyListSection, userEmail: String) {
  val organization = section.organization
  Row(
    modifier =
      Modifier.semantics(mergeDescendants = true) {
        heading()
        traversalIndex = 0f
      },
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (organization != null) {
      OrganizationAvatar(name = organization.name, logoUrl = organization.logoUrl, size = 28.dp)
    } else {
      Icon(
        imageVector = Icons.Outlined.Groups,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(28.dp),
      )
    }
    Text(
      text = section.title,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
    )
    organization?.roleOf(userEmail)?.let { role ->
      Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
      ) {
        Text(
          text =
            stringResource(
              if (role == OrganizationRole.MANAGER) Res.string.web_organization_role_you_manage
              else Res.string.web_organization_role_member
            ),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSecondaryContainer,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          softWrap = false,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
      }
    }
    Text(
      text = "${section.surveys.size}",
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
