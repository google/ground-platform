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
package org.openforis.collectone.web.ui.formeditor.saveto

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.hasGeometry
import org.openforis.collectone.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.core.forms.ui.controls.Switch
import org.openforis.collectone.core.forms.ui.controls.TextButton
import org.openforis.collectone.core.forms.ui.controls.toggleable
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_add_status_rule
import org.openforis.collectone.web.resources.formeditor_default_status_color
import org.openforis.collectone.web.resources.formeditor_otherwise
import org.openforis.collectone.web.resources.formeditor_otherwise_help
import org.openforis.collectone.web.resources.formeditor_set_status_marker
import org.openforis.collectone.web.resources.formeditor_status_marker
import org.openforis.collectone.web.resources.formeditor_status_marker_off_map_features
import org.openforis.collectone.web.resources.formeditor_status_marker_off_table_rows
import org.openforis.collectone.web.resources.formeditor_status_marker_on_map_feature
import org.openforis.collectone.web.resources.formeditor_status_marker_on_table_row
import org.openforis.collectone.web.resources.formeditor_status_rules_help
import org.openforis.collectone.web.ui.common.SectionLabel
import org.openforis.collectone.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.web.ui.formeditor.HelperText
import org.openforis.collectone.web.ui.formeditor.StatusRuleActions
import org.openforis.collectone.web.ui.formeditor.form
import org.openforis.collectone.web.ui.formeditor.text

/**
 * Conditional status marker and label rules, configured in Form properties → Advanced.
 *
 * Off by default. When turned on, defaults to marking the feature as `✓ Surveyed` when this form is
 * submitted and `○ Pending` otherwise; organizers can add or reorder rules based on submission
 * count, question answers, or feature properties.
 */
@Composable
internal fun StatusMarkerEditor(uiState: FormEditorUiState, actions: StatusRuleActions) {
  val form = uiState.form
  val status = form.saveTo.status
  val target = uiState.saveTarget
  val isMapFeature = target?.isMapLayer ?: form.hasGeometry
  val colors = MaterialTheme.colorScheme

  SectionLabel(stringResource(Res.string.formeditor_status_marker))
  StatusMarkerToggleCard(
    enabled = status.enabled,
    isMapFeature = isMapFeature,
    isReadOnly = uiState.isReadOnly,
    onToggle = actions::setStatusEnabled,
  )

  if (!status.enabled) return

  HelperText(stringResource(Res.string.formeditor_status_rules_help))

  status.rules.forEachIndexed { index, rule ->
    StatusRuleCard(
      uiState = uiState,
      actions = actions,
      index = index,
      totalRules = status.rules.size,
      rule = rule,
      target = target,
    )
  }

  if (!uiState.isReadOnly) {
    TextButton(onClick = actions::addStatusRule) {
      Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(4.dp))
      Text(stringResource(Res.string.formeditor_add_status_rule))
    }
  }

  DefaultStatusBadgeCard(
    badge = status.defaultBadge,
    isReadOnly = uiState.isReadOnly,
    onUpdate = actions::updateDefaultStatusBadge,
  )
}

@Composable
private fun StatusMarkerToggleCard(
  enabled: Boolean,
  isMapFeature: Boolean,
  isReadOnly: Boolean,
  onToggle: (Boolean) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  OutlinedCard(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .toggleable(
            value = enabled,
            enabled = !isReadOnly,
            role = Role.Switch,
            onValueChange = onToggle,
          )
          .padding(horizontal = 14.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Outlined.Flag,
        contentDescription = null,
        tint = if (enabled) colors.primary else colors.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(Res.string.formeditor_set_status_marker),
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
        )
        Text(
          text =
            stringResource(
              when {
                enabled && isMapFeature -> Res.string.formeditor_status_marker_on_map_feature
                enabled -> Res.string.formeditor_status_marker_on_table_row
                isMapFeature -> Res.string.formeditor_status_marker_off_map_features
                else -> Res.string.formeditor_status_marker_off_table_rows
              }
            ),
          style = MaterialTheme.typography.bodySmall,
          color = colors.onSurfaceVariant,
        )
      }
      Switch(checked = enabled, onCheckedChange = null, enabled = !isReadOnly)
    }
  }
}

@Composable
private fun DefaultStatusBadgeCard(
  badge: org.openforis.collectone.app.domain.model.editor.EditorStatusBadge,
  isReadOnly: Boolean,
  onUpdate:
    (
      (
        org.openforis.collectone.app.domain.model.editor.EditorStatusBadge
      ) -> org.openforis.collectone.app.domain.model.editor.EditorStatusBadge
    ) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  OutlinedCard(modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(Res.string.formeditor_otherwise),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = stringResource(Res.string.formeditor_otherwise_help),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
          )
        }
        StatusBadgeChip(badge)
      }
      StatusBadgeEditor(
        badge = badge,
        colorDescription = stringResource(Res.string.formeditor_default_status_color),
        onUpdate = onUpdate,
        enabled = !isReadOnly,
      )
    }
  }
}
