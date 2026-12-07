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
package org.openforis.collectone.web.domain.usecase

import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.yield
import org.openforis.collectone.app.domain.model.DomainMessage
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.GenerationRecord
import org.openforis.collectone.app.domain.model.editor.SampleDesignConfig
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.app.domain.model.editor.derivation.SamplePlotDatasets
import org.openforis.collectone.app.domain.model.editor.isoUtc
import org.openforis.collectone.app.domain.model.message
import org.openforis.collectone.core.sampling.GeneratedPlot
import org.openforis.collectone.core.sampling.SampleDesign
import org.openforis.collectone.core.sampling.SampleEstimate
import org.openforis.collectone.core.sampling.SamplingArea
import org.openforis.collectone.core.sampling.SamplingEngine
import org.openforis.collectone.core.sampling.SamplingException
import org.openforis.collectone.web.domain.model.editor.SampleDesignInputs
import org.openforis.collectone.web.domain.model.editor.SamplePlotRows
import org.openforis.collectone.web.domain.model.editor.SamplingAreaResult
import org.openforis.collectone.web.domain.model.editor.SamplingAreas
import org.openforis.collectone.web.domain.model.editor.SamplingMessage

/**
 * Generates the sample plots of a generated Map layer from its sample design with a
 * [SamplingEngine] (by default [SamplingEngine.Default], resolved on first use).
 *
 * Plots are produced in chunks; between chunks [onProgress] is called and [yieldBetweenChunks]
 * runs, so single-threaded platforms (WasmJS) stay responsive. Cancelling the calling coroutine
 * stops generation at the next chunk boundary with a [CancellationException].
 */
class GenerateSamplePlotsUseCase(
  samplingEngine: SamplingEngine? = null,
  private val yieldBetweenChunks: suspend () -> Unit = { yield() },
  /** Dates each run ([GenerationRecord.generatedAt]). */
  private val clock: Clock = Clock.System,
) {
  private val engine: SamplingEngine by lazy { samplingEngine ?: SamplingEngine.Default }

  /** Outcome of [invoke]. */
  sealed interface Result {
    /** [dataset] with its new plots as rows and the run recorded in its design. */
    data class Generated(val dataset: EntityDataset, val plotCount: Int) : Result

    /** The design couldn't be generated; the layer's existing plots should be kept. */
    sealed interface Failure : Result

    /** Generation failed for the reason [message]. */
    data class Failed(val message: DomainMessage) : Failure

    /** The sampling engine can't satisfy the design, as its [explanation] (a sentence) says. */
    data class DesignRejected(val explanation: String) : Failure
  }

  /** The area the design of [dataset] draws plots from, if it's available. */
  fun samplingArea(
    config: SampleDesignConfig,
    surveyArea: SurveyArea?,
    datasets: List<EntityDataset>,
  ): SamplingAreaResult = SamplingAreas.samplingArea(config, surveyArea, datasets)

  /**
   * Live estimate (area and approximate plot count) for generated layer [dataset], or `null` if the
   * area isn't available or the engine rejects the design's parameters.
   */
  fun estimate(
    dataset: EntityDataset,
    surveyArea: SurveyArea?,
    datasets: List<EntityDataset>,
  ): SampleEstimate? {
    val config = dataset.generator ?: return null
    val area = readyArea(config, surveyArea, datasets) ?: return null
    return try {
      engine.estimate(area, config.toSampleDesign())
    } catch (ignored: IllegalArgumentException) {
      // The engine rejected the parameters: there is no estimate to show.
      null
    }
  }

  /**
   * Fingerprint of generated layer [dataset]'s current inputs (area and design), or `null` if the
   * area isn't available.
   */
  fun inputHash(
    dataset: EntityDataset,
    surveyArea: SurveyArea?,
    datasets: List<EntityDataset>,
  ): String? {
    val config = dataset.generator ?: return null
    val area = readyArea(config, surveyArea, datasets) ?: return null
    return SampleDesignInputs.hash(area, config)
  }

  /**
   * Generates the plots of [dataset] (a generated Map layer of a survey with [surveyArea] and
   * [datasets]), reporting `(plotsSoFar, expectedPlots)` to [onProgress].
   */
  suspend operator fun invoke(
    dataset: EntityDataset,
    surveyArea: SurveyArea?,
    datasets: List<EntityDataset>,
    onProgress: (plotsSoFar: Int, expectedPlots: Int) -> Unit = { _, _ -> },
  ): Result {
    val config = dataset.generator ?: return Result.Failed(SamplingMessage.NO_DESIGN.message())
    return when (val result = samplingArea(config, surveyArea, datasets)) {
      is SamplingAreaResult.Unavailable -> Result.Failed(result.message)
      is SamplingAreaResult.Ready -> generateInArea(dataset, config, result.area, onProgress)
    }
  }

  private suspend fun generateInArea(
    dataset: EntityDataset,
    config: SampleDesignConfig,
    area: SamplingArea,
    onProgress: (plotsSoFar: Int, expectedPlots: Int) -> Unit,
  ): Result {
    val design = config.toSampleDesign()
    val inputHash = SampleDesignInputs.hash(area, config)
    return try {
      val plots = collectPlots(area, design, onProgress)
      buildGeneratedResult(dataset, config, inputHash, plots)
    } catch (e: CancellationException) {
      throw e
    } catch (e: SamplingException) {
      samplingFailure(e)
    } catch (e: IllegalArgumentException) {
      unexpectedFailure(e)
    } catch (e: IllegalStateException) {
      unexpectedFailure(e)
    }
  }

  private fun buildGeneratedResult(
    dataset: EntityDataset,
    config: SampleDesignConfig,
    inputHash: String,
    plots: List<GeneratedPlot>,
  ): Result =
    if (plots.isEmpty()) {
      Result.Failed(SamplingMessage.NO_PLOTS_FIT.message())
    } else {
      val generated =
        dataset.copy(
          rows = SamplePlotRows.toRows(dataset.key, plots, previous = dataset.rows),
          geometryType = config.geometryType,
          generator =
            config.copy(lastRun = GenerationRecord(isoUtc(clock.now()), inputHash, plots.size)),
        )
      Result.Generated(SamplePlotDatasets.normalizeSamplePlotDataset(generated), plots.size)
    }

  private suspend fun collectPlots(
    area: SamplingArea,
    design: SampleDesign,
    onProgress: (plotsSoFar: Int, expectedPlots: Int) -> Unit,
  ): List<GeneratedPlot> {
    // Any other failure of the estimate is reported like a failure to generate, by the caller.
    val expected =
      try {
        engine.estimate(area, design).estimatedPlotCount
      } catch (ignored: IllegalArgumentException) {
        0
      }
    val plots = ArrayList<GeneratedPlot>()
    onProgress(0, expected)
    yieldBetweenChunks()
    val chunks = engine.generateChunks(area, design).iterator()
    while (true) {
      currentCoroutineContext().ensureActive()
      if (!chunks.hasNext()) break
      plots.addAll(chunks.next())
      onProgress(plots.size, expected)
      yieldBetweenChunks()
    }
    currentCoroutineContext().ensureActive()
    return plots
  }

  private fun samplingFailure(e: SamplingException): Result.Failure {
    // The design can't be satisfied (e.g. too many plots, or they can't fit that far apart).
    val message = e.message.orEmpty()
    return when {
      message.isBlank() -> Result.Failed(SamplingMessage.CANT_GENERATE_DESIGN.message())
      message.endsWith('.') -> Result.DesignRejected(message)
      else -> Result.DesignRejected("$message.")
    }
  }

  private fun unexpectedFailure(e: Exception): Result.Failed =
    Result.Failed(
      e.message
        ?.takeIf { it.isNotBlank() }
        ?.let { SamplingMessage.GENERATE_FAILED_WITH_REASON.message(it) }
        ?: SamplingMessage.GENERATE_FAILED.message()
    )

  private fun readyArea(
    config: SampleDesignConfig,
    surveyArea: SurveyArea?,
    datasets: List<EntityDataset>,
  ): SamplingArea? = (samplingArea(config, surveyArea, datasets) as? SamplingAreaResult.Ready)?.area
}
