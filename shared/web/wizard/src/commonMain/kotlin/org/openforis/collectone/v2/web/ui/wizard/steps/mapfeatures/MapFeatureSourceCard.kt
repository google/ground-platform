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
package org.openforis.collectone.v2.web.ui.wizard.steps.mapfeatures

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.ui.text.labelRes
import org.openforis.collectone.v2.core.forms.ui.controls.ElevatedCard
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.v2.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.wizard_change
import org.openforis.collectone.v2.web.resources.wizard_map_features_source_preselected
import org.openforis.collectone.v2.web.resources.wizard_map_features_source_title
import org.openforis.collectone.v2.web.ui.common.MapFeatureSourceCardGraphic
import org.openforis.collectone.v2.web.ui.text.descriptionRes
import org.openforis.collectone.v2.web.ui.text.labelRes
import org.openforis.collectone.v2.web.ui.wizard.CreateSurveyWizardActions
import org.openforis.collectone.v2.web.ui.wizard.CreateSurveyWizardUiState
import org.openforis.collectone.v2.web.ui.wizard.steps.SelectableChoiceCard
import org.openforis.collectone.v2.web.ui.wizard.steps.WizardSectionTitle

// ---------------------------------------------------------------------------------------------
// Step 4: Map features
// ---------------------------------------------------------------------------------------------

/** The card to choose where the primary layer's features come from; collapses once chosen. */
@Composable
internal fun MapFeatureSourceCard(
  uiState: CreateSurveyWizardUiState,
  actions: CreateSurveyWizardActions,
  sourceCollapsed: Boolean,
  onSourceCollapsedChange: (Boolean) -> Unit,
  sourcePreselected: Boolean,
) {
  ElevatedCard(
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier.animateContentSize(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      WizardSectionTitle(stringResource(Res.string.wizard_map_features_source_title))
      fun iconOf(source: WizardMapFeatureSource) =
        when (source) {
          WizardMapFeatureSource.FIELD_FREEFORM -> Icons.Outlined.AddLocationAlt
          WizardMapFeatureSource.SAMPLE_PLOTS -> Icons.Outlined.GridOn
          WizardMapFeatureSource.IMPORT_FILE -> Icons.Outlined.UploadFile
        }
      if (sourceCollapsed) {
        // Once chosen (or preselected), the choice collapses to a one-line summary so the
        // configuration for it is right below; "Change" brings the cards back.
        val source = uiState.mapFeatureSource
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Icon(
            iconOf(source),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              stringResource(source.labelRes),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
            )
            Text(
              if (sourcePreselected) {
                stringResource(
                  Res.string.wizard_map_features_source_preselected,
                  stringResource(source.descriptionRes),
                )
              } else {
                stringResource(source.descriptionRes)
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          OutlinedButton(onClick = { onSourceCollapsedChange(false) }) {
            Text(stringResource(Res.string.wizard_change))
          }
        }
      } else {
        Row(
          modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          WizardMapFeatureSource.entries.forEach { source ->
            SelectableChoiceCard(
              title = stringResource(source.labelRes),
              description = stringResource(source.descriptionRes),
              icon = iconOf(source),
              tags = source.tags,
              selected = uiState.mapFeatureSource == source,
              onClick = {
                actions.selectMapFeatureSource(source)
                onSourceCollapsedChange(true)
              },
              modifier = Modifier.weight(1f),
              graphic = { MapFeatureSourceCardGraphic(source = source) },
            )
          }
        }
      }
    }
  }
}
