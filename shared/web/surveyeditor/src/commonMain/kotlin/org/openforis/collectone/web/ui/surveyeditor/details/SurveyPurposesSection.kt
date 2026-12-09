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
package org.openforis.collectone.web.ui.surveyeditor.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.library.LibraryPrograms
import org.openforis.collectone.ui.controls.InputChip
import org.openforis.collectone.web.domain.model.editor.SurveyWizardRules
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_details_purpose_hint
import org.openforis.collectone.web.resources.surveyeditor_details_purpose_none
import org.openforis.collectone.web.resources.surveyeditor_details_purpose_unavailable
import org.openforis.collectone.web.resources.surveyeditor_details_remove_item
import org.openforis.collectone.web.resources.surveyeditor_nav_purposes
import org.openforis.collectone.web.ui.common.PaneScaffold
import org.openforis.collectone.web.ui.common.purpose.ProgramPickerSection
import org.openforis.collectone.web.ui.common.purpose.PurposePackGrid
import org.openforis.collectone.web.ui.surveyeditor.PurposeActions
import org.openforis.collectone.web.ui.surveyeditor.SurveyDetailsUiState

/**
 * The survey's purposes, templates, and reporting frameworks (`SurveyDef.purpose_ids` /
 * `program_ids`), chosen at creation and editable here with the same cards and chips. Changing them
 * doesn't add or remove Forms.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SurveyPurposesPane(uiState: SurveyDetailsUiState, actions: PurposeActions) {
  val context = uiState.library
  val packs = context.library.pickablePurposePacks
  val details = uiState.details
  val unavailable =
    details.purposeIds.filter { id ->
      id != SurveyWizardRules.OTHER_PURPOSE_ID && packs.none { it.id == id }
    }
  val offeredPrograms =
    LibraryPrograms.offeredFor(packs.filter { it.id in details.purposeIds }, details.programIds)
  PaneScaffold(
    title = stringResource(Res.string.surveyeditor_nav_purposes),
    subtitle = stringResource(Res.string.surveyeditor_details_purpose_hint),
  ) {
    Column(
      modifier = Modifier.widthIn(max = 760.dp),
      verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
      if (packs.isEmpty()) {
        Text(
          stringResource(Res.string.surveyeditor_details_purpose_none),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        PurposePackGrid(
          packs = packs,
          library = context.library,
          organizationName = context.organizationName,
          language = context.language,
          selectedIds = details.purposeIds,
          onToggle = actions::togglePurpose,
          otherPurposeText = details.otherPurpose,
          onOtherPurposeTextChange = actions::updateOtherPurpose,
          enabled = !uiState.isReadOnly,
        )
      }
      if (unavailable.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            stringResource(Res.string.surveyeditor_details_purpose_unavailable),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            unavailable.forEach { id ->
              InputChip(
                selected = false,
                onClick = { actions.togglePurpose(id) },
                enabled = !uiState.isReadOnly,
                label = { Text(id) },
                trailingIcon =
                  if (uiState.isReadOnly) null
                  else {
                    {
                      Icon(
                        Icons.Outlined.Close,
                        contentDescription =
                          stringResource(Res.string.surveyeditor_details_remove_item, id),
                        modifier = Modifier.size(18.dp),
                      )
                    }
                  },
              )
            }
          }
        }
      }
      ProgramPickerSection(
        programIds = offeredPrograms,
        selectedIds = details.programIds,
        onToggle = actions::toggleProgram,
        enabled = !uiState.isReadOnly,
      )
    }
  }
}
