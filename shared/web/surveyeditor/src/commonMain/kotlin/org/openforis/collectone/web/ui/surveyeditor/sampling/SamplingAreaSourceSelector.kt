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
package org.openforis.collectone.web.ui.surveyeditor.sampling

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.SampleAreaSource
import org.openforis.collectone.app.domain.model.editor.SampleDesignConfig
import org.openforis.collectone.app.domain.model.editor.SampleMethod
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.app.ui.text.UiText
import org.openforis.collectone.app.ui.text.mapLayerDisplayName
import org.openforis.collectone.app.ui.text.toUiText
import org.openforis.collectone.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.web.domain.model.editor.MapLayerImportPlan
import org.openforis.collectone.web.domain.model.editor.MapLayerImportPreview
import org.openforis.collectone.web.domain.model.editor.SamplingAreas
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_sampling_area
import org.openforis.collectone.web.resources.surveyeditor_sampling_area_deleted_layer
import org.openforis.collectone.web.resources.surveyeditor_sampling_area_strata_from
import org.openforis.collectone.web.resources.surveyeditor_sampling_area_survey_area
import org.openforis.collectone.web.resources.surveyeditor_sampling_choose
import org.openforis.collectone.web.resources.surveyeditor_sampling_strata_file_no_polygons
import org.openforis.collectone.web.resources.surveyeditor_sampling_strata_file_not_polygons
import org.openforis.collectone.web.resources.surveyeditor_sampling_strata_list
import org.openforis.collectone.web.resources.surveyeditor_sampling_stratum_property
import org.openforis.collectone.web.resources.surveyeditor_sampling_upload_strata_file
import org.openforis.collectone.web.ui.common.DropdownSelector
import org.openforis.collectone.web.ui.common.TextFilePickResult
import org.openforis.collectone.web.ui.common.TextFilePicker
import org.openforis.collectone.web.ui.surveyeditor.DatasetActions
import org.openforis.collectone.web.ui.surveyeditor.SurveyDatasetsUiState
import org.openforis.collectone.web.ui.surveyeditor.area.GEOMETRY_FILE_ACCEPT
import org.openforis.collectone.web.ui.text.geoIssueText
import org.openforis.collectone.web.ui.text.resolve

/** Survey area or a polygon Map layer (plus the property that names each stratum). */
@Composable
internal fun AreaSourceSelector(
  uiState: SurveyDatasetsUiState,
  actions: DatasetActions,
  config: SampleDesignConfig,
  allDatasets: List<EntityDataset>,
  update: ((SampleDesignConfig) -> SampleDesignConfig) -> Unit,
  pickTextFile: TextFilePicker,
) {
  val strataLayers = uiState.strataLayers
  val hasStrataSelection =
    strataLayers.isNotEmpty() || config.areaSource is SampleAreaSource.StrataLayer
  if (hasStrataSelection) {
    AreaSourceDropdown(
      strataLayers = strataLayers,
      currentSource = config.areaSource,
      enabled = !uiState.isReadOnly,
      onSelect = { source -> update { it.copy(areaSource = source) } },
    )
  }
  val showStrataUpload = config.method == SampleMethod.STRATIFIED_RANDOM || hasStrataSelection
  if (!uiState.isReadOnly && showStrataUpload) {
    StrataUploadControl(actions = actions, update = update, pickTextFile = pickTextFile)
  }
  val source = config.areaSource as? SampleAreaSource.StrataLayer ?: return
  val layer = strataLayers.firstOrNull { it.key == source.datasetKey } ?: return
  StratumPropertySelector(
    layer = layer,
    source = source,
    config = config,
    allDatasets = allDatasets,
    enabled = !uiState.isReadOnly,
    update = update,
  )
}

@Composable
private fun AreaSourceDropdown(
  strataLayers: List<EntityDataset>,
  currentSource: SampleAreaSource,
  enabled: Boolean,
  onSelect: (SampleAreaSource) -> Unit,
) {
  val currentStrata = currentSource as? SampleAreaSource.StrataLayer
  val options: List<SampleAreaSource> =
    listOf(SampleAreaSource.SurveyArea) +
      strataLayers.map { layer ->
        val property =
          currentStrata?.takeIf { it.datasetKey == layer.key }?.stratumProperty
            ?: layer.labelProperty
        SampleAreaSource.StrataLayer(layer.key, property)
      }
  val surveyAreaLabel = stringResource(Res.string.surveyeditor_sampling_area_survey_area)
  val deletedLayerLabel = stringResource(Res.string.surveyeditor_sampling_area_deleted_layer)
  val strataFromLabels = strataLayers.associate {
    it.key to
      stringResource(
        Res.string.surveyeditor_sampling_area_strata_from,
        mapLayerDisplayName(it.displayName),
      )
  }
  fun labelOf(source: SampleAreaSource): String =
    when (source) {
      SampleAreaSource.SurveyArea -> surveyAreaLabel
      is SampleAreaSource.StrataLayer -> strataFromLabels[source.datasetKey] ?: deletedLayerLabel
    }
  DropdownSelector(
    label = stringResource(Res.string.surveyeditor_sampling_area),
    selectedText = labelOf(currentSource),
    options = options,
    optionText = { labelOf(it) },
    enabled = enabled,
    onSelect = onSelect,
  )
}

@Composable
private fun StrataUploadControl(
  actions: DatasetActions,
  update: ((SampleDesignConfig) -> SampleDesignConfig) -> Unit,
  pickTextFile: TextFilePicker,
) {
  var uploadError by remember { mutableStateOf<UiText?>(null) }
  OutlinedButton(
    onClick = {
      uploadError = null
      pickTextFile(GEOMETRY_FILE_ACCEPT) { result ->
        uploadError = applyPickedStrataFile(result, actions, update)
      }
    },
    modifier = Modifier.fillMaxWidth(),
  ) {
    Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(6.dp))
    Text(stringResource(Res.string.surveyeditor_sampling_upload_strata_file))
  }
  uploadError?.let { msg ->
    Text(
      text = msg.resolve(),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.error,
    )
  }
}

private fun applyPickedStrataFile(
  result: TextFilePickResult,
  actions: DatasetActions,
  update: ((SampleDesignConfig) -> SampleDesignConfig) -> Unit,
): UiText? =
  when (result) {
    is TextFilePickResult.Picked ->
      when (
        val check = checkStrataFile(actions.previewMapLayerImport(result.fileName, result.text))
      ) {
        is StrataFileCheck.Unusable -> check.reason
        is StrataFileCheck.Usable -> {
          val plan = check.plan
          val newKey = actions.importMapLayer(plan, selectAfterImport = false)
          update { it.copy(areaSource = SampleAreaSource.StrataLayer(newKey, plan.labelProperty)) }
          null
        }
      }
    is TextFilePickResult.Failed -> result.message
    TextFilePickResult.Cancelled -> null
  }

@Composable
private fun StratumPropertySelector(
  layer: EntityDataset,
  source: SampleAreaSource.StrataLayer,
  config: SampleDesignConfig,
  allDatasets: List<EntityDataset>,
  enabled: Boolean,
  update: ((SampleDesignConfig) -> SampleDesignConfig) -> Unit,
) {
  DropdownSelector(
    label = stringResource(Res.string.surveyeditor_sampling_stratum_property),
    selectedText =
      layer.property(source.stratumProperty)?.label
        ?: stringResource(Res.string.surveyeditor_sampling_choose),
    options = layer.properties,
    optionText = { it.label },
    enabled = enabled,
    onSelect = { p -> update { it.copy(areaSource = source.copy(stratumProperty = p.name)) } },
  )
  val strata = SamplingAreas.strataIds(config, allDatasets)
  Text(
    pluralStringResource(
      Res.plurals.surveyeditor_sampling_strata_list,
      strata.size,
      strata.size,
      strata.take(5).joinToString(", ") + if (strata.size > 5) ", …" else "",
    ),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

/** What a picked strata file allows: importing its polygons, or nothing, and why. */
internal sealed interface StrataFileCheck {
  data class Usable(val plan: MapLayerImportPlan) : StrataFileCheck

  data class Unusable(val reason: UiText) : StrataFileCheck
}

/** Whether [preview] holds polygons to import as strata, or why it doesn't. */
internal fun checkStrataFile(preview: MapLayerImportPreview): StrataFileCheck {
  val plan = preview.plan
  return when {
    plan == null ->
      StrataFileCheck.Unusable(
        preview.result.issues.firstOrNull()?.let(::geoIssueText)
          ?: Res.string.surveyeditor_sampling_strata_file_no_polygons.toUiText(preview.fileName)
      )
    plan.geometryType != GeometryType.POLYGON ->
      StrataFileCheck.Unusable(Res.string.surveyeditor_sampling_strata_file_not_polygons.toUiText())
    else -> StrataFileCheck.Usable(plan)
  }
}
