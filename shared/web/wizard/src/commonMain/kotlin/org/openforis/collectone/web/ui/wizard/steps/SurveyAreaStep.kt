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
package org.openforis.collectone.web.ui.wizard.steps

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.ui.map.ImageryOption
import org.openforis.collectone.app.ui.map.ImageryOptionList
import org.openforis.collectone.app.ui.map.SurveyMapImageryUiState
import org.openforis.collectone.core.forms.ui.BadgeTone
import org.openforis.collectone.core.forms.ui.controls.ElevatedCard
import org.openforis.collectone.web.domain.model.editor.SurveyCollectionMode
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.wizard_imagery_added_by
import org.openforis.collectone.web.resources.wizard_imagery_built_in
import org.openforis.collectone.web.resources.wizard_imagery_default_only
import org.openforis.collectone.web.resources.wizard_imagery_offline_available
import org.openforis.collectone.web.resources.wizard_imagery_online_only
import org.openforis.collectone.web.resources.wizard_imagery_source_all_users
import org.openforis.collectone.web.resources.wizard_imagery_supporting_field
import org.openforis.collectone.web.resources.wizard_imagery_supporting_visual
import org.openforis.collectone.web.resources.wizard_imagery_title
import org.openforis.collectone.web.resources.wizard_purpose_source_organization
import org.openforis.collectone.web.resources.wizard_step_survey_area
import org.openforis.collectone.web.resources.wizard_survey_area_subtitle_field
import org.openforis.collectone.web.resources.wizard_survey_area_subtitle_visual
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorActions
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorUiState
import org.openforis.collectone.web.ui.surveyeditor.area.SurveyAreaSection
import org.openforis.collectone.web.ui.wizard.CreateSurveyWizardUiState

// ---------------------------------------------------------------------------------------------
// Step 3: Survey area
// ---------------------------------------------------------------------------------------------

@Composable
internal fun SurveyAreaStepContent(
  uiState: CreateSurveyWizardUiState,
  editorUiState: SurveyEditorUiState,
  editorActions: SurveyEditorActions,
  mapImagery: SurveyMapImageryUiState,
  onToggleImagerySource: (String) -> Unit,
  scrollState: ScrollState,
) {
  var surveyAreaCardY by remember { mutableStateOf(0) }

  LaunchedEffect(uiState.validationAttemptCount) {
    if (uiState.validationAttemptCount > 0 && uiState.isSurveyAreaInvalid) {
      scrollState.animateScrollTo(surveyAreaCardY)
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(
      text = stringResource(Res.string.wizard_step_survey_area),
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.Bold,
    )
    Text(
      text =
        stringResource(
          if (uiState.collectionMode == SurveyCollectionMode.FIELD_SURVEY) {
            Res.string.wizard_survey_area_subtitle_field
          } else {
            Res.string.wizard_survey_area_subtitle_visual
          }
        ),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }

  ElevatedCard(
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier =
      Modifier.fillMaxWidth()
        .onGloballyPositioned { surveyAreaCardY = it.positionInParent().y.toInt() }
        .then(
          if (uiState.isSurveyAreaInvalid) {
            Modifier.border(
              1.5.dp,
              MaterialTheme.colorScheme.error,
              MaterialTheme.shapes.medium,
            )
          } else {
            Modifier
          }
        ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      SurveyAreaSection(
        uiState = editorUiState,
        actions = editorActions,
        localPlaces = editorUiState.localPlaces,
        searchPlaces = editorActions::searchPlaces,
        isError = uiState.isSurveyAreaInvalid,
      )
    }
  }

  val orgImagery = uiState.selectedOrganization?.imagerySources.orEmpty()
  val globalImagery = mapImagery.allUsersImagerySources
  val allSources = remember(globalImagery, orgImagery) { globalImagery + orgImagery }

  ElevatedCard(
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      WizardSectionTitle(stringResource(Res.string.wizard_imagery_title))
      Text(
        text =
          stringResource(
            if (uiState.collectionMode == SurveyCollectionMode.FIELD_SURVEY) {
              Res.string.wizard_imagery_supporting_field
            } else {
              Res.string.wizard_imagery_supporting_visual
            }
          ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (allSources.isEmpty()) {
        Text(
          text = stringResource(Res.string.wizard_imagery_default_only),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        val organizationBadge =
          uiState.selectedOrganization?.name
            ?: stringResource(Res.string.wizard_purpose_source_organization)
        val allUsersBadge = stringResource(Res.string.wizard_imagery_source_all_users)
        val builtIn = stringResource(Res.string.wizard_imagery_built_in)
        val addedByOrganization =
          stringResource(Res.string.wizard_imagery_added_by, organizationBadge)
        val offlineAvailable = stringResource(Res.string.wizard_imagery_offline_available)
        val onlineOnly = stringResource(Res.string.wizard_imagery_online_only)
        ImageryOptionList(
          options =
            allSources.map { source ->
              val isOrgSource = orgImagery.any { it.id == source.id }
              val addedBy = if (isOrgSource) addedByOrganization else builtIn
              val offlineNote = if (source.allowOfflineDownload) offlineAvailable else onlineOnly
              ImageryOption(
                key = source.id,
                title = source.name,
                supportingText = "$addedBy · $offlineNote",
                isChecked = mapImagery.isImagerySourceEnabled(source.id),
                badge = if (isOrgSource) organizationBadge else allUsersBadge,
                badgeTone = if (isOrgSource) BadgeTone.TERTIARY else BadgeTone.NEUTRAL,
              )
            },
          onToggle = onToggleImagerySource,
        )
      }
    }
  }
}
