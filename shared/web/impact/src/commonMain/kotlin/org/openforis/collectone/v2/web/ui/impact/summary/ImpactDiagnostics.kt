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
package org.openforis.collectone.v2.web.ui.impact.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.core.forms.ui.controls.clickable
import org.openforis.collectone.v2.web.domain.model.ImpactFormat
import org.openforis.collectone.v2.web.domain.model.ImpactSummary
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.wizard_impact_hide
import org.openforis.collectone.v2.web.resources.wizard_impact_hints_title
import org.openforis.collectone.v2.web.resources.wizard_impact_hints_title_empty
import org.openforis.collectone.v2.web.resources.wizard_impact_linked_fields_not_counted
import org.openforis.collectone.v2.web.resources.wizard_impact_why
import org.openforis.collectone.v2.web.ui.text.messageRes
import org.openforis.collectone.v2.web.ui.text.resolve

@Composable
internal fun HintsCard(summary: ImpactSummary) {
  Surface(
    color = MaterialTheme.colorScheme.secondaryContainer,
    shape = MaterialTheme.shapes.medium,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Icon(Icons.Outlined.Lightbulb, contentDescription = null)
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          stringResource(
            if (summary.isEmpty) Res.string.wizard_impact_hints_title_empty
            else Res.string.wizard_impact_hints_title
          ),
          style = MaterialTheme.typography.titleSmall,
        )
        summary.hints.forEach {
          Text(stringResource(it.messageRes), style = MaterialTheme.typography.bodyMedium)
        }
      }
    }
  }
}

/** A discreet line saying what couldn't be counted, expanding to say why. */
@Composable
internal fun Diagnostics(summary: ImpactSummary) {
  var isExpanded by remember { mutableStateOf(false) }
  val count = summary.diagnostics.size
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(
      modifier =
        Modifier.clip(MaterialTheme.shapes.small)
          .clickable(role = Role.Button) { isExpanded = !isExpanded }
          .padding(vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        Icons.Outlined.Info,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(16.dp),
      )
      Text(
        pluralStringResource(
          Res.plurals.wizard_impact_linked_fields_not_counted,
          count,
          ImpactFormat.count(count.toLong()),
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      TextButton(onClick = { isExpanded = !isExpanded }) {
        Text(
          stringResource(
            if (isExpanded) Res.string.wizard_impact_hide else Res.string.wizard_impact_why
          )
        )
      }
    }
    if (isExpanded) {
      Box(modifier = Modifier.padding(start = 24.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          summary.diagnostics.forEach {
            Text(
              "• ${it.message.resolve()}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}
