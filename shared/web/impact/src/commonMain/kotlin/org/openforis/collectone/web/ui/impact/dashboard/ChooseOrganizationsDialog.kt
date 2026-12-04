/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.web.ui.impact.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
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
import org.openforis.collectone.app.domain.model.OrganizationType
import org.openforis.collectone.app.ui.text.labelRes
import org.openforis.collectone.core.forms.ui.controls.Button
import org.openforis.collectone.core.forms.ui.controls.Checkbox
import org.openforis.collectone.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.core.forms.ui.controls.clickable
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.wizard_impact_cancel
import org.openforis.collectone.web.resources.wizard_impact_choose_organizations
import org.openforis.collectone.web.resources.wizard_impact_choose_organizations_body
import org.openforis.collectone.web.resources.wizard_impact_no_organizations_match
import org.openforis.collectone.web.resources.wizard_impact_save
import org.openforis.collectone.web.resources.wizard_impact_search_organizations
import org.openforis.collectone.web.resources.wizard_impact_unlisted
import org.openforis.collectone.web.ui.common.people.OrganizationAvatar
import org.openforis.collectone.web.ui.impact.ImpactDashboardOrganization

/**
 * Picks the organizations on the user's dashboard from [available] (listed organizations and the
 * user's own), searchable by name, type, or country.
 */
@Composable
internal fun ChooseOrganizationsDialog(
  available: List<ImpactDashboardOrganization>,
  selectedIds: List<String>,
  onSave: (List<String>) -> Unit,
  onDismiss: () -> Unit,
) {
  var chosen by remember(selectedIds) { mutableStateOf(selectedIds) }
  var query by remember { mutableStateOf("") }
  val typeLabels = OrganizationType.entries.associateWith { stringResource(it.labelRes) }
  val matches = available.filter { entry -> matchesQuery(entry, query, typeLabels::getValue) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(Res.string.wizard_impact_choose_organizations)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
          stringResource(Res.string.wizard_impact_choose_organizations_body),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          placeholder = { Text(stringResource(Res.string.wizard_impact_search_organizations)) },
          leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
          singleLine = true,
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
            ),
          modifier = Modifier.fillMaxWidth(),
        )
        Column(
          modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          if (matches.isEmpty()) {
            Text(
              stringResource(Res.string.wizard_impact_no_organizations_match),
              style = MaterialTheme.typography.bodyMedium,
            )
          }
          matches.forEach { entry ->
            val isChosen = entry.id in chosen
            val toggle = { chosen = if (isChosen) chosen - entry.id else chosen + entry.id }
            Row(
              modifier =
                Modifier.fillMaxWidth().clickable(onClick = toggle).padding(vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Checkbox(checked = isChosen, onCheckedChange = { toggle() })
              OrganizationAvatar(
                name = entry.organization.name,
                logoUrl = entry.organization.logoUrl,
                size = 28.dp,
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(entry.organization.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                  organizationLine(entry) +
                    if (!entry.organization.isListed) {
                      " · " + stringResource(Res.string.wizard_impact_unlisted)
                    } else {
                      ""
                    },
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = { onSave(chosen) }) { Text(stringResource(Res.string.wizard_impact_save)) }
    },
    dismissButton = {
      OutlinedButton(onClick = onDismiss) { Text(stringResource(Res.string.wizard_impact_cancel)) }
    },
  )
}

/**
 * Whether [entry]'s name, type (as shown by [typeLabel]), or country contains [query] (ignoring
 * case).
 */
internal fun matchesQuery(
  entry: ImpactDashboardOrganization,
  query: String,
  typeLabel: (OrganizationType) -> String,
): Boolean {
  val q = query.trim()
  if (q.isEmpty()) return true
  val organization = entry.organization
  return listOfNotNull(
      organization.name,
      organization.organizationType?.let(typeLabel),
      organization.country?.name,
    )
    .any { it.contains(q, ignoreCase = true) }
}
