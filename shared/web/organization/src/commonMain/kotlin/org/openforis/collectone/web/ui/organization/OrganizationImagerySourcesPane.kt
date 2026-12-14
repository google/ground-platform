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
package org.openforis.collectone.web.ui.organization

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.ImagerySource
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.resources.Res as AppRes
import org.openforis.collectone.app.resources.app_imagery_type_xyz_tiles
import org.openforis.collectone.app.ui.map.CompactImageryList
import org.openforis.collectone.app.ui.map.CompactImageryRow
import org.openforis.collectone.ui.appMonospaceFontFamily
import org.openforis.collectone.ui.controls.Button
import org.openforis.collectone.ui.controls.IconButton
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.Switch
import org.openforis.collectone.ui.controls.TextButton
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.org_cancel
import org.openforis.collectone.web.resources.org_edit_item
import org.openforis.collectone.web.resources.org_imagery_add
import org.openforis.collectone.web.resources.org_imagery_add_body
import org.openforis.collectone.web.resources.org_imagery_configured_title
import org.openforis.collectone.web.resources.org_imagery_empty_manager
import org.openforis.collectone.web.resources.org_imagery_empty_member
import org.openforis.collectone.web.resources.org_imagery_not_permitted
import org.openforis.collectone.web.resources.org_imagery_offline_allowed
import org.openforis.collectone.web.resources.org_imagery_offline_disabled
import org.openforis.collectone.web.resources.org_imagery_offline_help_add
import org.openforis.collectone.web.resources.org_imagery_offline_help_edit
import org.openforis.collectone.web.resources.org_imagery_offline_title
import org.openforis.collectone.web.resources.org_imagery_permitted
import org.openforis.collectone.web.resources.org_imagery_source_name
import org.openforis.collectone.web.resources.org_imagery_source_name_placeholder
import org.openforis.collectone.web.resources.org_imagery_url
import org.openforis.collectone.web.resources.org_imagery_url_help_add
import org.openforis.collectone.web.resources.org_imagery_url_help_edit
import org.openforis.collectone.web.resources.org_remove_imagery_source
import org.openforis.collectone.web.resources.org_save
import org.openforis.collectone.web.ui.text.OrganizationMessage

// ---------------------------------------------------------------------------------------------
// Imagery sources
// ---------------------------------------------------------------------------------------------

@Composable
internal fun ImagerySourcesPane(
  actions: OrganizationImageryActions,
  organization: Organization,
  isManager: Boolean,
) {
  var editingSourceId by remember(organization.id) { mutableStateOf<String?>(null) }

  Column(
    modifier = Modifier.widthIn(max = OrganizationPaneMaxWidth),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    DetailsCard(stringResource(Res.string.org_imagery_configured_title)) {
      if (organization.imagerySources.isEmpty()) {
        Text(
          if (isManager) {
            stringResource(Res.string.org_imagery_empty_manager)
          } else {
            stringResource(Res.string.org_imagery_empty_member, organization.name)
          },
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        CompactImageryList(items = organization.imagerySources, itemKey = { it.id }) { source ->
          ImagerySourceRow(
            actions = actions,
            organization = organization,
            source = source,
            isManager = isManager,
            isEditing = editingSourceId == source.id,
            onStartEdit = { editingSourceId = source.id },
            onDoneEdit = { editingSourceId = null },
          )
        }
      }
    }

    if (isManager) {
      AddImagerySourceCard(actions = actions, organization = organization)
    }
  }
}

/**
 * One imagery source in the list: a flat compact row with the source's offline switch and its edit
 * and remove actions at the end, or, while a manager edits it, an inline edit form in the row's
 * place.
 */
@Composable
private fun ImagerySourceRow(
  actions: OrganizationImageryActions,
  organization: Organization,
  source: ImagerySource,
  isManager: Boolean,
  isEditing: Boolean,
  onStartEdit: () -> Unit,
  onDoneEdit: () -> Unit,
) {
  if (isEditing && isManager) {
    ImagerySourceEditForm(
      actions = actions,
      organization = organization,
      source = source,
      onDoneEdit = onDoneEdit,
    )
  } else {
    ImagerySourceSummaryRow(
      actions = actions,
      organization = organization,
      source = source,
      isManager = isManager,
      onStartEdit = onStartEdit,
    )
  }
}

@Composable
private fun ImagerySourceEditForm(
  actions: OrganizationImageryActions,
  organization: Organization,
  source: ImagerySource,
  onDoneEdit: () -> Unit,
) {
  var editName by remember(source.id, source.name) { mutableStateOf(source.name) }
  var editUrl by remember(source.id, source.urlTemplate) { mutableStateOf(source.urlTemplate) }
  var editOffline by
    remember(source.id, source.allowOfflineDownload) { mutableStateOf(source.allowOfflineDownload) }
  var editError by remember(source.id) { mutableStateOf<OrganizationMessage?>(null) }

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      OutlinedTextField(
        value = editName,
        onValueChange = {
          editName = it
          editError = null
        },
        label = { Text(stringResource(Res.string.org_imagery_source_name)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      ImageryUrlField(
        url = editUrl,
        onUrlChange = {
          editUrl = it
          editError = null
        },
        error = editError,
        helpText = stringResource(Res.string.org_imagery_url_help_edit),
      )
      ImageryOfflineToggleRow(
        checked = editOffline,
        onCheckedChange = { editOffline = it },
        helpText = stringResource(Res.string.org_imagery_offline_help_edit),
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
          onClick = {
            val err =
              actions.updateImagerySource(
                organizationId = organization.id,
                sourceId = source.id,
                name = editName,
                urlTemplate = editUrl,
                allowOfflineDownload = editOffline,
              )
            if (err == null) onDoneEdit() else editError = err
          }
        ) {
          Text(stringResource(Res.string.org_save))
        }
        TextButton(
          onClick = {
            editName = source.name
            editUrl = source.urlTemplate
            editOffline = source.allowOfflineDownload
            editError = null
            onDoneEdit()
          }
        ) {
          Text(stringResource(Res.string.org_cancel))
        }
      }
    }
  }
}

@Composable
private fun ImagerySourceSummaryRow(
  actions: OrganizationImageryActions,
  organization: Organization,
  source: ImagerySource,
  isManager: Boolean,
  onStartEdit: () -> Unit,
) {
  val offlineLabel = stringResource(Res.string.org_imagery_offline_title)
  CompactImageryRow(
    title = source.name,
    supportingText = source.urlTemplate,
    secondarySupportingText =
      if (source.allowOfflineDownload) {
        stringResource(Res.string.org_imagery_offline_allowed)
      } else {
        stringResource(Res.string.org_imagery_offline_disabled)
      },
    badge = stringResource(AppRes.string.app_imagery_type_xyz_tiles),
  ) {
    if (isManager) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Switch(
          checked = source.allowOfflineDownload,
          onCheckedChange = { allowed ->
            actions.setImagerySourceOfflineAllowed(
              organizationId = organization.id,
              sourceId = source.id,
              allowOfflineDownload = allowed,
            )
          },
          // The row has no room for the setting's title, so the switch carries it.
          modifier = Modifier.semantics { contentDescription = offlineLabel },
        )
        IconButton(onClick = onStartEdit) {
          Icon(
            Icons.Outlined.Edit,
            contentDescription = stringResource(Res.string.org_edit_item, source.name),
          )
        }
        IconButton(onClick = { actions.removeImagerySource(organization.id, source.id) }) {
          Icon(
            Icons.Outlined.Close,
            contentDescription = stringResource(Res.string.org_remove_imagery_source, source.name),
          )
        }
      }
    } else {
      Text(
        if (source.allowOfflineDownload) stringResource(Res.string.org_imagery_permitted)
        else stringResource(Res.string.org_imagery_not_permitted),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun ImageryUrlField(
  url: String,
  onUrlChange: (String) -> Unit,
  error: OrganizationMessage?,
  helpText: String,
) {
  OutlinedTextField(
    value = url,
    onValueChange = onUrlChange,
    label = { Text(stringResource(Res.string.org_imagery_url)) },
    placeholder = { Text("https://tile.opentopomap.org/{z}/{x}/{y}.png") },
    singleLine = true,
    isError = error != null,
    supportingText = error?.let { { Text(it.asString()) } } ?: { Text(helpText) },
    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = appMonospaceFontFamily()),
    modifier = Modifier.fillMaxWidth(),
  )
}

@Composable
private fun ImageryOfflineToggleRow(
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  helpText: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        stringResource(Res.string.org_imagery_offline_title),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
      )
      Text(
        helpText,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@Composable
private fun AddImagerySourceCard(actions: OrganizationImageryActions, organization: Organization) {
  var name by remember(organization.id) { mutableStateOf("") }
  var urlTemplate by remember(organization.id) { mutableStateOf("") }
  var allowOfflineDownload by remember(organization.id) { mutableStateOf(true) }
  var error by remember(organization.id) { mutableStateOf<OrganizationMessage?>(null) }

  DetailsCard(stringResource(Res.string.org_imagery_add)) {
    Text(
      stringResource(Res.string.org_imagery_add_body),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    AddImagerySourceFields(
      name = name,
      onNameChange = {
        name = it
        error = null
      },
      urlTemplate = urlTemplate,
      onUrlChange = {
        urlTemplate = it
        error = null
      },
      allowOfflineDownload = allowOfflineDownload,
      onAllowOfflineChange = { allowOfflineDownload = it },
      error = error,
    )
    AddImagerySourceSubmitButton(
      enabled = name.isNotBlank() && urlTemplate.isNotBlank(),
      onClick = {
        val validationError =
          actions.addImagerySource(
            organizationId = organization.id,
            name = name,
            urlTemplate = urlTemplate,
            allowOfflineDownload = allowOfflineDownload,
          )
        if (validationError == null) {
          name = ""
          urlTemplate = ""
          allowOfflineDownload = true
        }
        error = validationError
      },
    )
  }
}

@Composable
private fun AddImagerySourceFields(
  name: String,
  onNameChange: (String) -> Unit,
  urlTemplate: String,
  onUrlChange: (String) -> Unit,
  allowOfflineDownload: Boolean,
  onAllowOfflineChange: (Boolean) -> Unit,
  error: OrganizationMessage?,
) {
  OutlinedTextField(
    value = name,
    onValueChange = onNameChange,
    label = { Text(stringResource(Res.string.org_imagery_source_name)) },
    placeholder = { Text(stringResource(Res.string.org_imagery_source_name_placeholder)) },
    singleLine = true,
    modifier = Modifier.fillMaxWidth(),
  )
  ImageryUrlField(
    url = urlTemplate,
    onUrlChange = onUrlChange,
    error = error,
    helpText = stringResource(Res.string.org_imagery_url_help_add),
  )
  ImageryOfflineToggleRow(
    checked = allowOfflineDownload,
    onCheckedChange = onAllowOfflineChange,
    helpText = stringResource(Res.string.org_imagery_offline_help_add),
  )
}

@Composable
private fun AddImagerySourceSubmitButton(enabled: Boolean, onClick: () -> Unit) {
  Button(onClick = onClick, enabled = enabled) {
    Icon(Icons.Outlined.Add, contentDescription = null)
    Spacer(Modifier.width(6.dp))
    Text(stringResource(Res.string.org_imagery_add))
  }
}
