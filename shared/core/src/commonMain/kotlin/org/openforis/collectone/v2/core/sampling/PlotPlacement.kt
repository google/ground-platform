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
package org.openforis.collectone.v2.core.sampling

import kotlin.math.max
import org.openforis.collectone.v2.core.geo.GeoCoord

private const val STREAM_SHUFFLE = 5L

internal class PlacementBuilder(val area: PreparedArea, val design: SampleDesign) {
  private var lats = DoubleArray(1024)
  private var lngs = DoubleArray(1024)
  private var strata = IntArray(1024)
  private var clusters = IntArray(1024)
  var size = 0
    private set

  fun add(lat: Double, lng: Double, stratum: Int, cluster: Int) {
    if (size == lats.size) {
      val cap = size * 2
      lats = lats.copyOf(cap)
      lngs = lngs.copyOf(cap)
      strata = strata.copyOf(cap)
      clusters = clusters.copyOf(cap)
    }
    lats[size] = lat
    lngs[size] = lng
    strata[size] = stratum
    clusters[size] = cluster
    size++
  }

  fun build(): Placement =
    Placement(
      area,
      design,
      lats.copyOf(size),
      lngs.copyOf(size),
      strata.copyOf(size),
      clusters.copyOf(size),
    )
}

/** Placed plot centers plus everything needed to materialize any plot independently. */
internal class Placement(
  val area: PreparedArea,
  val design: SampleDesign,
  val lats: DoubleArray,
  val lngs: DoubleArray,
  val strata: IntArray,
  val clusters: IntArray,
) {
  val size: Int = lats.size
  private val idWidth = max(6, size.toString().length)
  private val weights: DoubleArray
  private val sampleOrder: IntArray
  private val clusterIdWidth: Int
  private val subPlotSeed = SplitMix64.derive(design.seed, DefaultSamplingEngine.STREAM_SUBPLOT)

  init {
    val perStratum = IntArray(area.strataIds.size)
    for (s in strata) perStratum[s]++
    weights =
      DoubleArray(area.strataIds.size) {
        if (perStratum[it] == 0) 0.0 else area.stratumAreaHa[it] / perStratum[it]
      }
    sampleOrder = IntArray(size) { it + 1 }
    if (design.shuffle && size > 1) {
      // Fisher–Yates (Durstenfeld) shuffle driven by a dedicated stream.
      val rng = SplitMix64(SplitMix64.derive(design.seed, STREAM_SHUFFLE))
      for (i in size - 1 downTo 1) {
        val j = rng.nextInt(i + 1)
        val t = sampleOrder[i]
        sampleOrder[i] = sampleOrder[j]
        sampleOrder[j] = t
      }
    }
    val maxCluster = clusters.maxOrNull() ?: -1
    clusterIdWidth = max(6, (maxCluster + 1).toString().length)
  }

  fun materialize(i: Int): GeneratedPlot {
    val plotId = "P" + (i + 1).toString().padStart(idWidth, '0')
    val center = GeoCoord(lats[i], lngs[i])
    val boundary = PlotGeometry.boundary(center, design.plotShape, design.plotSizeM)
    val samples =
      PlotGeometry.subPlotSamples(
        center,
        boundary,
        design.plotShape,
        design.plotSizeM,
        design.subPlot,
        SplitMix64.derive(subPlotSeed, plotId),
      )
    val cluster = clusters[i]
    return GeneratedPlot(
      plotId = plotId,
      center = center,
      boundary = boundary,
      stratum = area.strataIds[strata[i]],
      sampleOrder = sampleOrder[i],
      inclusionWeightHa = weights[strata[i]],
      clusterId =
        if (cluster < 0) "" else "C" + (cluster + 1).toString().padStart(clusterIdWidth, '0'),
      samples = samples,
    )
  }
}
