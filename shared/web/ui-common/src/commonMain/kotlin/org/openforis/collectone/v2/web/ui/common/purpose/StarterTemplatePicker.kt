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
package org.openforis.collectone.v2.web.ui.common.purpose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.library.LibraryPrograms
import org.openforis.collectone.v2.app.domain.model.library.PurposePack
import org.openforis.collectone.v2.app.domain.usecase.ResolvedLibrary
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.v2.core.forms.ui.controls.RadioButton
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.wizard_starter_template_programs

/**
 * Single-choice cards of a purpose's starter templates ([PurposePack.effectiveStarterTemplates]):
 * each shows the template's title, description, and the programs it preselects. [library] supplies
 * the title and description of a pack's default template from its first form template.
 */
@Composable
fun StarterTemplatePicker(
  pack: PurposePack,
  library: ResolvedLibrary,
  language: String,
  selectedId: String,
  onSelect: (starterTemplateId: String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    pack.effectiveStarterTemplates.forEach { starter ->
      val selected = starter.id == pack.starterTemplate(selectedId).id
      val firstForm = starter.formTemplateIds.firstNotNullOfOrNull(library::formTemplate)
      val isDefault = starter.id == PurposePack.DEFAULT_STARTER_TEMPLATE_ID
      val title =
        (if (isDefault) firstForm?.title?.get(language) else null)?.ifBlank { null }
          ?: starter.title.get(language)
      val description =
        (if (isDefault) firstForm?.description?.get(language) else null)?.ifBlank { null }
          ?: starter.description.get(language)
      OutlinedCard(
        onClick = { onSelect(starter.id) },
        modifier =
          Modifier.fillMaxWidth().semantics {
            role = Role.RadioButton
            this.selected = selected
          },
        colors =
          CardDefaults.outlinedCardColors(
            containerColor = if (selected) colors.secondaryContainer else colors.surface,
            contentColor = if (selected) colors.onSecondaryContainer else colors.onSurface,
          ),
        border =
          BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) colors.secondary else colors.outlineVariant,
          ),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(8.dp))
          Column(
            modifier = Modifier.weight(1f).padding(vertical = 6.dp, horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              title,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )
            if (description.isNotBlank()) {
              Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
              )
            }
            if (starter.programIds.isNotEmpty()) {
              Text(
                stringResource(
                  Res.string.wizard_starter_template_programs,
                  starter.programIds.joinToString { LibraryPrograms.label(it) },
                ),
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}
