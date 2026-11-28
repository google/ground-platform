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
package org.openforis.collectone.v2.app.domain.model.editor

import org.openforis.collectone.v2.core.sampling.Allocation
import org.openforis.collectone.v2.core.sampling.PlotLayout
import org.openforis.collectone.v2.core.sampling.PlotShape
import org.openforis.collectone.v2.core.sampling.SAMPLING_ENGINE_VERSION
import org.openforis.collectone.v2.core.sampling.SampleDesign
import org.openforis.collectone.v2.core.sampling.SubPlotLayout
import org.openforis.collectone.v2.map.GeometryType

/** Sampling method (mirrors `SamplingDesign.method`). */
enum class SampleMethod {
  SYSTEMATIC_GRID,
  SIMPLE_RANDOM,
  STRATIFIED_RANDOM,
  CLUSTER,
}

/** How stratified plots are split across strata (mirrors `SamplingDesign.allocation`). */
enum class AllocationMode {
  EQUAL,
  PROPORTIONAL,
  CUSTOM,
}

/** Plot geometry (mirrors `SamplingDesign.plot_shape`). */
enum class PlotShapeOption {
  SQUARE,
  CIRCLE,
  POINT,
}

/** Placement of sample points inside each plot (mirrors `SubPlotDesign.mode`). */
enum class SubPlotMode {
  NONE,
  CENTER,
  GRID,
  RANDOM,
}

/** Where sample plots are drawn from. */
sealed interface SampleAreaSource {
  /** All parts of the survey area, as a single unnamed stratum. */
  data object SurveyArea : SampleAreaSource

  /**
   * The polygon features of Map layer [datasetKey], grouped into strata by the value of
   * [stratumProperty] (each feature is its own stratum when blank).
   */
  data class StrataLayer(val datasetKey: String, val stratumProperty: String) : SampleAreaSource
}

/**
 * Client-side mirror of `EntityDatasetDef.generator` (`SamplingDesign`): the engine's
 * [SampleDesign] plus the area it's drawn from and provenance of the last generation.
 *
 * Parameters for every method are kept (flat), so switching methods back and forth doesn't lose
 * values the organizer typed.
 */
data class SampleDesignConfig(
  val method: SampleMethod = SampleMethod.SYSTEMATIC_GRID,
  val areaSource: SampleAreaSource = SampleAreaSource.SurveyArea,
  val gridSpacingM: Double = 500.0,
  /**
   * Whether [gridSpacingM] follows the size of the area (larger areas get wider spacing) instead of
   * a value the organizer chose. Cleared when the spacing is changed by hand.
   */
  val gridSpacingAuto: Boolean = true,
  val count: Int = 50,
  val minDistanceM: Double = 0.0,
  val allocation: AllocationMode = AllocationMode.PROPORTIONAL,
  /** Plots per stratum ID, for [AllocationMode.CUSTOM]. */
  val customCounts: Map<String, Int> = emptyMap(),
  val clusterCount: Int = 10,
  val plotsPerSide: Int = 2,
  val clusterSpacingM: Double = 100.0,
  val plotShape: PlotShapeOption = PlotShapeOption.SQUARE,
  val plotSizeM: Double = 30.0,
  val subPlot: SubPlotMode = SubPlotMode.NONE,
  val subPlotGridN: Int = 3,
  val subPlotSpacingM: Double = 10.0,
  val subPlotRandomCount: Int = 5,
  val shuffle: Boolean = true,
  val seed: Long = 1L,
  /** Provenance of the last generation; `null` until plots have been generated. */
  val lastRun: GenerationRecord? = null,
) {
  /** The engine design for these parameters. */
  fun toSampleDesign(): SampleDesign =
    SampleDesign(
      layout =
        when (method) {
          SampleMethod.SYSTEMATIC_GRID -> PlotLayout.SystematicGrid(gridSpacingM)
          SampleMethod.SIMPLE_RANDOM -> PlotLayout.SimpleRandom(count, minDistanceM)
          SampleMethod.STRATIFIED_RANDOM ->
            PlotLayout.StratifiedRandom(
              totalCount = count,
              allocation =
                when (allocation) {
                  AllocationMode.EQUAL -> Allocation.Equal
                  AllocationMode.PROPORTIONAL -> Allocation.Proportional
                  AllocationMode.CUSTOM -> Allocation.Custom(customCounts)
                },
              minDistanceM = minDistanceM,
            )
          SampleMethod.CLUSTER ->
            PlotLayout.Cluster(clusterCount, plotsPerSide, clusterSpacingM, minDistanceM)
        },
      plotShape =
        when (plotShape) {
          PlotShapeOption.SQUARE -> PlotShape.SQUARE
          PlotShapeOption.CIRCLE -> PlotShape.CIRCLE
          PlotShapeOption.POINT -> PlotShape.POINT
        },
      plotSizeM = plotSizeM,
      subPlot =
        if (plotShape == PlotShapeOption.POINT) {
          SubPlotLayout.None
        } else {
          when (subPlot) {
            SubPlotMode.NONE -> SubPlotLayout.None
            SubPlotMode.CENTER -> SubPlotLayout.Center
            SubPlotMode.GRID -> SubPlotLayout.Grid(subPlotGridN, subPlotSpacingM)
            SubPlotMode.RANDOM -> SubPlotLayout.Random(subPlotRandomCount)
          }
        },
      shuffle = shuffle,
      seed = seed,
    )

  /** These parameters without provenance, for comparing designs. */
  fun withoutProvenance(): SampleDesignConfig = copy(lastRun = null)

  /** Geometry type of the features this design produces. */
  val geometryType: GeometryType
    get() = if (plotShape == PlotShapeOption.POINT) GeometryType.POINT else GeometryType.POLYGON
}

/**
 * Provenance of a generation run (`generated_at`, `input_hash`, `feature_count`, `engine_version`).
 */
data class GenerationRecord(
  val generatedAt: String,
  /** [SampleDesignInputs.hash] of the area and design used. */
  val inputHash: String,
  val featureCount: Int,
  val engineVersion: Int = SAMPLING_ENGINE_VERSION,
)
