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
package org.openforis.collectone.web.ui.header

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.ui.controls.DropdownMenuItem
import org.openforis.collectone.core.forms.ui.controls.IconButton
import org.openforis.collectone.core.forms.ui.controls.clickable
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_more_options
import org.openforis.collectone.web.resources.web_all_surveys_menu_item
import org.openforis.collectone.web.resources.web_download_survey_kml
import org.openforis.collectone.web.resources.web_manage_survey
import org.openforis.collectone.web.resources.web_recent_surveys
import org.openforis.collectone.web.resources.web_switch_survey
import org.openforis.collectone.web.ui.common.WebHeaderContext
import org.openforis.collectone.web.ui.common.WebHeaderSupportingText
import org.openforis.collectone.web.ui.surveyeditor.details.SurveyStatusBadge

/**
 * Top navigation and context toolbar for the Collect One Web dashboard: the shared [WebAppHeader]
 * showing the active survey (a [WebSurveySwitcher] dropdown) with its organization, location, and
 * status ([SurveyStatusBadge], read-only), and an overflow menu with "Manage survey" and "Download
 * survey KML" actions. The survey's status is changed in the Survey editor that "Manage survey"
 * opens.
 */
@Composable
internal fun WebTopToolbar(
  header: WebAppHeaderUiState,
  headerActions: WebAppHeaderActions,
  survey: WebSurveyToolbarUiState,
  onOpenSurvey: (surveyId: String) -> Unit,
  onOpenSurveyEditor: () -> Unit,
  onSignOut: () -> Unit,
  modifier: Modifier = Modifier,
  onDownloadSurveyKml: (() -> Unit)? = null,
) {
  val hasOverflowActions = survey.canManageSurvey || onDownloadSurveyKml != null
  WebAppHeader(
    uiState = header,
    headerActions = headerActions,
    onSignOut = onSignOut,
    modifier = modifier,
    context = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        WebSurveySwitcher(
          survey = survey,
          onOpenSurvey = onOpenSurvey,
          onOpenAllSurveys = headerActions::openSurveys,
        ) {
          survey.organizationName?.let { organizationName ->
            WebHeaderSupportingText(organizationName, color = MaterialTheme.colorScheme.primary)
            WebHeaderSupportingText("·")
          }
          Icon(
            imageVector = Icons.Outlined.LocationOn,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(12.dp),
          )
          WebHeaderSupportingText(survey.activeSurvey.location)
        }
        // Status only: publishing, closing, and archiving live in the Survey editor.
        SurveyStatusBadge(lifecycleState = survey.activeSurvey.state)
      }
    },
    actions =
      if (hasOverflowActions) {
        {
          WebTopToolbarOverflowMenu(
            canManageSurvey = survey.canManageSurvey,
            onOpenSurveyEditor = onOpenSurveyEditor,
            onDownloadSurveyKml = onDownloadSurveyKml,
          )
        }
      } else {
        null
      },
  )
}

@Composable
private fun WebTopToolbarOverflowMenu(
  canManageSurvey: Boolean,
  onOpenSurveyEditor: () -> Unit,
  onDownloadSurveyKml: (() -> Unit)?,
) {
  var expanded by remember { mutableStateOf(false) }
  Box {
    IconButton(onClick = { expanded = true }) {
      Icon(
        imageVector = Icons.Outlined.MoreVert,
        contentDescription = stringResource(Res.string.formeditor_more_options),
      )
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      if (canManageSurvey) {
        DropdownMenuItem(
          text = { Text(stringResource(Res.string.web_manage_survey)) },
          leadingIcon = {
            Icon(
              imageVector = Icons.Outlined.Edit,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          },
          onClick = {
            expanded = false
            onOpenSurveyEditor()
          },
        )
      }
      if (onDownloadSurveyKml != null) {
        DropdownMenuItem(
          text = { Text(stringResource(Res.string.web_download_survey_kml)) },
          leadingIcon = {
            Icon(
              imageVector = Icons.Outlined.Download,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          },
          onClick = {
            expanded = false
            onDownloadSurveyKml()
          },
        )
      }
    }
  }
}

/**
 * Header context for survey pages: the active survey's title with a dropdown arrow. Clicking it
 * lists the [WebSurveyToolbarUiState.recentSurveys] to switch to ([onOpenSurvey]) and a link to the
 * full surveys page ([onOpenAllSurveys]).
 */
@Composable
internal fun WebSurveySwitcher(
  survey: WebSurveyToolbarUiState,
  onOpenSurvey: (surveyId: String) -> Unit,
  onOpenAllSurveys: () -> Unit,
  supporting: @Composable RowScope.() -> Unit = {},
) {
  var isOpen by remember { mutableStateOf(false) }
  Box {
    Row(
      modifier =
        Modifier.clip(MaterialTheme.shapes.small)
          .clickable { isOpen = !isOpen }
          .padding(horizontal = 6.dp, vertical = 1.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      WebHeaderContext(title = survey.activeSurvey.title, supporting = supporting)
      Icon(
        imageVector = Icons.Outlined.ArrowDropDown,
        contentDescription = stringResource(Res.string.web_switch_survey),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    DropdownMenu(
      expanded = isOpen,
      onDismissRequest = { isOpen = false },
      modifier = Modifier.width(360.dp),
    ) {
      Text(
        text = stringResource(Res.string.web_recent_surveys),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
      )
      survey.recentSurveys.forEach { recentSurvey ->
        val isActive = recentSurvey.id == survey.activeSurveyId
        DropdownMenuItem(
          text = {
            Text(
              text = recentSurvey.title,
              fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          },
          leadingIcon = {
            Icon(
              imageVector = if (isActive) Icons.Outlined.Check else Icons.Outlined.Map,
              contentDescription = null,
              tint =
                if (isActive) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          },
          onClick = {
            isOpen = false
            if (!isActive) onOpenSurvey(recentSurvey.id)
          },
        )
      }
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      DropdownMenuItem(
        text = { Text(stringResource(Res.string.web_all_surveys_menu_item)) },
        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.List, contentDescription = null) },
        onClick = {
          isOpen = false
          onOpenAllSurveys()
        },
      )
    }
  }
}
