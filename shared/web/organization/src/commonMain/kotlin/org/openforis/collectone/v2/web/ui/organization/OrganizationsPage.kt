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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.org_clear_search
import org.openforis.collectone.v2.web.resources.org_search_placeholder
import org.openforis.collectone.v2.web.resources.org_section_others
import org.openforis.collectone.v2.web.resources.org_section_others_empty
import org.openforis.collectone.v2.web.resources.org_section_others_no_matches
import org.openforis.collectone.v2.web.resources.org_section_yours
import org.openforis.collectone.v2.web.resources.org_section_yours_empty
import org.openforis.collectone.v2.web.resources.org_section_yours_no_matches
import org.openforis.collectone.v2.web.ui.organization.directory.CreateOrganizationDialog
import org.openforis.collectone.v2.web.ui.organization.directory.OrganizationSection

internal val OrganizationPageMaxWidth = 1240.dp

/**
 * The organizations the signed-in user belongs to (Managers first) and the listed organizations
 * they can ask to join, with search and a "Create organization" dialog. Selecting a card opens the
 * [OrganizationPage].
 *
 * The directory shows the signed-in user's organizations and the listed ones they can ask to join
 * from [uiState], with search, the notice banner, and the "Create organization" dialog.
 *
 * @param header the page header; it receives the click handler of its "Create organization" button.
 * @param isSaving whether a write to an organization, its imagery sources, or its library is in
 *   flight; creating an organization waits for it.
 */
@Composable
fun OrganizationsPage(
  uiState: OrganizationUiState,
  actions: OrganizationActions,
  membershipActions: OrganizationMembershipActions,
  header: @Composable (onCreateOrganizationClick: () -> Unit) -> Unit,
  isLoading: Boolean = false,
  isSaving: Boolean = uiState.isSaving,
) {
  var query by remember { mutableStateOf("") }
  var isCreating by remember { mutableStateOf(false) }
  val mine = uiState.searchMyOrganizations(query)
  val others = uiState.searchDiscoverableOrganizations(query)

  Surface(
    modifier = Modifier.fillMaxSize(),
    color = MaterialTheme.colorScheme.surfaceContainer,
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      header { isCreating = true }
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      Box(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(
          modifier =
            Modifier.widthIn(max = OrganizationPageMaxWidth)
              .align(Alignment.TopCenter)
              .padding(horizontal = 32.dp, vertical = 24.dp),
          verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
          uiState.notice?.let { notice ->
            OrganizationNotice(notice, onDismiss = actions::dismissNotice)
          }
          OrganizationSearchField(query = query, onQueryChange = { query = it })

          if (isLoading && uiState.organizations.isEmpty()) {
            Box(
              modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
              contentAlignment = Alignment.Center,
            ) {
              CircularProgressIndicator()
            }
          } else {
            OrganizationSection(
              title = stringResource(Res.string.org_section_yours),
              emptyText =
                if (query.isBlank()) {
                  stringResource(Res.string.org_section_yours_empty)
                } else {
                  stringResource(Res.string.org_section_yours_no_matches)
                },
              organizations = mine,
              uiState = uiState,
              actions = actions,
              membershipActions = membershipActions,
            )
            OrganizationSection(
              title = stringResource(Res.string.org_section_others),
              emptyText =
                if (query.isBlank()) stringResource(Res.string.org_section_others_empty)
                else stringResource(Res.string.org_section_others_no_matches),
              organizations = others,
              uiState = uiState,
              actions = actions,
              membershipActions = membershipActions,
            )
          }
        }
      }
    }
  }

  if (isCreating) {
    CreateOrganizationDialog(
      onCreate = { name, description, isListed, type, countryCode ->
        isCreating = false
        actions.createOrganization(name, description, isListed, type, countryCode)
      },
      onDismiss = { isCreating = false },
      isSaving = isSaving,
    )
  }
}

@Composable
private fun OrganizationSearchField(query: String, onQueryChange: (String) -> Unit) {
  OutlinedTextField(
    value = query,
    onValueChange = onQueryChange,
    placeholder = { Text(stringResource(Res.string.org_search_placeholder)) },
    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
    trailingIcon =
      query
        .takeIf { it.isNotEmpty() }
        ?.let {
          {
            IconButton(onClick = { onQueryChange("") }) {
              Icon(
                Icons.Outlined.Close,
                contentDescription = stringResource(Res.string.org_clear_search),
              )
            }
          }
        },
    singleLine = true,
    colors =
      OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
      ),
    modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
  )
}
