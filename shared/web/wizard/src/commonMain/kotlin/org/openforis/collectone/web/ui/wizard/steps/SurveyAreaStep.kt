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
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.ui.controls.ElevatedCard
import org.openforis.collectone.web.domain.model.editor.SurveyCollectionMode
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.wizard_imagery_supporting_field
import org.openforis.collectone.web.resources.wizard_imagery_supporting_visual
import org.openforis.collectone.web.resources.wizard_imagery_title
import org.openforis.collectone.web.resources.wizard_step_survey_area
import org.openforis.collectone.web.resources.wizard_survey_area_subtitle_field
import org.openforis.collectone.web.resources.wizard_survey_area_subtitle_visual
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorActions
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorUiState
import org.openforis.collectone.web.ui.surveyeditor.area.SurveyAreaSection
import org.openforis.collectone.web.ui.surveyeditor.details.SurveyImageryOptionList
import org.openforis.collectone.web.ui.wizard.CreateSurveyWizardUiState

// ---------------------------------------------------------------------------------------------
// Step 3: Survey area
// ---------------------------------------------------------------------------------------------

@Composable
internal fun SurveyAreaStepContent(
  uiState: CreateSurveyWizardUiState,
  editorUiState: SurveyEditorUiState,
  editorActions: SurveyEditorActions,
  scrollState: ScrollState,
) {
  var surveyAreaCardY by remember { mutableStateOf(0) }

  LaunchedEffect(uiState.progress.validationAttemptCount) {
    if (uiState.progress.validationAttemptCount > 0 && uiState.area.isSurveyAreaInvalid) {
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
          if (uiState.purpose.collectionMode == SurveyCollectionMode.FIELD_SURVEY) {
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
          if (uiState.area.isSurveyAreaInvalid) {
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
        localPlaces = editorUiState.context.localPlaces,
        searchPlaces = editorActions::searchPlaces,
        isError = uiState.area.isSurveyAreaInvalid,
      )
    }
  }

  SurveyImagerySourcesCard(
    uiState = uiState,
    editorUiState = editorUiState,
    editorActions = editorActions,
  )
}

@Composable
private fun SurveyImagerySourcesCard(
  uiState: CreateSurveyWizardUiState,
  editorUiState: SurveyEditorUiState,
  editorActions: SurveyEditorActions,
) {
  val orgImagery =
    uiState.overview.selectedOrganization?.takeIf { !it.isAllUsers }?.imagerySources.orEmpty()
  val globalImagery =
    (editorUiState.context.organizations.firstOrNull { it.id == Organization.ALL_USERS_ID }
        ?: editorUiState.context.organizations.firstOrNull { it.isSynthetic })
      ?.imagerySources
      .orEmpty()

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
            if (uiState.purpose.collectionMode == SurveyCollectionMode.FIELD_SURVEY) {
              Res.string.wizard_imagery_supporting_field
            } else {
              Res.string.wizard_imagery_supporting_visual
            }
          ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      SurveyImageryOptionList(
        allUsersImagerySources = globalImagery,
        organizationImagerySources = orgImagery,
        organizationName = uiState.overview.selectedOrganization?.name,
        selectedSourceIds = editorUiState.details.imagerySourceIds,
        onToggle = editorActions::toggleImagerySource,
        enabled = !editorUiState.isReadOnly,
      )
    }
  }
}
