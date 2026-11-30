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
package org.openforis.collectone.v2.web.ui.surveyeditor

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.SampleDesignConfig
import org.openforis.collectone.v2.core.sampling.SampleEstimate
import org.openforis.collectone.v2.web.domain.model.editor.DraftSampleGenerationResult
import org.openforis.collectone.v2.web.domain.model.editor.SamplePlotLayers
import org.openforis.collectone.v2.web.domain.model.editor.SamplingAreaResult
import org.openforis.collectone.v2.web.domain.model.editor.SamplingAreas
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.v2.web.domain.model.editor.withNewSeed
import org.openforis.collectone.v2.web.domain.model.editor.withSampleDesign
import org.openforis.collectone.v2.web.domain.usecase.DraftSamplePlotGenerator
import org.openforis.collectone.v2.web.domain.usecase.GenerateSamplePlotsUseCase

/**
 * [SamplePlotActions] of the Survey editor: sample plot layers, their designs, and generating their
 * plots with the session's [generator], whose results it reports as the texts the editor shows.
 */
internal class SurveySamplePlotHandler(
  private val session: SurveyDraftSession,
  private val generateSamplePlots: GenerateSamplePlotsUseCase,
  private val generator: DraftSamplePlotGenerator,
  private val scope: CoroutineScope,
) : SamplePlotActions {
  override fun addSamplePlotsLayer(): String {
    var key = ""
    session.edit {
      val (updated, layerKey) = SamplePlotLayers.newLayer(toDraft())
      setDraft(updated)
      key = layerKey
      section = SurveyEditorSection.Dataset(layerKey)
    }
    return key
  }

  override fun updateSampleDesign(
    key: String,
    transform: (SampleDesignConfig) -> SampleDesignConfig,
  ) = session.updateDataset(key) { it.withSampleDesign(transform) }

  override fun rerollSeed(key: String) = updateSampleDesign(key) { it.withNewSeed() }

  override fun samplingArea(config: SampleDesignConfig): SamplingAreaResult =
    SamplingAreas.samplingArea(config, session.draft.details.surveyArea, session.draft.datasets)

  override fun strataIds(config: SampleDesignConfig): List<String> =
    SamplingAreas.strataIds(config, session.draft.datasets)

  override fun estimateSample(key: String): SampleEstimate? {
    val dataset = session.draft.datasets.firstOrNull { it.key == key } ?: return null
    return generateSamplePlots.estimate(
      dataset,
      session.draft.details.surveyArea,
      session.draft.datasets,
    )
  }

  /**
   * Fingerprint of generated layer [dataset]'s current inputs (area and design), or `null` if the
   * area isn't available. Cached, so calling it on every recomposition is cheap.
   */
  fun currentInputHash(dataset: EntityDataset): String? = generator.currentInputHash(dataset)

  override fun isDesignStale(dataset: EntityDataset): Boolean = generator.isDesignStale(dataset)

  override fun generateSamplePlots(datasetKey: String) {
    scope.launch { generateSample(datasetKey) }
  }

  /**
   * Generates the sample plots of layer [datasetKey] from its design, replacing its features.
   *
   * Plots are produced in chunks; between chunks progress is published in
   * [SurveyEditorUiState.generation]. Features are only replaced once generation succeeds, so
   * cancelling ([cancelGeneration]) or a failure leaves the previous plots untouched. Failures are
   * also reported as a dataset issue until the next attempt.
   */
  suspend fun generateSample(datasetKey: String): SampleGenerationOutcome =
    when (val result = generator.generate(datasetKey)) {
      is DraftSampleGenerationResult.Generated ->
        SampleGenerationOutcome.Generated(result.plotCount)
      DraftSampleGenerationResult.Cancelled -> SampleGenerationOutcome.Cancelled
      is DraftSampleGenerationResult.Failed ->
        SampleGenerationOutcome.Failed(result.failure.toEditorText())
      is DraftSampleGenerationResult.Blocked ->
        SampleGenerationOutcome.Blocked(regenerateBlockedText(result.submissions))
    }

  /** Same as [generateSample]; reads better at call sites that replace existing plots. */
  suspend fun regenerateSample(datasetKey: String): SampleGenerationOutcome =
    generateSample(datasetKey)

  override fun cancelGeneration() = generator.cancel()
}
