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

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import org.openforis.collectone.core.geo.PointSpatialHash
import org.openforis.collectone.core.geo.quantizeDegrees

/**
 * Places the plots of a sample design in a prepared area: validation, then systematic grid, simple
 * random, stratified, or cluster placement by rejection sampling.
 */
internal object PlotPlacementStrategies {
  private const val STREAM_GRID = 1L

  private const val STREAM_RANDOM = 2L

  private const val STREAM_STRATIFIED = 3L

  private const val STREAM_CLUSTER = 4L

  internal sealed interface PlaceOutcome {
    class Placed(val placement: Placement) : PlaceOutcome

    class Failed(val message: String) : PlaceOutcome

    data object Cancelled : PlaceOutcome
  }

  private fun validate(area: SamplingArea, design: SampleDesign): String? {
    val basicError =
      when {
        area.strata.isEmpty() -> "The sampling area is empty"
        design.plotShape != PlotShape.POINT && !(design.plotSizeM > 0) ->
          "Plot size must be greater than 0 m"
        else -> null
      }
    return basicError
      ?: validateSubPlot(design.subPlot)
      ?: validateLayout(design.layout)
      ?: validateEstimate(area, design)
  }

  private fun validateSubPlot(sub: SubPlotLayout): String? =
    when (sub) {
      is SubPlotLayout.Grid ->
        when {
          sub.n < 1 -> "Sub-plot grid size must be at least 1"
          sub.n * sub.n > DefaultSamplingEngine.MAX_SAMPLES_PER_PLOT ->
            "At most $DefaultSamplingEngine.MAX_SAMPLES_PER_PLOT samples per plot are supported"
          sub.spacingM < 0 -> "Sub-plot spacing must not be negative"
          else -> null
        }
      is SubPlotLayout.Random ->
        when {
          sub.count < 0 -> "Sub-plot sample count must not be negative"
          sub.count > DefaultSamplingEngine.MAX_SAMPLES_PER_PLOT ->
            "At most $DefaultSamplingEngine.MAX_SAMPLES_PER_PLOT samples per plot are supported"
          else -> null
        }
      SubPlotLayout.Center,
      SubPlotLayout.None -> null
    }

  private fun validateLayout(layout: PlotLayout): String? =
    when (layout) {
      is PlotLayout.SystematicGrid ->
        if (!(layout.spacingM > 0)) "Grid spacing must be greater than 0 m" else null
      is PlotLayout.SimpleRandom ->
        when {
          layout.count < 0 -> "Plot count must not be negative"
          layout.minDistanceM < 0 -> "Minimum distance must not be negative"
          else -> null
        }
      is PlotLayout.StratifiedRandom -> {
        val allocation = layout.allocation
        when {
          layout.totalCount < 0 -> "Plot count must not be negative"
          layout.minDistanceM < 0 -> "Minimum distance must not be negative"
          allocation is Allocation.Custom && allocation.countsByStratum.values.any { it < 0 } ->
            "Plot counts per stratum must not be negative"
          else -> null
        }
      }
      is PlotLayout.Cluster ->
        when {
          layout.clusterCount < 0 -> "Cluster count must not be negative"
          layout.plotsPerSide < 1 -> "Plots per cluster side must be at least 1"
          layout.plotSpacingM < 0 -> "Plot spacing must not be negative"
          layout.minDistanceM < 0 -> "Minimum distance must not be negative"
          else -> null
        }
    }

  private fun validateEstimate(area: SamplingArea, design: SampleDesign): String? {
    val estimate = DefaultSamplingEngine.estimate(area, design).estimatedPlotCount
    return if (estimate > DefaultSamplingEngine.MAX_PLOTS) {
      "This design would produce about $estimate plots; the maximum is $DefaultSamplingEngine.MAX_PLOTS"
    } else null
  }

  internal fun place(
    area: SamplingArea,
    design: SampleDesign,
    onProgress: (Double) -> Unit,
    isCancelled: () -> Boolean,
  ): PlaceOutcome {
    validate(area, design)?.let {
      return PlaceOutcome.Failed(it)
    }
    val prepared = PreparedArea(area)
    if (prepared.totalAreaHa <= 0) return PlaceOutcome.Failed("The sampling area is empty")
    val builder = PlacementBuilder(prepared, design)
    val outcome =
      when (val layout = design.layout) {
        is PlotLayout.SystematicGrid ->
          placeGrid(prepared, layout, design.seed, builder, onProgress, isCancelled)
        is PlotLayout.SimpleRandom ->
          placeSimpleRandom(prepared, layout, design.seed, builder, onProgress, isCancelled)
        is PlotLayout.StratifiedRandom ->
          placeStratified(prepared, layout, design.seed, builder, onProgress, isCancelled)
        is PlotLayout.Cluster ->
          placeCluster(prepared, layout, design.seed, builder, onProgress, isCancelled)
      }
    return outcome ?: PlaceOutcome.Placed(builder.build())
  }

  private fun placeGrid(
    area: PreparedArea,
    layout: PlotLayout.SystematicGrid,
    seed: Long,
    out: PlacementBuilder,
    onProgress: (Double) -> Unit,
    isCancelled: () -> Boolean,
  ): PlaceOutcome? {
    val s = layout.spacingM
    val rng = SplitMix64(SplitMix64.derive(seed, STREAM_GRID))
    val ox = rng.nextDouble() * s
    val oy = rng.nextDouble() * s
    val bb = area.xyBounds
    val i0 = ceil((bb.minX - ox) / s).toLong()
    val i1 = floor((bb.maxX - ox) / s).toLong()
    val j0 = ceil((bb.minY - oy) / s).toLong()
    val j1 = floor((bb.maxY - oy) / s).toLong()
    val ll = DoubleArray(2)
    val rows = max(1L, j1 - j0 + 1)
    for (j in j0..j1) {
      if (isCancelled()) return PlaceOutcome.Cancelled
      onProgress((j - j0).toDouble() / rows)
      val y = oy + j * s
      for (i in i0..i1) {
        area.projection.inverse(ox + i * s, y, ll)
        val lat = quantizeDegrees(ll[0])
        val lng = quantizeDegrees(ll[1])
        val stratum = area.stratumOf(lat, lng)
        if (stratum >= 0) {
          if (out.size >= DefaultSamplingEngine.MAX_PLOTS) {
            return PlaceOutcome.Failed(
              "This design would produce more than $DefaultSamplingEngine.MAX_PLOTS plots"
            )
          }
          out.add(lat, lng, stratum, -1)
        }
      }
    }
    onProgress(1.0)
    return null
  }

  private class RejectionSampleRequest(
    val area: PreparedArea,
    val bb: XyBounds,
    val count: Int,
    val rng: SplitMix64,
    val hash: PointSpatialHash,
    val minDistanceM: Double,
    val isCancelled: () -> Boolean,
  )

  /**
   * Rejection-samples up to [request].count centers inside the projected box [request].bb,
   * accepting points for which [accept] returns a stratum index ≥ 0 and that respect
   * [request].hash. Returns null on success.
   */
  private inline fun rejectionSample(
    request: RejectionSampleRequest,
    onPlaced: (placed: Int) -> Unit,
    accept: (lat: Double, lng: Double) -> Int,
    emit: (lat: Double, lng: Double, stratum: Int) -> Unit,
  ): PlaceOutcome? {
    val count = request.count
    val bb = request.bb
    val ll = DoubleArray(2)
    val maxAttempts = count.toLong() * DefaultSamplingEngine.MAX_ATTEMPTS_PER_PLOT
    var attempts = 0L
    var placed = 0
    while (placed < count) {
      if (attempts >= maxAttempts) {
        return PlaceOutcome.Failed(
          if (request.minDistanceM > 0) {
            "Cannot fit $count plots at least ${formatMeters(request.minDistanceM)} m apart in the " +
              "sampling area (placed $placed after $attempts attempts)"
          } else {
            "Cannot place $count plots in the sampling area (placed $placed after $attempts attempts)"
          }
        )
      }
      if (attempts % DefaultSamplingEngine.CHECK_INTERVAL == 0L && request.isCancelled())
        return PlaceOutcome.Cancelled
      attempts++
      val x = bb.minX + request.rng.nextDouble() * (bb.maxX - bb.minX)
      val y = bb.minY + request.rng.nextDouble() * (bb.maxY - bb.minY)
      request.area.projection.inverse(x, y, ll)
      val lat = quantizeDegrees(ll[0])
      val lng = quantizeDegrees(ll[1])
      val stratum = accept(lat, lng)
      if (stratum < 0 || request.hash.hasNeighborWithin(lat, lng)) continue
      request.hash.insert(lat, lng)
      emit(lat, lng, stratum)
      placed++
      if (placed % DefaultSamplingEngine.CHECK_INTERVAL == 0) onPlaced(placed)
    }
    return null
  }

  private fun placeSimpleRandom(
    area: PreparedArea,
    layout: PlotLayout.SimpleRandom,
    seed: Long,
    out: PlacementBuilder,
    onProgress: (Double) -> Unit,
    isCancelled: () -> Boolean,
  ): PlaceOutcome? {
    val rng = SplitMix64(SplitMix64.derive(seed, STREAM_RANDOM))
    val hash = PointSpatialHash(area.index.bounds, layout.minDistanceM)
    return rejectionSample(
      RejectionSampleRequest(
        area,
        area.xyBounds,
        layout.count,
        rng,
        hash,
        layout.minDistanceM,
        isCancelled,
      ),
      onPlaced = { onProgress(it.toDouble() / layout.count) },
      accept = { lat, lng -> area.stratumOf(lat, lng) },
      emit = { lat, lng, stratum -> out.add(lat, lng, stratum, -1) },
    )
  }

  private fun placeStratified(
    area: PreparedArea,
    layout: PlotLayout.StratifiedRandom,
    seed: Long,
    out: PlacementBuilder,
    onProgress: (Double) -> Unit,
    isCancelled: () -> Boolean,
  ): PlaceOutcome? {
    val counts = allocate(area, layout)
    val total = counts.sum()
    val hash = PointSpatialHash(area.index.bounds, layout.minDistanceM)
    val stratifiedSeed = SplitMix64.derive(seed, STREAM_STRATIFIED)
    var done = 0
    for (s in counts.indices) {
      val n = counts[s]
      if (n == 0) continue
      val bb = area.stratumXyBounds[s]
      if (area.stratumAreaHa[s] <= 0 || bb.isEmpty) {
        return PlaceOutcome.Failed(
          "Cannot place $n plots in stratum \"${area.strataIds[s]}\": it has no area"
        )
      }
      val rng = SplitMix64(SplitMix64.derive(stratifiedSeed, area.strataIds[s]))
      val base = done
      val failure =
        rejectionSample(
          RejectionSampleRequest(area, bb, n, rng, hash, layout.minDistanceM, isCancelled),
          onPlaced = { onProgress((base + it).toDouble() / total) },
          accept = { lat, lng -> if (area.stratumOf(lat, lng) == s) s else -1 },
          emit = { lat, lng, stratum -> out.add(lat, lng, stratum, -1) },
        )
      if (failure != null) {
        return if (failure is PlaceOutcome.Failed) {
          PlaceOutcome.Failed("Stratum \"${area.strataIds[s]}\": ${failure.message}")
        } else failure
      }
      done += n
    }
    return null
  }

  private fun placeCluster(
    area: PreparedArea,
    layout: PlotLayout.Cluster,
    seed: Long,
    out: PlacementBuilder,
    onProgress: (Double) -> Unit,
    isCancelled: () -> Boolean,
  ): PlaceOutcome? {
    val rng = SplitMix64(SplitMix64.derive(seed, STREAM_CLUSTER))
    val hash = PointSpatialHash(area.index.bounds, layout.minDistanceM)
    val centerLats = DoubleArray(layout.clusterCount)
    val centerLngs = DoubleArray(layout.clusterCount)
    var k = 0
    val failure =
      rejectionSample(
        RejectionSampleRequest(
          area,
          area.xyBounds,
          layout.clusterCount,
          rng,
          hash,
          layout.minDistanceM,
          isCancelled,
        ),
        onPlaced = { onProgress(0.5 * it / layout.clusterCount) },
        accept = { lat, lng -> area.stratumOf(lat, lng) },
        emit = { lat, lng, _ ->
          centerLats[k] = lat
          centerLngs[k] = lng
          k++
        },
      )
    if (failure != null) {
      return if (failure is PlaceOutcome.Failed) {
        PlaceOutcome.Failed(failure.message.replace(" plots", " clusters"))
      } else failure
    }
    val n = layout.plotsPerSide
    val half = (n - 1) / 2.0
    for (c in 0 until layout.clusterCount) {
      if (c % DefaultSamplingEngine.CHECK_INTERVAL == 0) {
        if (isCancelled()) return PlaceOutcome.Cancelled
        onProgress(0.5 + 0.5 * c / max(1, layout.clusterCount))
      }
      val frame = org.openforis.collectone.core.geo.LocalMetricFrame(centerLats[c], centerLngs[c])
      // Reading order: rows from north to south, west to east within a row.
      for (r in 0 until n) for (col in 0 until n) {
        val lat = quantizeDegrees(frame.lat((half - r) * layout.plotSpacingM))
        val lng = quantizeDegrees(frame.lng((col - half) * layout.plotSpacingM))
        val stratum = area.stratumOf(lat, lng)
        if (stratum >= 0) out.add(lat, lng, stratum, c)
      }
    }
    onProgress(1.0)
    return null
  }

  /** Plot counts per stratum index for a stratified design (largest-remainder rounding). */
  private fun allocate(area: PreparedArea, layout: PlotLayout.StratifiedRandom): IntArray {
    val k = area.strataIds.size
    return when (val allocation = layout.allocation) {
      is Allocation.Custom -> IntArray(k) { allocation.countsByStratum[area.strataIds[it]] ?: 0 }
      Allocation.Equal -> largestRemainder(layout.totalCount, DoubleArray(k) { 1.0 })
      Allocation.Proportional -> largestRemainder(layout.totalCount, area.stratumAreaHa)
    }
  }

  /**
   * Splits [total] into integer parts proportional to [weights] using the largest-remainder
   * (Hamilton) method, so the parts always sum to [total]. Ties go to the earlier stratum.
   */
  internal fun largestRemainder(total: Int, weights: DoubleArray): IntArray {
    val k = weights.size
    val result = IntArray(k)
    val sum = weights.sum()
    if (k == 0 || total <= 0 || !(sum > 0)) return result
    val remainders = DoubleArray(k)
    var assigned = 0
    for (i in 0 until k) {
      val quota = total * (weights[i] / sum)
      result[i] = floor(quota).toInt()
      remainders[i] = quota - result[i]
      assigned += result[i]
    }
    val order = (0 until k).sortedWith(compareByDescending<Int> { remainders[it] }.thenBy { it })
    var i = 0
    while (assigned < total) {
      result[order[i % k]]++
      assigned++
      i++
    }
    return result
  }

  private fun formatMeters(m: Double): String =
    if (m == floor(m) && m < 1e15) m.toLong().toString() else m.toString()
}
