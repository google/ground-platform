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
package org.openforis.collectone.web.ui.common.purpose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Carpenter
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Forest
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.SatelliteAlt
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.library.PurposePack
import org.openforis.collectone.app.domain.usecase.ResolvedLibrary
import org.openforis.collectone.core.forms.ui.BadgeTone
import org.openforis.collectone.core.forms.ui.SurfaceAlphas
import org.openforis.collectone.core.forms.ui.TonalBadge
import org.openforis.collectone.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.web.domain.model.editor.SurveyWizardRules
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.wizard_purpose_custom
import org.openforis.collectone.web.resources.wizard_purpose_forms
import org.openforis.collectone.web.resources.wizard_purpose_loading
import org.openforis.collectone.web.resources.wizard_purpose_other
import org.openforis.collectone.web.resources.wizard_purpose_other_description
import org.openforis.collectone.web.resources.wizard_purpose_other_label
import org.openforis.collectone.web.resources.wizard_purpose_other_placeholder
import org.openforis.collectone.web.resources.wizard_purpose_other_supporting
import org.openforis.collectone.web.resources.wizard_purpose_selected
import org.openforis.collectone.web.resources.wizard_purpose_source_organization
import org.openforis.collectone.web.resources.wizard_purpose_standard_fields
import org.openforis.collectone.web.resources.wizard_validation_other_purpose_required
import org.openforis.collectone.web.resources.wizard_validation_purpose_required
import org.openforis.collectone.web.ui.common.ValidationErrorBanner

/** Icon of a Purpose Pack's Material icon name (`PurposePack.icon`), or a flag. */
fun purposePackIcon(name: String): ImageVector =
  when (name) {
    "verified" -> Icons.Outlined.Verified
    "forest" -> Icons.Outlined.Forest
    "person_add" -> Icons.Outlined.PersonAdd
    "fact_check" -> Icons.AutoMirrored.Outlined.FactCheck
    "layers" -> Icons.Outlined.Layers
    "public" -> Icons.Outlined.Public
    "shield" -> Icons.Outlined.Shield
    "groups" -> Icons.Outlined.Groups
    "carpenter" -> Icons.Outlined.Carpenter
    "satellite_alt" -> Icons.Outlined.SatelliteAlt
    else -> Icons.Outlined.Flag
  }

/**
 * Multi-select card grid of [packs] for "What will this data be used for?": each card shows the
 * pack's icon, title, description, source (organization name or "Global"), and what it adds, plus
 * an "Other" card for custom survey goals.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PurposePackGrid(
  packs: List<PurposePack>,
  library: ResolvedLibrary,
  organizationName: String?,
  language: String,
  selectedIds: List<String>,
  onToggle: (packId: String) -> Unit,
  modifier: Modifier = Modifier,
  otherPurposeText: String = "",
  onOtherPurposeTextChange: ((String) -> Unit)? = null,
  isError: Boolean = false,
  onOtherInputPositioned: ((Int) -> Unit)? = null,
  showOtherCard: Boolean = true,
  showSourceBadge: Boolean = true,
  showValidationBanner: Boolean = true,
  /** Shows a spinner instead of the cards while the purpose library is still loading. */
  isLoading: Boolean = false,
  enabled: Boolean = true,
) {
  if (isLoading) {
    PurposePackLoadingRow(modifier = modifier)
    return
  }
  val otherSelected = SurveyWizardRules.OTHER_PURPOSE_ID in selectedIds
  val otherBlankError = isOtherPurposeBlankError(enabled, isError, otherSelected, otherPurposeText)
  val otherFocusRequester = remember { FocusRequester() }

  LaunchedEffect(enabled, otherSelected, otherBlankError) {
    if (shouldFocusOtherPurpose(enabled, otherSelected, otherPurposeText)) {
      runCatching { otherFocusRequester.requestFocus() }
    }
  }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (shouldShowMissingPurposeBanner(enabled, showValidationBanner, isError, selectedIds)) {
      ValidationErrorBanner(message = stringResource(Res.string.wizard_validation_purpose_required))
    }

    PurposePackCardsFlow(
      packs = packs,
      library = library,
      organizationName = organizationName,
      language = language,
      selectedIds = selectedIds,
      otherSelected = otherSelected,
      showOtherCard = showOtherCard,
      showSourceBadge = showSourceBadge,
      enabled = enabled,
      onToggle = onToggle,
    )

    if (showOtherCard && otherSelected && onOtherPurposeTextChange != null) {
      OtherPurposeInputSection(
        otherPurposeText = otherPurposeText,
        onOtherPurposeTextChange = onOtherPurposeTextChange,
        enabled = enabled,
        otherBlankError = otherBlankError,
        focusRequester = otherFocusRequester,
        onOtherInputPositioned = onOtherInputPositioned,
      )
    }
  }
}

private fun isOtherPurposeBlankError(
  enabled: Boolean,
  isError: Boolean,
  otherSelected: Boolean,
  otherPurposeText: String,
): Boolean = enabled && isError && otherSelected && otherPurposeText.isBlank()

private fun shouldFocusOtherPurpose(
  enabled: Boolean,
  otherSelected: Boolean,
  otherPurposeText: String,
): Boolean = enabled && otherSelected && otherPurposeText.isBlank()

private fun shouldShowMissingPurposeBanner(
  enabled: Boolean,
  showValidationBanner: Boolean,
  isError: Boolean,
  selectedIds: List<String>,
): Boolean = enabled && showValidationBanner && isError && selectedIds.isEmpty()

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PurposePackCardsFlow(
  packs: List<PurposePack>,
  library: ResolvedLibrary,
  organizationName: String?,
  language: String,
  selectedIds: List<String>,
  otherSelected: Boolean,
  showOtherCard: Boolean,
  showSourceBadge: Boolean,
  enabled: Boolean,
  onToggle: (packId: String) -> Unit,
) {
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    packs.forEach { pack ->
      PurposePackCard(
        pack = pack,
        library = library,
        sourceLabel =
          if (showSourceBadge && library.isOrganizationEntry(pack.id)) {
            organizationName ?: stringResource(Res.string.wizard_purpose_source_organization)
          } else {
            null
          },
        language = language,
        selected = pack.id in selectedIds,
        enabled = enabled,
        onClick = { onToggle(pack.id) },
      )
    }
    if (showOtherCard) {
      OtherPurposeCard(
        selected = otherSelected,
        enabled = enabled,
        onClick = { onToggle(SurveyWizardRules.OTHER_PURPOSE_ID) },
      )
    }
  }
}

@Composable
private fun PurposePackLoadingRow(modifier: Modifier = Modifier) {
  Row(
    modifier = modifier.fillMaxWidth().padding(vertical = 32.dp),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    // Spinner only; the label stays available to screen readers.
    val loadingLabel = stringResource(Res.string.wizard_purpose_loading)
    CircularProgressIndicator(
      modifier = Modifier.size(24.dp).semantics { contentDescription = loadingLabel },
      strokeWidth = 3.dp,
    )
  }
}

@Composable
private fun OtherPurposeInputSection(
  otherPurposeText: String,
  onOtherPurposeTextChange: (String) -> Unit,
  enabled: Boolean,
  otherBlankError: Boolean,
  focusRequester: FocusRequester,
  onOtherInputPositioned: ((Int) -> Unit)?,
) {
  Column(
    modifier =
      Modifier.fillMaxWidth().onGloballyPositioned { coords ->
        onOtherInputPositioned?.invoke(coords.positionInParent().y.toInt())
      },
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (otherBlankError) {
      ValidationErrorBanner(
        message = stringResource(Res.string.wizard_validation_other_purpose_required)
      )
    }
    OutlinedTextField(
      value = otherPurposeText,
      onValueChange = onOtherPurposeTextChange,
      enabled = enabled,
      label = { Text(stringResource(Res.string.wizard_purpose_other_label)) },
      placeholder = { Text(stringResource(Res.string.wizard_purpose_other_placeholder)) },
      singleLine = true,
      isError = otherBlankError,
      supportingText = { Text(stringResource(Res.string.wizard_purpose_other_supporting)) },
      modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
    )
  }
}

@Composable
private fun PurposeSelectionCard(
  icon: ImageVector,
  title: String,
  description: String,
  selected: Boolean,
  enabled: Boolean,
  role: Role,
  onClick: () -> Unit,
  footer: @Composable () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  OutlinedCard(
    onClick = onClick,
    enabled = enabled,
    modifier =
      Modifier.width(232.dp).height(188.dp).semantics {
        this.role = role
        this.selected = selected
      },
    colors =
      CardDefaults.outlinedCardColors(
        containerColor = if (selected) colors.secondaryContainer else colors.surface,
        contentColor = if (selected) colors.onSecondaryContainer else colors.onSurface,
        disabledContainerColor =
          if (selected) colors.secondaryContainer.copy(alpha = SurfaceAlphas.MEDIUM)
          else colors.surface.copy(alpha = SurfaceAlphas.MEDIUM),
        disabledContentColor =
          if (selected) colors.onSecondaryContainer.copy(alpha = 0.7f)
          else colors.onSurface.copy(alpha = SurfaceAlphas.MEDIUM),
      ),
    border =
      BorderStroke(
        if (selected) 2.dp else 1.dp,
        if (selected) colors.secondary else colors.outlineVariant,
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxSize().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          icon,
          contentDescription = null,
          tint = if (selected) colors.onSecondaryContainer else colors.primary,
          modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.weight(1f))
        if (selected) {
          Icon(
            Icons.Filled.CheckCircle,
            contentDescription = stringResource(Res.string.wizard_purpose_selected),
            tint = colors.secondary,
            modifier = Modifier.size(20.dp),
          )
        }
      }
      Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        description,
        style = MaterialTheme.typography.bodySmall,
        color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(Modifier.weight(1f))
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        footer()
      }
    }
  }
}

@Composable
private fun OtherPurposeCard(
  selected: Boolean,
  enabled: Boolean = true,
  role: Role = Role.Checkbox,
  onClick: () -> Unit,
) {
  PurposeSelectionCard(
    icon = Icons.Outlined.EditNote,
    title = stringResource(Res.string.wizard_purpose_other),
    description = stringResource(Res.string.wizard_purpose_other_description),
    selected = selected,
    enabled = enabled,
    role = role,
    onClick = onClick,
  ) {
    TonalBadge(text = stringResource(Res.string.wizard_purpose_custom), tone = BadgeTone.NEUTRAL)
  }
}

@Composable
private fun PurposePackCard(
  pack: PurposePack,
  library: ResolvedLibrary,
  /** Organization name of an organization pack, or `null` for a global pack. */
  sourceLabel: String?,
  language: String,
  selected: Boolean,
  enabled: Boolean = true,
  role: Role = Role.Checkbox,
  onClick: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val templates = library.templatesForPurposes(listOf(pack.id))
  val linked = templates.sumOf { it.linkedQuestionCount }
  val summary =
    listOfNotNull(
        pluralStringResource(Res.plurals.wizard_purpose_forms, templates.size, templates.size)
          .takeIf { templates.isNotEmpty() },
        pluralStringResource(Res.plurals.wizard_purpose_standard_fields, linked, linked).takeIf {
          linked > 0
        },
      )
      .joinToString(" · ")
  PurposeSelectionCard(
    icon = purposePackIcon(pack.icon),
    title = pack.title.get(language),
    description = pack.description.get(language),
    selected = selected,
    enabled = enabled,
    role = role,
    onClick = onClick,
  ) {
    if (sourceLabel != null) {
      TonalBadge(text = sourceLabel, tone = BadgeTone.TERTIARY)
    }
    if (summary.isNotEmpty()) {
      Text(
        summary,
        style = MaterialTheme.typography.labelSmall,
        color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
