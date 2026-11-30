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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.OrganizationType
import org.openforis.collectone.v2.app.ui.text.UiText
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.core.forms.ui.controls.Checkbox
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.v2.core.forms.ui.controls.Switch
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.org_ask_manager_change
import org.openforis.collectone.v2.web.resources.org_cancel
import org.openforis.collectone.v2.web.resources.org_danger_zone
import org.openforis.collectone.v2.web.resources.org_danger_zone_body
import org.openforis.collectone.v2.web.resources.org_delete_body_no_surveys
import org.openforis.collectone.v2.web.resources.org_delete_body_surveys
import org.openforis.collectone.v2.web.resources.org_delete_item_title
import org.openforis.collectone.v2.web.resources.org_delete_organization
import org.openforis.collectone.v2.web.resources.org_details_description_help
import org.openforis.collectone.v2.web.resources.org_details_listed_help
import org.openforis.collectone.v2.web.resources.org_details_logo_help
import org.openforis.collectone.v2.web.resources.org_details_name_required
import org.openforis.collectone.v2.web.resources.org_directory_listed
import org.openforis.collectone.v2.web.resources.org_directory_unlisted
import org.openforis.collectone.v2.web.resources.org_discard
import org.openforis.collectone.v2.web.resources.org_field_country
import org.openforis.collectone.v2.web.resources.org_field_description
import org.openforis.collectone.v2.web.resources.org_field_directory
import org.openforis.collectone.v2.web.resources.org_field_logo
import org.openforis.collectone.v2.web.resources.org_field_name
import org.openforis.collectone.v2.web.resources.org_field_name_short
import org.openforis.collectone.v2.web.resources.org_field_type
import org.openforis.collectone.v2.web.resources.org_field_website
import org.openforis.collectone.v2.web.resources.org_list_in_directory
import org.openforis.collectone.v2.web.resources.org_logo_change
import org.openforis.collectone.v2.web.resources.org_logo_remove
import org.openforis.collectone.v2.web.resources.org_logo_upload
import org.openforis.collectone.v2.web.resources.org_no_description
import org.openforis.collectone.v2.web.resources.org_not_provided
import org.openforis.collectone.v2.web.resources.org_platform_numbers_exclude
import org.openforis.collectone.v2.web.resources.org_platform_numbers_help
import org.openforis.collectone.v2.web.resources.org_platform_numbers_title
import org.openforis.collectone.v2.web.resources.org_profile_title
import org.openforis.collectone.v2.web.resources.org_published_body
import org.openforis.collectone.v2.web.resources.org_published_manager
import org.openforis.collectone.v2.web.resources.org_published_member
import org.openforis.collectone.v2.web.resources.org_published_see
import org.openforis.collectone.v2.web.resources.org_published_title
import org.openforis.collectone.v2.web.resources.org_save
import org.openforis.collectone.v2.web.resources.org_unsaved_changes
import org.openforis.collectone.v2.web.ui.common.DEFAULT_LOGO_MAX_DIMENSION_PX
import org.openforis.collectone.v2.web.ui.common.ImageFilePickResult
import org.openforis.collectone.v2.web.ui.common.ImageFilePicker
import org.openforis.collectone.v2.web.ui.common.OrganizationAvatar
import org.openforis.collectone.v2.web.ui.common.effectiveOrganizationLogoUrl
import org.openforis.collectone.v2.web.ui.common.openPlatformImageFilePicker
import org.openforis.collectone.v2.web.ui.text.publishedRules
import org.openforis.collectone.v2.web.ui.text.resolve

/**
 * Name, description, website, type, country, and directory listing (the synthetic `"All users"`
 * organization has no type or country). Managers edit them in place and **Save** (or **Discard**)
 * their changes, and can delete the organization; everyone else sees them read-only.
 */
@Composable
internal fun DetailsPane(
  uiState: OrganizationUiState,
  actions: OrganizationLifecycleActions,
  organization: Organization,
  isManager: Boolean,
  onOpenImpact: (organizationId: String) -> Unit,
  imageFilePicker: ImageFilePicker = ::openPlatformImageFilePicker,
  isSaving: Boolean = uiState.isSaving,
) {
  Column(
    modifier = Modifier.widthIn(max = OrganizationPaneMaxWidth),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    if (isManager) {
      EditableDetailsCard(
        actions = actions,
        organization = organization,
        isSaving = isSaving,
        imageFilePicker = imageFilePicker,
      )
      if (!organization.isSynthetic) {
        DangerZoneCard(
          actions = actions,
          organization = organization,
          surveyCount = uiState.surveyCountInOrganization(organization.id),
        )
      }
    } else {
      ReadOnlyDetailsCard(organization)
    }
    if (!organization.isSynthetic) {
      PublishedNumbersCard(
        organization = organization,
        isManager = isManager,
        onOpenImpact = { onOpenImpact(organization.id) },
      )
      PlatformNumbersCard(
        organization = organization,
        isManager = isManager,
        onExcludeChange = { actions.setExcludeFromPlatformAggregates(organization.id, it) },
      )
    }
  }
}

/**
 * What the organization publishes: anonymous totals from its surveys, which anyone signed in to
 * Collect One can follow on the Impact page. Every organization publishes them; this card makes
 * that clear to its members and links to what's published.
 */
@Composable
internal fun PublishedNumbersCard(
  organization: Organization,
  isManager: Boolean,
  onOpenImpact: () -> Unit,
) {
  DetailsCard(stringResource(Res.string.org_published_title)) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Icon(
        Icons.Outlined.Public,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          if (isManager) {
            stringResource(Res.string.org_published_manager, organization.name)
          } else {
            stringResource(Res.string.org_published_member, organization.name)
          },
          style = MaterialTheme.typography.bodyMedium,
        )
        Text(
          stringResource(Res.string.org_published_body, publishedRules()),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    OutlinedButton(onClick = onOpenImpact) {
      Icon(Icons.Outlined.Insights, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(8.dp))
      Text(stringResource(Res.string.org_published_see))
    }
  }
}

/**
 * Whether the organization's data counts toward platform-wide impact numbers
 * (`Organization.exclude_from_platform_aggregates`). Managers switch it; others see it.
 */
@Composable
private fun PlatformNumbersCard(
  organization: Organization,
  isManager: Boolean,
  onExcludeChange: (Boolean) -> Unit,
) {
  DetailsCard(stringResource(Res.string.org_platform_numbers_title)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          stringResource(Res.string.org_platform_numbers_exclude),
          style = MaterialTheme.typography.bodyMedium,
        )
        Text(
          stringResource(Res.string.org_platform_numbers_help),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(Modifier.width(12.dp))
      Switch(
        checked = organization.excludeFromPlatformAggregates,
        onCheckedChange = if (isManager) onExcludeChange else null,
        enabled = isManager,
      )
    }
    if (!isManager) {
      Text(
        stringResource(Res.string.org_ask_manager_change),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

private data class EditableOrganizationDraft(
  val logoUrl: String?,
  val name: String,
  val description: String,
  val websiteUrl: String,
  val isListed: Boolean,
  val type: OrganizationType?,
  val countryCode: String?,
)

@Composable
private fun EditableDetailsCard(
  actions: OrganizationLifecycleActions,
  organization: Organization,
  isSaving: Boolean = false,
  imageFilePicker: ImageFilePicker = ::openPlatformImageFilePicker,
) {
  val initialLogoUrl = effectiveOrganizationLogoUrl(organization.logoUrl)
  val initialDraft =
    remember(organization, initialLogoUrl) {
      EditableOrganizationDraft(
        logoUrl = initialLogoUrl,
        name = organization.name,
        description = organization.description,
        websiteUrl = organization.websiteUrl,
        isListed = organization.isListed,
        type = organization.organizationType,
        countryCode = organization.countryCode,
      )
    }
  var draft by remember(organization.id, initialDraft) { mutableStateOf(initialDraft) }
  var logoError by remember(organization.id, initialLogoUrl) { mutableStateOf<UiText?>(null) }
  val isDirty = draft != initialDraft

  DetailsCard(stringResource(Res.string.org_profile_title)) {
    if (!organization.isSynthetic) {
      OrganizationLogoEditorRow(
        displayName = draft.name.ifBlank { organization.name },
        logoUrl = draft.logoUrl,
        logoError = logoError,
        isSaving = isSaving,
        imageFilePicker = imageFilePicker,
        onLogoChange = { newUrl, newError ->
          draft = draft.copy(logoUrl = newUrl)
          logoError = newError
        },
      )
    }
    EditableDetailsTextFields(
      name = draft.name,
      onNameChange = { draft = draft.copy(name = it) },
      description = draft.description,
      onDescriptionChange = { draft = draft.copy(description = it) },
      websiteUrl = draft.websiteUrl,
      onWebsiteUrlChange = { draft = draft.copy(websiteUrl = it) },
    )
    // "All users" is platform-wide, so it has no type or country.
    if (organization.hasTypeAndCountry) {
      OrganizationTypeDropdown(type = draft.type, onTypeChange = { draft = draft.copy(type = it) })
      CountryPicker(
        countryCode = draft.countryCode,
        onCountryCodeChange = { draft = draft.copy(countryCode = it) },
      )
    }
    // "All users" is never listed in the directory.
    if (!organization.isSynthetic) {
      OrganizationDirectoryListingCheckbox(
        isListed = draft.isListed,
        onCheckedChange = { draft = draft.copy(isListed = it) },
      )
    }
    EditableDetailsActionsRow(
      isDirty = isDirty,
      canSave = isDirty && draft.name.isNotBlank() && !isSaving,
      isSaving = isSaving,
      onSave = {
        actions.updateOrganizationDetails(
          organizationId = organization.id,
          name = draft.name,
          description = draft.description,
          websiteUrl = draft.websiteUrl,
          isListed = draft.isListed,
          organizationType = draft.type,
          countryCode = draft.countryCode,
          logoUrl = draft.logoUrl,
        )
      },
      onDiscard = {
        draft = initialDraft
        logoError = null
      },
    )
  }
}

@Composable
private fun OrganizationLogoEditorRow(
  displayName: String,
  logoUrl: String?,
  logoError: UiText?,
  isSaving: Boolean,
  imageFilePicker: ImageFilePicker,
  onLogoChange: (logoUrl: String?, logoError: UiText?) -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    OrganizationAvatar(name = displayName, logoUrl = logoUrl, size = 64.dp)
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        stringResource(Res.string.org_field_logo),
        style = MaterialTheme.typography.labelLarge,
      )
      Text(
        stringResource(Res.string.org_details_logo_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 4.dp),
      ) {
        OutlinedButton(
          onClick = {
            onLogoChange(logoUrl, null)
            imageFilePicker(DEFAULT_LOGO_MAX_DIMENSION_PX) { result ->
              when (result) {
                is ImageFilePickResult.Picked -> onLogoChange(result.dataUrl, null)
                is ImageFilePickResult.Failed -> onLogoChange(logoUrl, result.message)
                ImageFilePickResult.Cancelled -> Unit
              }
            }
          },
          enabled = !isSaving,
        ) {
          Icon(
            imageVector = Icons.Outlined.Upload,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(
            stringResource(
              if (logoUrl != null) Res.string.org_logo_change else Res.string.org_logo_upload
            )
          )
        }
        if (logoUrl != null) {
          TextButton(onClick = { onLogoChange(null, null) }, enabled = !isSaving) {
            Text(stringResource(Res.string.org_logo_remove))
          }
        }
      }
      logoError?.let { error ->
        Text(
          text = error.resolve(),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }
    }
  }
}

@Composable
private fun EditableDetailsTextFields(
  name: String,
  onNameChange: (String) -> Unit,
  description: String,
  onDescriptionChange: (String) -> Unit,
  websiteUrl: String,
  onWebsiteUrlChange: (String) -> Unit,
) {
  OutlinedTextField(
    value = name,
    onValueChange = onNameChange,
    label = { Text(stringResource(Res.string.org_field_name)) },
    singleLine = true,
    isError = name.isBlank(),
    supportingText =
      if (name.isBlank()) ({ Text(stringResource(Res.string.org_details_name_required)) })
      else null,
    modifier = Modifier.fillMaxWidth(),
  )
  OutlinedTextField(
    value = description,
    onValueChange = onDescriptionChange,
    label = { Text(stringResource(Res.string.org_field_description)) },
    supportingText = { Text(stringResource(Res.string.org_details_description_help)) },
    minLines = 3,
    modifier = Modifier.fillMaxWidth(),
  )
  OutlinedTextField(
    value = websiteUrl,
    onValueChange = onWebsiteUrlChange,
    label = { Text(stringResource(Res.string.org_field_website)) },
    singleLine = true,
    modifier = Modifier.fillMaxWidth(),
  )
}

@Composable
private fun OrganizationDirectoryListingCheckbox(
  isListed: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Checkbox(checked = isListed, onCheckedChange = onCheckedChange)
    Spacer(Modifier.width(4.dp))
    Column {
      Text(
        stringResource(Res.string.org_list_in_directory),
        style = MaterialTheme.typography.bodyMedium,
      )
      Text(
        stringResource(Res.string.org_details_listed_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun EditableDetailsActionsRow(
  isDirty: Boolean,
  canSave: Boolean,
  isSaving: Boolean,
  onSave: () -> Unit,
  onDiscard: () -> Unit,
) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Button(onClick = onSave, enabled = canSave) {
      if (isSaving) {
        CircularProgressIndicator(
          modifier = Modifier.size(16.dp),
          strokeWidth = 2.dp,
          color = MaterialTheme.colorScheme.onPrimary,
        )
        Spacer(Modifier.width(8.dp))
      }
      Text(stringResource(Res.string.org_save))
    }
    TextButton(onClick = onDiscard, enabled = isDirty) {
      Text(stringResource(Res.string.org_discard))
    }
    if (isDirty) {
      Text(
        stringResource(Res.string.org_unsaved_changes),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun ReadOnlyDetailsCard(organization: Organization) {
  DetailsCard(stringResource(Res.string.org_profile_title)) {
    DetailRow(stringResource(Res.string.org_field_name_short), organization.name)
    DetailRow(
      stringResource(Res.string.org_field_description),
      organization.description.ifBlank { stringResource(Res.string.org_no_description) },
    )
    DetailRow(
      stringResource(Res.string.org_field_website),
      organization.websiteUrl.ifBlank { stringResource(Res.string.org_not_provided) },
    )
    if (organization.hasTypeAndCountry) {
      DetailRow(
        stringResource(Res.string.org_field_type),
        organizationTypeText(organization.organizationType),
      )
      DetailRow(stringResource(Res.string.org_field_country), countryText(organization.countryCode))
    }
    DetailRow(
      stringResource(Res.string.org_field_directory),
      if (organization.isListed) stringResource(Res.string.org_directory_listed)
      else stringResource(Res.string.org_directory_unlisted),
    )
  }
}

@Composable
private fun DetailRow(label: String, value: String) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(
      label,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(value, style = MaterialTheme.typography.bodyMedium)
  }
}

@Composable
private fun DangerZoneCard(
  actions: OrganizationLifecycleActions,
  organization: Organization,
  surveyCount: Int,
) {
  var confirmingDelete by remember { mutableStateOf(false) }

  if (confirmingDelete) {
    AlertDialog(
      onDismissRequest = { confirmingDelete = false },
      title = { Text(stringResource(Res.string.org_delete_item_title, organization.name)) },
      text = {
        Text(
          if (surveyCount > 0) {
            pluralStringResource(Res.plurals.org_delete_body_surveys, surveyCount, surveyCount)
          } else {
            stringResource(Res.string.org_delete_body_no_surveys)
          }
        )
      },
      confirmButton = {
        Button(
          onClick = {
            confirmingDelete = false
            actions.deleteOrganization(organization.id)
          },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.error,
              contentColor = MaterialTheme.colorScheme.onError,
            ),
        ) {
          Text(stringResource(Res.string.org_delete_organization))
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmingDelete = false }) {
          Text(stringResource(Res.string.org_cancel))
        }
      },
    )
  }

  DetailsCard(stringResource(Res.string.org_danger_zone)) {
    Text(
      stringResource(Res.string.org_danger_zone_body),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(
      onClick = { confirmingDelete = true },
      colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
    ) {
      Text(stringResource(Res.string.org_delete_organization), fontWeight = FontWeight.SemiBold)
    }
  }
}
