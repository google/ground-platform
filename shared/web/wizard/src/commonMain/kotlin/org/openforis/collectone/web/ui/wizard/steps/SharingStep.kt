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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.ui.BadgeTone
import org.openforis.collectone.ui.TonalBadge
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.wizard_draft_badge
import org.openforis.collectone.web.resources.wizard_draft_mode_body
import org.openforis.collectone.web.resources.wizard_draft_mode_title
import org.openforis.collectone.web.resources.wizard_sharing_subtitle
import org.openforis.collectone.web.resources.wizard_step_sharing
import org.openforis.collectone.web.ui.common.ValidationErrorBanner
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorActions
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorUiState
import org.openforis.collectone.web.ui.surveyeditor.care.CareCardPosition
import org.openforis.collectone.web.ui.surveyeditor.sharing.SharingContent
import org.openforis.collectone.web.ui.text.resolve
import org.openforis.collectone.web.ui.wizard.CreateSurveyWizardActions
import org.openforis.collectone.web.ui.wizard.CreateSurveyWizardUiState

// ---------------------------------------------------------------------------------------------
// Step 6: Sharing
// ---------------------------------------------------------------------------------------------

@Composable
internal fun SharingStepContent(
  uiState: CreateSurveyWizardUiState,
  actions: CreateSurveyWizardActions,
  editorUiState: SurveyEditorUiState,
  editorActions: SurveyEditorActions,
  careCardPosition: CareCardPosition,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(
      text = stringResource(Res.string.wizard_step_sharing),
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.Bold,
    )
    Text(
      text = stringResource(Res.string.wizard_sharing_subtitle),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }

  uiState.progress.importErrorMessage?.let { errorMsg ->
    ValidationErrorBanner(message = errorMsg.resolve())
  }

  DraftModeNoticeBanner()

  // CARE Principles & FAO Indigenous / Community Data Sovereignty Card
  WizardCareCard(
    uiState = uiState,
    actions = actions,
    editorUiState = editorUiState,
    position = careCardPosition,
  )

  // Standard Collect One SharingContent (without PaneScaffold's nested verticalScroll)
  SharingContent(
    uiState = editorUiState,
    actions = editorActions,
    modifier = Modifier.fillMaxWidth(),
  )
}

@Composable
private fun DraftModeNoticeBanner() {
  // Draft Mode & How to Publish Notice
  Surface(
    color = MaterialTheme.colorScheme.tertiaryContainer,
    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    shape = MaterialTheme.shapes.medium,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(22.dp))
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = stringResource(Res.string.wizard_draft_mode_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          TonalBadge(
            text = stringResource(Res.string.wizard_draft_badge),
            tone = BadgeTone.WARNING,
          )
        }
        Text(
          text = stringResource(Res.string.wizard_draft_mode_body),
          style = MaterialTheme.typography.bodySmall,
        )
      }
    }
  }
}
