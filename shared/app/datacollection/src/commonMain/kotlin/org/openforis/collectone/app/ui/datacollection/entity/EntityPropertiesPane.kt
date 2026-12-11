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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.EntityPropertyLabels
import org.openforis.collectone.app.domain.model.hasGeometry
import org.openforis.collectone.app.domain.model.whisp.regularDisplayProperties
import org.openforis.collectone.app.domain.model.whisp.whispAnalysis
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_details_basic_info
import org.openforis.collectone.app.resources.app_details_geo_id
import org.openforis.collectone.app.resources.app_details_geometry
import org.openforis.collectone.app.resources.app_details_label
import org.openforis.collectone.app.resources.app_details_layer
import org.openforis.collectone.app.resources.app_details_other_properties
import org.openforis.collectone.app.resources.app_details_show_all_properties
import org.openforis.collectone.app.resources.app_details_show_fewer_properties
import org.openforis.collectone.app.resources.app_details_status
import org.openforis.collectone.app.resources.app_details_survey_data
import org.openforis.collectone.app.ui.common.GeoIdText
import org.openforis.collectone.app.ui.datacollection.EntityDetailsActions
import org.openforis.collectone.app.ui.datacollection.EntityDetailsUiState
import org.openforis.collectone.app.ui.datacollection.media.MediaFieldPreview
import org.openforis.collectone.app.ui.datacollection.media.resolveEntityMediaProperty
import org.openforis.collectone.app.ui.datacollection.propertySyncStatuses
import org.openforis.collectone.app.ui.datacollection.whisp.WhispRiskAnalysisPane
import org.openforis.collectone.app.ui.text.entityGeometrySummaryText
import org.openforis.collectone.app.ui.text.mapLayerDisplayName
import org.openforis.collectone.ui.choice.ChoiceColorPillsRow
import org.openforis.collectone.ui.choice.ChoiceImageRegistry
import org.openforis.collectone.ui.controls.clickable

/**
 * Entity properties pane: all data associated with the entity (its current state), arranged
 * vertically.
 * - [isWeb]: the body of the web card's `Data` tab. Shows the "Show in table" button followed by
 *   any [trailingWebActions] at the bottom, and omits the actions row (QR code and Download PDF
 *   live in the web header's overflow menu), mobile-only field actions (`Navigate` and `Uploads`
 *   links), and the submissions click-through (submissions live in the web card's `History` tab).
 * - On mobile, sync status is shown inline in the header, and the pane ends with a click-through to
 *   the entity's submissions.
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
      EntityDataCollectionLaunchers(
        entityId = entity.id,
        launchers = uiState.formLaunchers,
        onLaunchForm = actions::launchFormForEntity,
        notice = uiState.notice,
      )
    } else {
      EntityActionsRow(uiState = uiState, actions = actions)
    }

    DetailsSectionHeading(stringResource(Res.string.app_details_basic_info))

    if (entity.label.isNotBlank()) {
      DetailsFieldRow(label = stringResource(Res.string.app_details_label), value = entity.label)
    }

    if (entity.hasWorkflowStatus) {
      DetailsFieldRow(label = stringResource(Res.string.app_details_status)) {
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
    }

    DetailsFieldRow(
      label = stringResource(Res.string.app_details_layer),
      value =
        if (entity.hasGeometry) mapLayerDisplayName(entity.datasetName) else entity.datasetName,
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
 * The organizer-defined properties of the entity in two sections:
 * - **Survey data**: the properties a form's question writes, or a stored submission wrote, under
 *   the labels of their questions. On mobile ([isWeb] false) each shows the upload status of the
 *   submission that wrote it.
 * - **Other properties**: the static values the map feature came with (properties no form writes,
 *   such as imported columns), as a compact table of monospace property names and values. Long
 *   tables collapse to [OTHER_PROPERTIES_COLLAPSED_LIMIT] rows with an expand toggle.
 *
 * A section without properties is left out.
 */
@Composable
private fun EntityPropertiesSection(
  uiState: EntityDetailsUiState,
  actions: EntityDetailsActions,
  isWeb: Boolean,
) {
  val entity = uiState.entity
  val properties = entity.regularDisplayProperties
  if (properties.isEmpty()) return
  // Properties are stored under their names, and choice answers as the choices' names: show the
  // labels of the questions and choices behind them instead.
  val labels = remember(uiState.formDefs) { EntityPropertyLabels.of(uiState.formDefs) }
  // The upload status of each property a stored submission wrote.
  val syncStatuses =
    remember(entity.properties, entity.submissions, uiState.formDefs) {
      propertySyncStatuses(entity.properties, entity.submissions, uiState.formDefs)
    }
  // Survey data is what a form's question writes, or what a stored submission did write.
  val (surveyData, rawStaticProperties) =
    remember(properties, labels, syncStatuses) {
      properties.partition { (key, _) -> labels.isWrittenByForm(key) || key in syncStatuses }
    }
  val staticProperties =
    remember(rawStaticProperties) {
      rawStaticProperties.filter { (_, value) -> value.isNotBlank() }
    }

  if (surveyData.isNotEmpty()) {
    DetailsSectionHeading(stringResource(Res.string.app_details_survey_data))
    surveyData.forEach { (key, value) ->
      // The upload status of a value is this device's business: the web console shows none.
      val syncStatus = if (isWeb) null else syncStatuses[key]
      DetailsFieldRow(label = labels.label(key), syncStatus = syncStatus) {
        PropertyValue(key, value, labels, uiState, actions)
      }
    }
  }

  if (staticProperties.isNotEmpty()) {
    var showAll by remember(entity.id) { mutableStateOf(false) }
    val collapsible = staticProperties.size > OTHER_PROPERTIES_COLLAPSED_LIMIT
    val visible =
      if (collapsible && !showAll) {
        staticProperties.take(OTHER_PROPERTIES_COLLAPSED_LIMIT)
      } else {
        staticProperties
      }
    DetailsSectionHeading(stringResource(Res.string.app_details_other_properties))
    DetailsTable {
      visible.forEach { (key, value) ->
        DetailsTableRow(label = key) { PropertyValue(key, value, labels, uiState, actions) }
      }
      if (collapsible) {
        val toggleLabel =
          if (showAll) {
            stringResource(Res.string.app_details_show_fewer_properties)
          } else {
            stringResource(Res.string.app_details_show_all_properties, staticProperties.size)
          }
        Text(
          text = toggleLabel,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
          modifier =
            Modifier.fillMaxWidth()
              .clickable(onClick = { showAll = !showAll })
              .padding(vertical = 4.dp),
        )
      }
    }
  }
}

private const val OTHER_PROPERTIES_COLLAPSED_LIMIT = 8

/**
 * The [value] of the property [key]: a link to the record it references, the colored pills of the
 * choices it names, or its text (the choices' labels for a choice answer).
 */
@Composable
private fun PropertyValue(
  key: String,
  value: String,
  labels: EntityPropertyLabels,
  uiState: EntityDetailsUiState,
  actions: EntityDetailsActions,
) {
  val related = uiState.relatedRecords[value]
  if (related != null) {
    RelatedRecordLink(related = related, onClick = { actions.selectEntity(related.id) })
    return
  }
  val mediaRef =
    remember(value, uiState.entity.submissions) {
      resolveEntityMediaProperty(value = value, submissions = uiState.entity.submissions)
    }
  if (mediaRef != null) {
    MediaFieldPreview(ref = mediaRef)
    return
  }
  val coloredAnswers =
    remember(key, value, uiState.formDefs) {
      ChoiceImageRegistry.resolveChoiceAnswerColors(
        questionName = key,
        answerValue = value,
        formDefs = uiState.formDefs,
      )
    }
  if (coloredAnswers.isNotEmpty()) {
    ChoiceColorPillsRow(items = coloredAnswers)
  } else {
    Text(
      text = labels.value(key, value),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}
