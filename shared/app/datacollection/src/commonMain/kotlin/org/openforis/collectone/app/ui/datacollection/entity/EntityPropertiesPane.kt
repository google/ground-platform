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
package org.openforis.collectone.app.ui.datacollection.entity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.whisp.regularDisplayProperties
import org.openforis.collectone.app.domain.model.whisp.whispAnalysis
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_details_geo_id
import org.openforis.collectone.app.resources.app_details_geometry
import org.openforis.collectone.app.resources.app_details_layer
import org.openforis.collectone.app.resources.app_details_properties
import org.openforis.collectone.app.ui.common.GeoIdText
import org.openforis.collectone.app.ui.datacollection.EntityDetailsActions
import org.openforis.collectone.app.ui.datacollection.EntityDetailsUiState
import org.openforis.collectone.app.ui.datacollection.EntityPropertyLabels
import org.openforis.collectone.app.ui.datacollection.propertySyncStatuses
import org.openforis.collectone.app.ui.datacollection.whisp.WhispRiskAnalysisPane
import org.openforis.collectone.app.ui.text.entityGeometrySummaryText
import org.openforis.collectone.core.forms.ui.choice.ChoiceColorPillsRow
import org.openforis.collectone.core.forms.ui.choice.ChoiceImageRegistry

/**
 * Entity properties pane: all data associated with the entity (its current state), arranged
 * vertically.
 * - [isWeb]: the body of the web card's `Data` tab. Starts with a compact status chip (the web
 *   header omits it), shows the "Show in table" button followed by any [trailingWebActions] at the
 *   bottom, and omits the actions row (QR code and Download PDF live in the web header's overflow
 *   menu), mobile-only field actions (`Navigate`, data collection launchers, and `Uploads` links),
 *   and the submissions click-through (submissions live in the web card's `History` tab).
 * - On mobile, status and sync status are chips in the header, and the pane ends with a
 *   click-through to the entity's submissions.
 */
@Composable
fun EntityPropertiesPane(
  uiState: EntityDetailsUiState,
  actions: EntityDetailsActions,
  isWeb: Boolean,
  trailingWebActions: @Composable () -> Unit = {},
) {
  val entity = uiState.entity
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    if (isWeb) {
      EntityStatusChip(entity = entity, compact = true)
      EntityDataCollectionLaunchers(
        entityId = entity.id,
        launchers = uiState.formLaunchers,
        onLaunchForm = actions::launchFormForEntity,
        notice = uiState.notice,
      )
    } else {
      if (entity.hasWorkflowStatus) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          EntityStatusBalloon(entity = entity, size = 20.dp)
          if (entity.workflowStatus.isNotEmpty()) {
            Text(
              text = entity.workflowStatus,
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
      EntityActionsRow(uiState = uiState, actions = actions)
    }

    DetailsFieldRow(
      label = stringResource(Res.string.app_details_layer),
      value = entity.datasetName,
    )
    DetailsFieldRow(
      label = stringResource(Res.string.app_details_geometry),
      value = entityGeometrySummaryText(entity, uiState.unitSystem).resolve(),
    )
    DetailsFieldRow(label = stringResource(Res.string.app_details_geo_id)) {
      GeoIdText(
        entity = entity,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }

    EntityPropertiesSection(uiState = uiState, actions = actions, isWeb = isWeb)

    if (!isWeb) {
      val whispAnalysis = remember(entity.properties) { entity.whispAnalysis }
      if (whispAnalysis != null) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        WhispRiskAnalysisPane(analysis = whispAnalysis)
      }
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      EntitySubmissionsLink(
        uiState = uiState,
        onClick = { actions.showEntitySubmissions() },
      )
    }

    if (isWeb) {
      EntityWebFooterActions(
        onShowInTable = { actions.showDatasetInTable(entity.datasetId) },
        trailingWebActions = trailingWebActions,
      )
    }
  }
}

/**
 * The organizer-defined properties of the entity, under their heading. On mobile ([isWeb] false),
 * properties written by a form submission show that submission's upload status.
 */
@Composable
private fun EntityPropertiesSection(
  uiState: EntityDetailsUiState,
  actions: EntityDetailsActions,
  isWeb: Boolean,
) {
  val entity = uiState.entity
  val properties = entity.regularDisplayProperties
  if (properties.isNotEmpty()) {
    DetailsSectionHeading(stringResource(Res.string.app_details_properties))
    // On mobile, properties written by a form submission show that submission's upload status.
    val syncStatuses =
      remember(isWeb, entity.properties, entity.submissions, uiState.formDefs) {
        if (isWeb) {
          emptyMap()
        } else {
          propertySyncStatuses(entity.properties, entity.submissions, uiState.formDefs)
        }
      }
    // Properties are stored under their names, and choice answers as the choices' names: show the
    // labels of the questions and choices behind them instead.
    val labels = remember(uiState.formDefs) { EntityPropertyLabels.of(uiState.formDefs) }
    properties.forEach { (key, value) ->
      val label = labels.label(key)
      val syncStatus = syncStatuses[key]
      val related = uiState.relatedRecords[value]
      if (related != null) {
        DetailsFieldRow(label = label, syncStatus = syncStatus) {
          RelatedRecordLink(related = related, onClick = { actions.selectEntity(related.id) })
        }
      } else {
        val coloredAnswers =
          remember(key, value, uiState.formDefs) {
            ChoiceImageRegistry.resolveChoiceAnswerColors(
              questionName = key,
              answerValue = value,
              formDefs = uiState.formDefs,
            )
          }
        if (coloredAnswers.isNotEmpty()) {
          DetailsFieldRow(label = label, syncStatus = syncStatus) {
            ChoiceColorPillsRow(items = coloredAnswers)
          }
        } else {
          DetailsFieldRow(label = label, value = labels.value(key, value), syncStatus = syncStatus)
        }
      }
    }
  }
}
