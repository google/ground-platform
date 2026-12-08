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
package org.openforis.collectone.core.sampling

import kotlin.math.max
import kotlin.math.min
import org.openforis.collectone.core.geo.Wgs84

/** Thrown by [SamplingEngine.generateChunks] when the design cannot be satisfied. */
public class SamplingException(message: String) : RuntimeException(message)

/**
 * Default [SamplingEngine] (engine version [SAMPLING_ENGINE_VERSION]).
 *
 * Generation runs in two phases:
 * 1. **Placement**: plot centers are chosen in a Lambert azimuthal equal-area projection centered
 *    on the area (so a uniform density in projected meters is uniform on the ground), inverse-
 *    projected, quantized to 1e-7° and tested for containment in lat/lng. A plot belongs to the
 *    first stratum whose ring contains its center.
 * 2. **Materialization**: plot IDs, visiting order, inclusion weights, boundaries and sub-plot
 *    samples are derived per plot from the placement, so [generateChunks] can emit plots lazily.
 *
 * All randomness comes from [SplitMix64] streams derived from [SampleDesign.seed], one stream per
 * purpose (grid origin, random placement, each stratum keyed by its ID, shuffle, and each plot's
 * sub-plot points keyed by plot ID), so changing one part of a design doesn't reshuffle the rest.
 * Containment is decided for the plot center; boundaries of edge plots may extend past the area.
 */
public object DefaultSamplingEngine : SamplingEngine {
  /** Upper bound on plots per design, to fail fast on accidental country-wide 1 m grids. */
  public const val MAX_PLOTS: Int = 1_000_000

  /** Max sub-plot samples per plot (larger designs should use a separate point layer). */
  public const val MAX_SAMPLES_PER_PLOT: Int = 100

  /** Rejection sampling gives up after this many attempts per requested plot. */
  public const val MAX_ATTEMPTS_PER_PLOT: Int = 200

  /** Number of vertices of a circular plot boundary (plus the repeated closing vertex). */
  public const val CIRCLE_VERTICES: Int = 24

  internal const val STREAM_SUBPLOT = 6L

  internal const val CHECK_INTERVAL = 256

  /** Deterministic per-plot RNG seed used by [PlotGeometry.subPlotSamples] for [plotId]. */
  public fun subPlotSeed(designSeed: Long, plotId: String): Long =
    SplitMix64.derive(SplitMix64.derive(designSeed, STREAM_SUBPLOT), plotId)

  override fun estimate(area: SamplingArea, design: SampleDesign): SampleEstimate {
    val areaHa = area.strata.sumOf { ringAreaHa(it.ring) }
    val count =
      when (val layout = design.layout) {
        is PlotLayout.SystematicGrid ->
          if (layout.spacingM > 0) {
            (areaHa * 10_000 / (layout.spacingM * layout.spacingM))
              .coerceAtMost(Int.MAX_VALUE.toDouble())
              .toInt()
          } else 0
        is PlotLayout.SimpleRandom -> layout.count
        is PlotLayout.StratifiedRandom ->
          when (val allocation = layout.allocation) {
            is Allocation.Custom -> {
              val ids = area.strata.map { it.id }.toSet()
              allocation.countsByStratum.filterKeys { it in ids }.values.sum()
            }
            else -> layout.totalCount
          }
        is PlotLayout.Cluster -> layout.clusterCount * layout.plotsPerSide * layout.plotsPerSide
      }
    return SampleEstimate(areaHa = areaHa, estimatedPlotCount = max(0, count))
  }

  override fun generate(
    area: SamplingArea,
    design: SampleDesign,
    onProgress: (Double) -> Unit,
    isCancelled: () -> Boolean,
  ): SamplingResult =
    when (
      val p =
        PlotPlacementStrategies.place(
          area,
          design,
          { onProgress(it * PLACEMENT_SHARE) },
          isCancelled,
        )
    ) {
      is PlotPlacementStrategies.PlaceOutcome.Placed ->
        materializePlots(p.placement, onProgress, isCancelled)
      is PlotPlacementStrategies.PlaceOutcome.Failed -> SamplingResult.Failure(p.message)
      PlotPlacementStrategies.PlaceOutcome.Cancelled -> SamplingResult.Cancelled
    }

  private fun materializePlots(
    placement: Placement,
    onProgress: (Double) -> Unit,
    isCancelled: () -> Boolean,
  ): SamplingResult {
    val n = placement.size
    val plots = ArrayList<GeneratedPlot>(n)
    for (i in 0 until n) {
      if (i % CHECK_INTERVAL == 0) {
        if (isCancelled()) return SamplingResult.Cancelled
        onProgress(PLACEMENT_SHARE + (1 - PLACEMENT_SHARE) * i / n)
      }
      plots.add(placement.materialize(i))
    }
    onProgress(1.0)
    return SamplingResult.Success(plots)
  }

  override fun generateChunks(
    area: SamplingArea,
    design: SampleDesign,
    chunkSize: Int,
  ): Sequence<List<GeneratedPlot>> {
    require(chunkSize > 0) { "chunkSize must be positive" }
    return sequence {
      val placement =
        when (val p = PlotPlacementStrategies.place(area, design, {}, { false })) {
          is PlotPlacementStrategies.PlaceOutcome.Placed -> p.placement
          is PlotPlacementStrategies.PlaceOutcome.Failed -> throw SamplingException(p.message)
          PlotPlacementStrategies.PlaceOutcome.Cancelled -> return@sequence
        }
      var start = 0
      while (start < placement.size) {
        val end = min(placement.size, start + chunkSize)
        yield(List(end - start) { placement.materialize(start + it) })
        start = end
      }
    }
  }

  private const val PLACEMENT_SHARE = 0.6

  private fun ringAreaHa(ring: Ring): Double {
    val lats = DoubleArray(ring.size) { ring[it].lat }
    val lngs = DoubleArray(ring.size) { ring[it].lng }
    return Wgs84.ringAreaHa(lats, lngs)
  }
}
