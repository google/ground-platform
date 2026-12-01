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
package org.openforis.collectone.v2.web.ui.organization.directory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import org.openforis.collectone.v2.app.domain.model.OrganizationType
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.core.forms.ui.controls.Checkbox
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.org_cancel
import org.openforis.collectone.v2.web.resources.org_create
import org.openforis.collectone.v2.web.resources.org_create_listed_help
import org.openforis.collectone.v2.web.resources.org_create_manager_help
import org.openforis.collectone.v2.web.resources.org_create_organization
import org.openforis.collectone.v2.web.resources.org_create_publish_help
import org.openforis.collectone.v2.web.resources.org_field_description
import org.openforis.collectone.v2.web.resources.org_field_name
import org.openforis.collectone.v2.web.resources.org_list_in_directory
import org.openforis.collectone.v2.web.ui.organization.CountryPicker
import org.openforis.collectone.v2.web.ui.organization.OrganizationTypeDropdown

/** Name, description, optional type and country, and directory listing for a new organization. */
@Composable
internal fun CreateOrganizationDialog(
  onCreate:
    (
      name: String,
      description: String,
      isListed: Boolean,
      type: OrganizationType?,
      countryCode: String?,
    ) -> Unit,
  onDismiss: () -> Unit,
  isSaving: Boolean = false,
) {
  var name by remember { mutableStateOf("") }
  var description by remember { mutableStateOf("") }
  var type by remember { mutableStateOf<OrganizationType?>(null) }
  var countryCode by remember { mutableStateOf<String?>(null) }
  var isListed by remember { mutableStateOf(true) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(Res.string.org_create_organization)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text(stringResource(Res.string.org_field_name)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text(stringResource(Res.string.org_field_description)) },
          minLines = 2,
          modifier = Modifier.fillMaxWidth(),
        )
        OrganizationTypeDropdown(type = type, onTypeChange = { type = it })
        CountryPicker(countryCode = countryCode, onCountryCodeChange = { countryCode = it })
        Row(verticalAlignment = Alignment.CenterVertically) {
          Checkbox(checked = isListed, onCheckedChange = { isListed = it })
          Spacer(Modifier.width(4.dp))
          Column {
            Text(
              stringResource(Res.string.org_list_in_directory),
              style = MaterialTheme.typography.bodyMedium,
            )
            Text(
              stringResource(Res.string.org_create_listed_help),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Text(
          stringResource(Res.string.org_create_manager_help),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          stringResource(Res.string.org_create_publish_help),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onCreate(name, description, isListed, type, countryCode) },
        enabled = name.isNotBlank() && !isSaving,
      ) {
        if (isSaving) {
          CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
          Spacer(Modifier.width(8.dp))
        }
        Text(stringResource(Res.string.org_create))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(Res.string.org_cancel)) }
    },
  )
}
