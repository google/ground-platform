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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.org_create_survey
import org.openforis.collectone.v2.web.resources.org_surveys_empty
import org.openforis.collectone.v2.web.resources.org_surveys_empty_member
import org.openforis.collectone.v2.web.ui.common.WizardOverviewHeroGraphic
import org.openforis.collectone.v2.web.ui.surveys.WebSurveyCard
import org.openforis.collectone.v2.web.ui.surveys.WebSurveysList

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SurveysPane(
  uiState: OrganizationUiState,
  organization: Organization,
  isMember: Boolean,
  onOpenSurvey: (String) -> Unit,
  onCreateSurvey: () -> Unit,
  isLoading: Boolean = false,
) {
  val surveys = uiState.surveysInOrganization(organization.id)
  if (surveys.isEmpty()) {
    if (isLoading) {
      Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
      }
      return
    }
    Column(
      modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      WizardOverviewHeroGraphic(modifier = Modifier.widthIn(max = 460.dp))
      Text(
        if (isMember) stringResource(Res.string.org_surveys_empty_member, organization.name)
        else stringResource(Res.string.org_surveys_empty),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (isMember) {
        Button(onClick = onCreateSurvey) {
          Icon(
            imageVector = Icons.Outlined.Add,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(stringResource(Res.string.org_create_survey))
        }
      }
    }
    return
  }
  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    surveys.forEach { survey ->
      WebSurveyCard(
        survey = survey,
        access =
          WebSurveysList.accessLabel(survey, uiState.organizations, uiState.signedInUserEmail),
        isActive = survey.id == uiState.activeSurveyId,
        onClick = { onOpenSurvey(survey.id) },
        modifier = Modifier.fillMaxRowHeight(),
        outlined = true,
      )
    }
  }
}

// ---------------------------------------------------------------------------------------------
// Members
// ---------------------------------------------------------------------------------------------
