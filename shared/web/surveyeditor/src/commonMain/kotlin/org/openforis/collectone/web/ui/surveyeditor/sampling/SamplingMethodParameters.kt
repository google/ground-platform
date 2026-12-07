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

import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.AllocationMode
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.SampleAreaSource
import org.openforis.collectone.app.domain.model.editor.SampleDesignConfig
import org.openforis.collectone.app.domain.model.editor.SampleMethod
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.app.ui.text.labelRes
import org.openforis.collectone.core.forms.ui.controls.TextButton
import org.openforis.collectone.web.domain.model.editor.SamplingAreaResult
import org.openforis.collectone.web.domain.model.editor.SamplingAreas
import org.openforis.collectone.web.domain.model.editor.SuggestedGridSpacing
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_sampling_allocation
import org.openforis.collectone.web.resources.surveyeditor_sampling_cluster_spacing
import org.openforis.collectone.web.resources.surveyeditor_sampling_grid_spacing
import org.openforis.collectone.web.resources.surveyeditor_sampling_grid_spacing_auto_description
import org.openforis.collectone.web.resources.surveyeditor_sampling_grid_spacing_description
import org.openforis.collectone.web.resources.surveyeditor_sampling_match_area_size
import org.openforis.collectone.web.resources.surveyeditor_sampling_min_distance
import org.openforis.collectone.web.resources.surveyeditor_sampling_more_strata
import org.openforis.collectone.web.resources.surveyeditor_sampling_number_of_clusters
import org.openforis.collectone.web.resources.surveyeditor_sampling_number_of_plots
import org.openforis.collectone.web.resources.surveyeditor_sampling_plots_in_stratum
import org.openforis.collectone.web.resources.surveyeditor_sampling_plots_in_survey_area
import org.openforis.collectone.web.resources.surveyeditor_sampling_plots_per_cluster
import org.openforis.collectone.web.resources.surveyeditor_sampling_plots_per_side
import org.openforis.collectone.web.resources.surveyeditor_sampling_survey_area_one_stratum
import org.openforis.collectone.web.resources.surveyeditor_sampling_total_plots
import org.openforis.collectone.web.ui.common.DropdownSelector

/** Custom allocations list at most this many strata; the rest keep their current counts. */
private const val MAX_CUSTOM_STRATA_SHOWN = 30

@Composable
internal fun MethodParameters(
  areaResult: SamplingAreaResult,
  allDatasets: List<EntityDataset>,
  config: SampleDesignConfig,
  update: ((SampleDesignConfig) -> SampleDesignConfig) -> Unit,
  enabled: Boolean = true,
) {
  when (config.method) {
    SampleMethod.SYSTEMATIC_GRID -> SystematicGridParameters(areaResult, config, update, enabled)
    SampleMethod.SIMPLE_RANDOM -> {
      IntegerField(
        label = stringResource(Res.string.surveyeditor_sampling_number_of_plots),
        value = config.count.toLong(),
        min = 1,
        enabled = enabled,
        onValue = { v -> update { it.copy(count = v.toInt()) } },
      )
      MinDistanceField(config, enabled, update)
    }
    SampleMethod.STRATIFIED_RANDOM ->
      StratifiedRandomParameters(allDatasets, config, update, enabled)
    SampleMethod.CLUSTER -> ClusterParameters(config, update, enabled)
  }
}

@Composable
private fun MinDistanceField(
  config: SampleDesignConfig,
  enabled: Boolean,
  update: ((SampleDesignConfig) -> SampleDesignConfig) -> Unit,
) {
  DecimalField(
    label = stringResource(Res.string.surveyeditor_sampling_min_distance),
    value = config.minDistanceM,
    min = 0.0,
    enabled = enabled,
    onValue = { v -> update { it.copy(minDistanceM = v) } },
  )
}

@Composable
private fun SystematicGridParameters(
  areaResult: SamplingAreaResult,
  config: SampleDesignConfig,
  update: ((SampleDesignConfig) -> SampleDesignConfig) -> Unit,
  enabled: Boolean,
) {
  val suggested =
    (areaResult as? SamplingAreaResult.Ready)?.let { SuggestedGridSpacing.forArea(it.area) }
  DecimalField(
    label = stringResource(Res.string.surveyeditor_sampling_grid_spacing),
    value = config.gridSpacingM,
    min = 1.0,
    enabled = enabled,
    supportingText =
      if (config.gridSpacingAuto && suggested != null) {
        stringResource(
          Res.string.surveyeditor_sampling_grid_spacing_auto_description,
          SuggestedGridSpacing.TARGET_PLOTS,
        )
      } else {
        stringResource(Res.string.surveyeditor_sampling_grid_spacing_description)
      },
    onValue = { v -> update { it.copy(gridSpacingM = v) } },
  )
  val canEditManualSpacing = enabled && !config.gridSpacingAuto
  if (canEditManualSpacing && suggested != null && suggested != config.gridSpacingM) {
    TextButton(onClick = { update { it.copy(gridSpacingAuto = true) } }) {
      Text(
        stringResource(Res.string.surveyeditor_sampling_match_area_size, formatNumber(suggested))
      )
    }
  }
}

@Composable
private fun StratifiedRandomParameters(
  allDatasets: List<EntityDataset>,
  config: SampleDesignConfig,
  update: ((SampleDesignConfig) -> SampleDesignConfig) -> Unit,
  enabled: Boolean,
) {
  if (config.areaSource == SampleAreaSource.SurveyArea) {
    Text(
      stringResource(Res.string.surveyeditor_sampling_survey_area_one_stratum),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
  DropdownSelector(
    label = stringResource(Res.string.surveyeditor_sampling_allocation),
    selectedText = stringResource(config.allocation.labelRes),
    options = AllocationMode.entries,
    optionText = { stringResource(it.labelRes) },
    enabled = enabled,
    onSelect = { a -> update { it.copy(allocation = a) } },
  )
  if (config.allocation == AllocationMode.CUSTOM) {
    CustomStrataAllocationFields(allDatasets, config, update, enabled)
  } else {
    IntegerField(
      label = stringResource(Res.string.surveyeditor_sampling_total_plots),
      value = config.count.toLong(),
      min = 1,
      enabled = enabled,
      onValue = { v -> update { it.copy(count = v.toInt()) } },
    )
  }
  MinDistanceField(config, enabled, update)
}

@Composable
private fun CustomStrataAllocationFields(
  allDatasets: List<EntityDataset>,
  config: SampleDesignConfig,
  update: ((SampleDesignConfig) -> SampleDesignConfig) -> Unit,
  enabled: Boolean,
) {
  val strata = SamplingAreas.strataIds(config, allDatasets).ifEmpty { listOf("") }
  strata.take(MAX_CUSTOM_STRATA_SHOWN).forEach { id ->
    IntegerField(
      label =
        if (id.isBlank()) {
          stringResource(Res.string.surveyeditor_sampling_plots_in_survey_area)
        } else {
          stringResource(Res.string.surveyeditor_sampling_plots_in_stratum, id)
        },
      value = (config.customCounts[id] ?: 0).toLong(),
      min = 0,
      enabled = enabled,
      onValue = { v -> update { it.copy(customCounts = it.customCounts + (id to v.toInt())) } },
    )
  }
  if (strata.size > MAX_CUSTOM_STRATA_SHOWN) {
    Text(
      pluralStringResource(
        Res.plurals.surveyeditor_sampling_more_strata,
        strata.size - MAX_CUSTOM_STRATA_SHOWN,
        strata.size - MAX_CUSTOM_STRATA_SHOWN,
      ),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun ClusterParameters(
  config: SampleDesignConfig,
  update: ((SampleDesignConfig) -> SampleDesignConfig) -> Unit,
  enabled: Boolean,
) {
  IntegerField(
    label = stringResource(Res.string.surveyeditor_sampling_number_of_clusters),
    value = config.clusterCount.toLong(),
    min = 1,
    enabled = enabled,
    onValue = { v -> update { it.copy(clusterCount = v.toInt()) } },
  )
  IntegerField(
    label = stringResource(Res.string.surveyeditor_sampling_plots_per_side),
    value = config.plotsPerSide.toLong(),
    min = 1,
    max = 20,
    enabled = enabled,
    supportingText =
      pluralStringResource(
        Res.plurals.surveyeditor_sampling_plots_per_cluster,
        config.plotsPerSide * config.plotsPerSide,
        config.plotsPerSide * config.plotsPerSide,
      ),
    onValue = { v -> update { it.copy(plotsPerSide = v.toInt()) } },
  )
  DecimalField(
    label = stringResource(Res.string.surveyeditor_sampling_cluster_spacing),
    value = config.clusterSpacingM,
    min = 1.0,
    enabled = enabled,
    onValue = { v -> update { it.copy(clusterSpacingM = v) } },
  )
  MinDistanceField(config, enabled, update)
}
