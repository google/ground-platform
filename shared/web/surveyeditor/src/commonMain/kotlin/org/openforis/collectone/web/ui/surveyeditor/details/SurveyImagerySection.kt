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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.ImagerySource
import org.openforis.collectone.app.ui.map.CompactImageryRow
import org.openforis.collectone.core.forms.ui.BadgeTone
import org.openforis.collectone.core.forms.ui.controls.Switch
import org.openforis.collectone.core.forms.ui.controls.toggleable
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.wizard_imagery_added_by
import org.openforis.collectone.web.resources.wizard_imagery_built_in
import org.openforis.collectone.web.resources.wizard_imagery_default_only
import org.openforis.collectone.web.resources.wizard_imagery_offline_available
import org.openforis.collectone.web.resources.wizard_imagery_online_only
import org.openforis.collectone.web.resources.wizard_imagery_source_all_users
import org.openforis.collectone.web.resources.wizard_imagery_supporting_field
import org.openforis.collectone.web.resources.wizard_imagery_title
import org.openforis.collectone.web.resources.wizard_purpose_source_organization
import org.openforis.collectone.web.ui.common.SectionLabel
import org.openforis.collectone.web.ui.surveyeditor.SurveyDetailsActions
import org.openforis.collectone.web.ui.surveyeditor.SurveyDetailsUiState

/**
 * Compact selector of platform (`"All users"`) and organization imagery sources enabled for a
 * survey (`SurveyDef.map_config.imagery_source_ids`). Shared by the Survey editor's Details pane
 * and the Create survey wizard's Survey area step.
 */
@Composable
fun SurveyImageryOptionList(
  allUsersImagerySources: List<ImagerySource>,
  organizationImagerySources: List<ImagerySource>,
  organizationName: String?,
  selectedSourceIds: List<String>,
  onToggle: (String) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val allSources =
    remember(allUsersImagerySources, organizationImagerySources) {
      allUsersImagerySources + organizationImagerySources
    }
  if (allSources.isEmpty()) {
    Text(
      text = stringResource(Res.string.wizard_imagery_default_only),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = modifier,
    )
    return
  }

  val organizationBadge =
    organizationName ?: stringResource(Res.string.wizard_purpose_source_organization)
  val allUsersBadge = stringResource(Res.string.wizard_imagery_source_all_users)
  val builtIn = stringResource(Res.string.wizard_imagery_built_in)
  val addedByOrganization = stringResource(Res.string.wizard_imagery_added_by, organizationBadge)
  val offlineAvailable = stringResource(Res.string.wizard_imagery_offline_available)
  val onlineOnly = stringResource(Res.string.wizard_imagery_online_only)
  val orgSourceIds =
    remember(organizationImagerySources) { organizationImagerySources.map { it.id }.toSet() }
  val selectedSet = remember(selectedSourceIds) { selectedSourceIds.toSet() }

  Column(
    modifier =
      modifier.fillMaxWidth().semantics {
        collectionInfo = CollectionInfo(rowCount = allSources.size, columnCount = 1)
      },
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    allSources.forEachIndexed { index, source ->
      val isOrgSource = source.id in orgSourceIds
      val addedBy = if (isOrgSource) addedByOrganization else builtIn
      val offlineNote = if (source.allowOfflineDownload) offlineAvailable else onlineOnly
      val isChecked = source.id in selectedSet
      key(source.id) {
        Box(
          modifier =
            Modifier.fillMaxWidth().semantics {
              collectionItemInfo =
                CollectionItemInfo(rowIndex = index, rowSpan = 1, columnIndex = 0, columnSpan = 1)
            }
        ) {
          CompactImageryRow(
            title = source.name,
            supportingText = "$addedBy · $offlineNote",
            modifier =
              Modifier.toggleable(
                value = isChecked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = { onToggle(source.id) },
              ),
            badge = if (isOrgSource) organizationBadge else allUsersBadge,
            badgeTone = if (isOrgSource) BadgeTone.TERTIARY else BadgeTone.NEUTRAL,
            contentPadding = PaddingValues(vertical = 4.dp),
          ) {
            // The row handles the click, so the switch has no touch target of its own to pad the
            // row.
            Switch(checked = isChecked, onCheckedChange = null, enabled = enabled)
          }
        }
      }
    }
  }
}

/** Basemap & reference imagery section on the Survey editor's Details pane. */
@Composable
internal fun SurveyImagerySection(
  uiState: SurveyDetailsUiState,
  actions: SurveyDetailsActions,
) {
  Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    SectionLabel(stringResource(Res.string.wizard_imagery_title))
    Text(
      text = stringResource(Res.string.wizard_imagery_supporting_field),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    SurveyImageryOptionList(
      allUsersImagerySources = uiState.allUsersImagerySources,
      organizationImagerySources = uiState.organizationImagerySources,
      organizationName = uiState.organization?.name,
      selectedSourceIds = uiState.details.imagerySourceIds,
      onToggle = actions::toggleImagerySource,
      enabled = !uiState.isReadOnly,
    )
  }
}
