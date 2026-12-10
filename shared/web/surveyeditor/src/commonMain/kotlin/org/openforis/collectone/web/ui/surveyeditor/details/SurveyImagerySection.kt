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

import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.ImagerySource
import org.openforis.collectone.app.ui.map.ImageryOption
import org.openforis.collectone.app.ui.map.ImageryOptionList
import org.openforis.collectone.ui.BadgeTone
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_nav_imagery_sources
import org.openforis.collectone.web.resources.wizard_imagery_added_by
import org.openforis.collectone.web.resources.wizard_imagery_built_in
import org.openforis.collectone.web.resources.wizard_imagery_default_only
import org.openforis.collectone.web.resources.wizard_imagery_offline_available
import org.openforis.collectone.web.resources.wizard_imagery_online_only
import org.openforis.collectone.web.resources.wizard_imagery_source_all_users
import org.openforis.collectone.web.resources.wizard_imagery_supporting_field
import org.openforis.collectone.web.resources.wizard_purpose_source_organization
import org.openforis.collectone.web.ui.common.PaneScaffold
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

  val options = allSources.map { source ->
    val isOrgSource = source.id in orgSourceIds
    val addedBy = if (isOrgSource) addedByOrganization else builtIn
    val offlineNote = if (source.allowOfflineDownload) offlineAvailable else onlineOnly
    ImageryOption(
      key = source.id,
      title = source.name,
      supportingText = "$addedBy · $offlineNote",
      isChecked = source.id in selectedSet,
      enabled = enabled,
      badge = if (isOrgSource) organizationBadge else allUsersBadge,
      badgeTone = if (isOrgSource) BadgeTone.TERTIARY else BadgeTone.NEUTRAL,
    )
  }

  ImageryOptionList(options = options, onToggle = onToggle, modifier = modifier)
}

/** Basemap & reference imagery pane in the Survey editor. */
@Composable
internal fun SurveyImageryPane(
  uiState: SurveyDetailsUiState,
  actions: SurveyDetailsActions,
) {
  PaneScaffold(
    title = stringResource(Res.string.surveyeditor_nav_imagery_sources),
    subtitle = stringResource(Res.string.wizard_imagery_supporting_field),
  ) {
    SurveyImageryOptionList(
      allUsersImagerySources = uiState.allUsersImagerySources,
      organizationImagerySources = uiState.organizationImagerySources,
      organizationName = uiState.organization?.name,
      selectedSourceIds = uiState.details.imagerySourceIds,
      onToggle = actions::toggleImagerySource,
      enabled = !uiState.isReadOnly,
      modifier = Modifier.widthIn(max = 760.dp),
    )
  }
}
