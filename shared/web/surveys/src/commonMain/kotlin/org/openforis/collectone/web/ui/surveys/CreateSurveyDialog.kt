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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.ui.controls.Button
import org.openforis.collectone.ui.controls.TextButton
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.web_cancel
import org.openforis.collectone.web.resources.web_create
import org.openforis.collectone.web.resources.web_create_survey
import org.openforis.collectone.web.resources.web_create_survey_in_organization
import org.openforis.collectone.web.resources.web_no_organization_personal
import org.openforis.collectone.web.resources.web_organization
import org.openforis.collectone.web.resources.web_organization_survey_access_hint
import org.openforis.collectone.web.resources.web_personal_survey_access_hint
import org.openforis.collectone.web.resources.web_survey_title_label
import org.openforis.collectone.web.ui.common.DropdownSelector

/**
 * Creates a blank survey with a title and optional organization.
 *
 * [organization] fixes the organization (when creating from its page); otherwise the user picks one
 * of [organizations] or a personal survey.
 */
@Composable
fun CreateSurveyDialog(
  organizations: List<Organization>,
  onCreate: (CreateSurveyRequest) -> Unit,
  onDismiss: () -> Unit,
  organization: Organization? = null,
) {
  var title by remember { mutableStateOf("") }
  var selectedOrganization by remember { mutableStateOf(organization) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        organization?.let {
          stringResource(Res.string.web_create_survey_in_organization, it.name)
        } ?: stringResource(Res.string.web_create_survey)
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text(stringResource(Res.string.web_survey_title_label)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (organization == null) {
          val options: List<Organization?> = listOf(null) + organizations
          val personalSurveyOption = stringResource(Res.string.web_no_organization_personal)
          DropdownSelector(
            label = stringResource(Res.string.web_organization),
            selectedText = selectedOrganization?.name ?: personalSurveyOption,
            options = options,
            optionText = { it?.name ?: personalSurveyOption },
            onSelect = { selectedOrganization = it },
            modifier = Modifier.fillMaxWidth(),
          )
        }
        val selectedOrg = selectedOrganization
        Text(
          text =
            if (selectedOrg == null) {
              stringResource(Res.string.web_personal_survey_access_hint)
            } else {
              stringResource(Res.string.web_organization_survey_access_hint, selectedOrg.name)
            },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onCreate(CreateSurveyRequest(title = title, organizationId = selectedOrganization?.id))
        },
        enabled = title.isNotBlank(),
      ) {
        Text(stringResource(Res.string.web_create))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(Res.string.web_cancel)) }
    },
  )
}
