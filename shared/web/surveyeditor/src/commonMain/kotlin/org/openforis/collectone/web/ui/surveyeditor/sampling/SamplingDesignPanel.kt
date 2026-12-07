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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.PlotShapeOption
import org.openforis.collectone.app.domain.model.editor.SampleAreaSource
import org.openforis.collectone.app.domain.model.editor.SampleDesignConfig
import org.openforis.collectone.app.domain.model.editor.SampleMethod
import org.openforis.collectone.app.domain.model.editor.SubPlotMode
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.app.domain.model.editor.SurveyAreaGeometry
import org.openforis.collectone.app.ui.text.descriptionRes
import org.openforis.collectone.app.ui.text.labelRes
import org.openforis.collectone.core.forms.ui.controls.Button
import org.openforis.collectone.core.forms.ui.controls.IconButton
import org.openforis.collectone.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.controls.Switch
import org.openforis.collectone.web.domain.model.editor.SampleDesignInputs
import org.openforis.collectone.web.domain.model.editor.SampleGenerationProgress
import org.openforis.collectone.web.domain.model.editor.SamplingAreaResult
import org.openforis.collectone.web.domain.model.editor.SamplingAreas
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_cancel
import org.openforis.collectone.web.resources.surveyeditor_sampling_estimate
import org.openforis.collectone.web.resources.surveyeditor_sampling_estimate_title
import org.openforis.collectone.web.resources.surveyeditor_sampling_estimate_unavailable
import org.openforis.collectone.web.resources.surveyeditor_sampling_generate_failed_title
import org.openforis.collectone.web.resources.surveyeditor_sampling_generating
import org.openforis.collectone.web.resources.surveyeditor_sampling_generating_of_about
import org.openforis.collectone.web.resources.surveyeditor_sampling_in_use_title
import org.openforis.collectone.web.resources.surveyeditor_sampling_large_design_warning
import org.openforis.collectone.web.resources.surveyeditor_sampling_method
import org.openforis.collectone.web.resources.surveyeditor_sampling_method_description
import org.openforis.collectone.web.resources.surveyeditor_sampling_number_of_points
import org.openforis.collectone.web.resources.surveyeditor_sampling_plot_diameter
import org.openforis.collectone.web.resources.surveyeditor_sampling_plot_shape
import org.openforis.collectone.web.resources.surveyeditor_sampling_plot_side
import org.openforis.collectone.web.resources.surveyeditor_sampling_point_spacing
import org.openforis.collectone.web.resources.surveyeditor_sampling_points_per_plot
import org.openforis.collectone.web.resources.surveyeditor_sampling_points_per_side
import org.openforis.collectone.web.resources.surveyeditor_sampling_previewing_plots
import org.openforis.collectone.web.resources.surveyeditor_sampling_random_seed
import org.openforis.collectone.web.resources.surveyeditor_sampling_random_seed_description
import org.openforis.collectone.web.resources.surveyeditor_sampling_reroll_seed
import org.openforis.collectone.web.resources.surveyeditor_sampling_sample_points
import org.openforis.collectone.web.resources.surveyeditor_sampling_sample_points_require_shape
import org.openforis.collectone.web.resources.surveyeditor_sampling_show_preview
import org.openforis.collectone.web.resources.surveyeditor_sampling_shuffle
import org.openforis.collectone.web.resources.surveyeditor_sampling_shuffle_description
import org.openforis.collectone.web.resources.surveyeditor_sampling_stale_body
import org.openforis.collectone.web.resources.surveyeditor_sampling_stale_title
import org.openforis.collectone.web.resources.surveyeditor_sampling_update_preview
import org.openforis.collectone.web.ui.common.TextFilePicker
import org.openforis.collectone.web.ui.common.openPlatformTextFilePicker
import org.openforis.collectone.web.ui.surveyeditor.DatasetActions
import org.openforis.collectone.web.ui.surveyeditor.SamplePlotActions
import org.openforis.collectone.web.ui.surveyeditor.SurveyDatasetsUiState
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorActions
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorUiState
import org.openforis.collectone.web.ui.surveyeditor.area.surveyAreaText
import org.openforis.collectone.web.ui.surveyeditor.toDatasetsUiState
import org.openforis.collectone.web.ui.text.resolve
import org.openforis.collectone.web.ui.text.toEditorText

/** Above this many plots the editor warns that generating and editing may be slow. */
private const val LARGE_DESIGN_PLOTS = 20_000

/**
 * Sample design section of a generated Map layer's settings: area, method and its parameters
 * (progressive disclosure), plot shape, sample points, ordering and seed, a live estimate, and Show
 * / Update preview with progress and Cancel.
 *
 * Shared by the survey editor and the create-survey wizard. Previews only change the working draft;
 * out-of-date designs are regenerated and committed when the draft is saved or published.
 */
@Composable
fun SamplingDesignPanel(
  uiState: SurveyEditorUiState,
  actions: SurveyEditorActions,
  dataset: EntityDataset,
  pickTextFile: TextFilePicker = ::openPlatformTextFilePicker,
) =
  SamplingDesignPanel(
    uiState = uiState.toDatasetsUiState(),
    samplePlotActions = actions,
    datasetActions = actions,
    dataset = dataset,
    pickTextFile = pickTextFile,
  )

@Composable
fun SamplingDesignPanel(
  uiState: SurveyDatasetsUiState,
  samplePlotActions: SamplePlotActions,
  datasetActions: DatasetActions,
  dataset: EntityDataset,
  pickTextFile: TextFilePicker = ::openPlatformTextFilePicker,
) {
  val config = dataset.generator ?: return
  val key = dataset.key
  fun update(transform: (SampleDesignConfig) -> SampleDesignConfig) =
    samplePlotActions.updateSampleDesign(key, transform)

  val progress = uiState.generation?.takeIf { it.datasetKey == key }
  val busy = uiState.generation != null
  val lastRun = config.lastRun
  val hasGeneratedPlots = lastRun != null && dataset.rows.isNotEmpty()
  val allDatasets =
    remember(uiState.datasets, dataset) {
      if (uiState.datasets.any { it.key == key }) uiState.datasets else uiState.datasets + dataset
    }
  val areaResult =
    remember(config.areaSource, uiState.details.surveyArea, allDatasets) {
      SamplingAreas.samplingArea(config, uiState.details.surveyArea, allDatasets)
    }
  val currentHash =
    remember(config.withoutProvenance(), areaResult) {
      (areaResult as? SamplingAreaResult.Ready)?.let { SampleDesignInputs.hash(it.area, config) }
    }
  val stale = lastRun != null && currentHash != lastRun.inputHash
  val blockedReason = uiState.regenerateBlockedReason(dataset)?.resolve()
  val error = uiState.generationError(key)?.resolve()

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    SamplingStatusBanners(stale = stale, blockedReason = blockedReason, error = error)

    AreaSourceSelector(uiState, datasetActions, config, allDatasets, ::update, pickTextFile)
    if (areaResult is SamplingAreaResult.Unavailable) {
      Text(
        areaResult.message.toEditorText().resolve(),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
      )
    }

    SamplingMethodSection(
      areaResult = areaResult,
      allDatasets = allDatasets,
      config = config,
      enabled = !uiState.isReadOnly,
      update = ::update,
    )
    PlotShapeAndSubPlotSection(config = config, enabled = !uiState.isReadOnly, update = ::update)
    ShuffleAndSeedSection(
      config = config,
      isReadOnly = uiState.isReadOnly,
      busy = busy,
      update = ::update,
      onRerollSeed = { samplePlotActions.rerollSeed(key) },
    )
    EstimateLine(uiState, samplePlotActions, dataset, config, areaResult)
    GenerationPreviewSection(
      progress = progress,
      isReadOnly = uiState.isReadOnly,
      busy = busy,
      blockedReason = blockedReason,
      areaReady = areaResult is SamplingAreaResult.Ready,
      hasGeneratedPlots = hasGeneratedPlots,
      lastRunCount = lastRun?.featureCount,
      onGenerate = { samplePlotActions.generateSamplePlots(key) },
      onCancel = samplePlotActions::cancelGeneration,
    )
  }
}

@Composable
private fun SamplingStatusBanners(stale: Boolean, blockedReason: String?, error: String?) {
  if (stale && blockedReason == null) {
    Banner(
      icon = Icons.Outlined.Warning,
      title = stringResource(Res.string.surveyeditor_sampling_stale_title),
      body = stringResource(Res.string.surveyeditor_sampling_stale_body),
      container = MaterialTheme.colorScheme.tertiaryContainer,
      content = MaterialTheme.colorScheme.onTertiaryContainer,
    )
  }
  if (blockedReason != null) {
    Banner(
      icon = Icons.Outlined.Lock,
      title = stringResource(Res.string.surveyeditor_sampling_in_use_title),
      body = blockedReason,
      container = MaterialTheme.colorScheme.surfaceContainerHigh,
      content = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
  if (error != null) {
    Banner(
      icon = Icons.Outlined.Warning,
      title = stringResource(Res.string.surveyeditor_sampling_generate_failed_title),
      body = error,
      container = MaterialTheme.colorScheme.errorContainer,
      content = MaterialTheme.colorScheme.onErrorContainer,
    )
  }
}

@Composable
private fun SamplingMethodSection(
  areaResult: SamplingAreaResult,
  allDatasets: List<EntityDataset>,
  config: SampleDesignConfig,
  enabled: Boolean,
  update: ((SampleDesignConfig) -> SampleDesignConfig) -> Unit,
) {
  ThumbnailSelector(
    label = stringResource(Res.string.surveyeditor_sampling_method),
    options = SampleMethod.entries,
    selected = config.method,
    optionText = { it.cardLabel },
    onSelect = { m -> update { it.copy(method = m) } },
    thumbnail = { m, colors -> drawSampleMethodThumbnail(m, colors) },
    enabled = enabled,
  )
  Text(
    stringResource(
      Res.string.surveyeditor_sampling_method_description,
      stringResource(config.method.labelRes),
      stringResource(config.method.descriptionRes),
    ),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
  MethodParameters(areaResult, allDatasets, config, update, enabled = enabled)
}

@Composable
private fun PlotShapeAndSubPlotSection(
  config: SampleDesignConfig,
  enabled: Boolean,
  update: ((SampleDesignConfig) -> SampleDesignConfig) -> Unit,
) {
  ThumbnailSelector(
    label = stringResource(Res.string.surveyeditor_sampling_plot_shape),
    options = PlotShapeOption.entries,
    selected = config.plotShape,
    optionText = { it.cardLabel },
    onSelect = { s ->
      update {
        it.copy(
          plotShape = s,
          subPlot = if (s == PlotShapeOption.POINT) SubPlotMode.NONE else it.subPlot,
        )
      }
    },
    thumbnail = { s, colors -> drawPlotShapeThumbnail(s, colors) },
    enabled = enabled,
  )
  val isPointPlot = config.plotShape == PlotShapeOption.POINT
  if (!isPointPlot) {
    DecimalField(
      label =
        stringResource(
          if (config.plotShape == PlotShapeOption.CIRCLE) {
            Res.string.surveyeditor_sampling_plot_diameter
          } else {
            Res.string.surveyeditor_sampling_plot_side
          }
        ),
      value = config.plotSizeM,
      min = 1.0,
      enabled = enabled,
      onValue = { v -> update { it.copy(plotSizeM = v) } },
    )
  }
  ThumbnailSelector(
    label = stringResource(Res.string.surveyeditor_sampling_sample_points),
    options = SubPlotMode.entries,
    selected = if (isPointPlot) SubPlotMode.NONE else config.subPlot,
    optionText = { it.cardLabel },
    onSelect = { m -> update { it.copy(subPlot = m) } },
    thumbnail = { m, colors -> drawSubPlotThumbnail(m, config.plotShape, colors) },
    enabled = !isPointPlot && enabled,
    supportingText =
      if (isPointPlot) stringResource(Res.string.surveyeditor_sampling_sample_points_require_shape)
      else null,
  )
  if (!isPointPlot) {
    SubPlotParameters(config = config, enabled = enabled, update = update)
  }
}

@Composable
private fun SubPlotParameters(
  config: SampleDesignConfig,
  enabled: Boolean,
  update: ((SampleDesignConfig) -> SampleDesignConfig) -> Unit,
) {
  when (config.subPlot) {
    SubPlotMode.GRID -> {
      IntegerField(
        label = stringResource(Res.string.surveyeditor_sampling_points_per_side),
        value = config.subPlotGridN.toLong(),
        min = 1,
        max = 10,
        enabled = enabled,
        supportingText =
          pluralStringResource(
            Res.plurals.surveyeditor_sampling_points_per_plot,
            config.subPlotGridN * config.subPlotGridN,
            config.subPlotGridN * config.subPlotGridN,
          ),
        onValue = { v -> update { it.copy(subPlotGridN = v.toInt()) } },
      )
      DecimalField(
        label = stringResource(Res.string.surveyeditor_sampling_point_spacing),
        value = config.subPlotSpacingM,
        min = 0.1,
        enabled = enabled,
        onValue = { v -> update { it.copy(subPlotSpacingM = v) } },
      )
    }
    SubPlotMode.RANDOM ->
      IntegerField(
        label = stringResource(Res.string.surveyeditor_sampling_number_of_points),
        value = config.subPlotRandomCount.toLong(),
        min = 1,
        max = 100,
        enabled = enabled,
        onValue = { v -> update { it.copy(subPlotRandomCount = v.toInt()) } },
      )
    SubPlotMode.NONE,
    SubPlotMode.CENTER -> Unit
  }
}

@Composable
private fun ShuffleAndSeedSection(
  config: SampleDesignConfig,
  isReadOnly: Boolean,
  busy: Boolean,
  update: ((SampleDesignConfig) -> SampleDesignConfig) -> Unit,
  onRerollSeed: () -> Unit,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        stringResource(Res.string.surveyeditor_sampling_shuffle),
        style = MaterialTheme.typography.bodyMedium,
      )
      Text(
        stringResource(Res.string.surveyeditor_sampling_shuffle_description),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = config.shuffle,
      enabled = !isReadOnly,
      onCheckedChange = { v -> update { it.copy(shuffle = v) } },
    )
  }
  Row(verticalAlignment = Alignment.CenterVertically) {
    IntegerField(
      label = stringResource(Res.string.surveyeditor_sampling_random_seed),
      value = config.seed,
      min = 0,
      enabled = !isReadOnly,
      supportingText = stringResource(Res.string.surveyeditor_sampling_random_seed_description),
      onValue = { v -> update { it.copy(seed = v) } },
      modifier = Modifier.weight(1f),
    )
    if (!isReadOnly) {
      IconButton(onClick = onRerollSeed, enabled = !busy) {
        Icon(
          Icons.Outlined.Casino,
          contentDescription = stringResource(Res.string.surveyeditor_sampling_reroll_seed),
        )
      }
    }
  }
}

@Composable
private fun GenerationPreviewSection(
  progress: SampleGenerationProgress?,
  isReadOnly: Boolean,
  busy: Boolean,
  blockedReason: String?,
  areaReady: Boolean,
  hasGeneratedPlots: Boolean,
  lastRunCount: Int?,
  onGenerate: () -> Unit,
  onCancel: () -> Unit,
) {
  if (progress != null) {
    val fraction = progress.fraction
    if (fraction != null) {
      LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
    } else {
      LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
      val plotsSoFar = SurveyAreaGeometry.groupThousands(progress.plotsSoFar.toLong())
      Text(
        if (progress.expectedPlots > 0) {
          pluralStringResource(
            Res.plurals.surveyeditor_sampling_generating_of_about,
            progress.expectedPlots,
            plotsSoFar,
            SurveyAreaGeometry.groupThousands(progress.expectedPlots.toLong()),
          )
        } else {
          pluralStringResource(
            Res.plurals.surveyeditor_sampling_generating,
            progress.plotsSoFar,
            plotsSoFar,
          )
        },
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.weight(1f),
      )
      OutlinedButton(onClick = onCancel) { Text(stringResource(Res.string.surveyeditor_cancel)) }
    }
  } else if (!isReadOnly) {
    Button(
      onClick = onGenerate,
      enabled = !busy && blockedReason == null && areaReady,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(
        stringResource(
          if (hasGeneratedPlots) Res.string.surveyeditor_sampling_update_preview
          else Res.string.surveyeditor_sampling_show_preview
        )
      )
    }
  }
  if (lastRunCount != null && hasGeneratedPlots) {
    Text(
      pluralStringResource(
        Res.plurals.surveyeditor_sampling_previewing_plots,
        lastRunCount,
        SurveyAreaGeometry.groupThousands(lastRunCount.toLong()),
      ),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun EstimateLine(
  uiState: SurveyDatasetsUiState,
  actions: SamplePlotActions,
  dataset: EntityDataset,
  config: SampleDesignConfig,
  areaResult: SamplingAreaResult,
) {
  if (areaResult !is SamplingAreaResult.Ready) return
  // Recompute only when the design or the area itself changes, not on every edit elsewhere.
  val areaRef: Any? =
    when (val source = config.areaSource) {
      SampleAreaSource.SurveyArea -> uiState.details.surveyArea
      is SampleAreaSource.StrataLayer ->
        uiState.datasets.firstOrNull { it.key == source.datasetKey }?.rows
    }
  val estimate =
    remember(config.withoutProvenance(), areaRef) { actions.estimateSample(dataset.key) }
  val text =
    if (estimate == null) {
      stringResource(Res.string.surveyeditor_sampling_estimate_unavailable)
    } else {
      pluralStringResource(
        Res.plurals.surveyeditor_sampling_estimate,
        estimate.estimatedPlotCount,
        surveyAreaText(estimate.areaHa * 10_000).resolve(),
        SurveyAreaGeometry.groupThousands(estimate.estimatedPlotCount.toLong()),
      )
    }
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = MaterialTheme.shapes.small,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        stringResource(Res.string.surveyeditor_sampling_estimate_title),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
      )
      Text(text, style = MaterialTheme.typography.bodySmall)
      if ((estimate?.estimatedPlotCount ?: 0) > LARGE_DESIGN_PLOTS) {
        Text(
          stringResource(Res.string.surveyeditor_sampling_large_design_warning),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }
    }
  }
}

@Composable
private fun Banner(
  icon: ImageVector,
  title: String,
  body: String,
  container: Color,
  content: Color,
) {
  Surface(
    color = container,
    contentColor = content,
    shape = MaterialTheme.shapes.small,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
      Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(8.dp))
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(body, style = MaterialTheme.typography.bodySmall)
      }
    }
  }
}
