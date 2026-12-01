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
package org.openforis.collectone.v2.web.ui.surveyeditor.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.surveyeditor_details_dismiss
import org.openforis.collectone.v2.web.resources.surveyeditor_details_organization
import org.openforis.collectone.v2.web.resources.surveyeditor_details_organization_hint
import org.openforis.collectone.v2.web.resources.surveyeditor_details_organization_missing
import org.openforis.collectone.v2.web.resources.surveyeditor_details_organization_none
import org.openforis.collectone.v2.web.resources.surveyeditor_details_organization_unknown
import org.openforis.collectone.v2.web.ui.common.DropdownSelector
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyDetailsActions
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyDetailsUiState
import org.openforis.collectone.v2.web.ui.text.resolve

/**
 * Sentinel for the "None (personal survey)" entry of the organization dropdown; its label comes
 * from resources.
 */
private val NoOrganization = Organization(id = "", name = "")

/**
 * Lets the owner move the survey into one of the organizations they belong to, or keep it personal.
 * An organization the survey already belongs to stays selectable even if the signed-in user isn't a
 * member, so opening the editor never silently changes it.
 */
@Composable
internal fun OrganizationSection(uiState: SurveyDetailsUiState, actions: SurveyDetailsActions) {
  val selectedId = uiState.details.organizationId
  val current = uiState.organization(selectedId)
  val options =
    remember(uiState.signedInUserOrganizations, current) {
      buildList {
        add(NoOrganization)
        addAll(uiState.signedInUserOrganizations)
        if (current != null && none { it.id == current.id }) add(current)
      }
    }
  val noOrganizationLabel = stringResource(Res.string.surveyeditor_details_organization_none)
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(
      stringResource(Res.string.surveyeditor_details_organization),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
    )
    Text(
      stringResource(Res.string.surveyeditor_details_organization_hint),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Box(modifier = Modifier.widthIn(max = 380.dp)) {
      DropdownSelector(
        label = stringResource(Res.string.surveyeditor_details_organization),
        selectedText =
          current?.name
            ?: selectedId?.let {
              stringResource(Res.string.surveyeditor_details_organization_unknown, it)
            }
            ?: noOrganizationLabel,
        options = options,
        optionText = { if (it === NoOrganization) noOrganizationLabel else it.name },
        enabled = !uiState.isReadOnly,
        onSelect = { actions.setOrganization(it.id.ifBlank { null }) },
      )
    }
    if (selectedId != null && current == null) {
      Text(
        stringResource(Res.string.surveyeditor_details_organization_missing),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
      )
    }
    uiState.organizationNotice?.let { notice ->
      Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.medium,
      ) {
        Row(
          modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(18.dp))
          Text(
            notice.resolve(),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
          )
          IconButton(onClick = actions::dismissOrganizationNotice) {
            Icon(
              Icons.Outlined.Close,
              contentDescription = stringResource(Res.string.surveyeditor_details_dismiss),
            )
          }
        }
      }
    }
  }
}
