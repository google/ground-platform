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
import kotlin.math.min
import org.openforis.collectone.v2.core.geo.IndexedRing
import org.openforis.collectone.v2.core.geo.LambertAzimuthalEqualArea
import org.openforis.collectone.v2.core.geo.RingSetIndex

/** Projected bounds in meters. */
internal class XyBounds(val minX: Double, val minY: Double, val maxX: Double, val maxY: Double) {
  val isEmpty: Boolean
    get() = minX > maxX || minY > maxY
}

/** The sampling area with containment indexes, stratum areas and projected extents. */
internal class PreparedArea(area: SamplingArea) {
  val strataIds: List<String>
  val stratumAreaHa: DoubleArray
  val stratumXyBounds: Array<XyBounds>
  val totalAreaHa: Double
  val index: RingSetIndex
  val projection: LambertAzimuthalEqualArea
  val xyBounds: XyBounds
  private val ringStratum: IntArray

  init {
    val ids = LinkedHashMap<String, Int>()
    val rings = ArrayList<IndexedRing>(area.strata.size)
    ringStratum = IntArray(area.strata.size)
    area.strata.forEachIndexed { i, stratum ->
      ringStratum[i] = ids.getOrPut(stratum.id) { ids.size }
      val ring = stratum.ring
      rings.add(
        IndexedRing(
          DoubleArray(ring.size) { ring[it].lat },
          DoubleArray(ring.size) { ring[it].lng },
        )
      )
    }
    strataIds = ids.keys.toList()
    index = RingSetIndex(rings)
    stratumAreaHa = DoubleArray(strataIds.size)
    rings.forEachIndexed { i, ring -> stratumAreaHa[ringStratum[i]] += ring.areaHa() }
    totalAreaHa = stratumAreaHa.sum()
    val b = index.bounds
    projection =
      if (b.isEmpty) LambertAzimuthalEqualArea(0.0, 0.0)
      else LambertAzimuthalEqualArea((b.minLat + b.maxLat) / 2, (b.minLng + b.maxLng) / 2)
    val minX = DoubleArray(strataIds.size) { Double.POSITIVE_INFINITY }
    val minY = DoubleArray(strataIds.size) { Double.POSITIVE_INFINITY }
    val maxX = DoubleArray(strataIds.size) { Double.NEGATIVE_INFINITY }
    val maxY = DoubleArray(strataIds.size) { Double.NEGATIVE_INFINITY }
    val xy = DoubleArray(2)
    rings.forEachIndexed { r, ring ->
      val s = ringStratum[r]
      for (v in 0 until ring.size) {
        projection.forward(ring.lats[v], ring.lngs[v], xy)
        minX[s] = min(minX[s], xy[0])
        minY[s] = min(minY[s], xy[1])
        maxX[s] = max(maxX[s], xy[0])
        maxY[s] = max(maxY[s], xy[1])
      }
    }
    // Pad slightly: edges are straight in lat/lng, so they can bulge past the projected vertices.
    stratumXyBounds =
      Array(strataIds.size) {
        val padX = (maxX[it] - minX[it]) * 0.005
        val padY = (maxY[it] - minY[it]) * 0.005
        XyBounds(minX[it] - padX, minY[it] - padY, maxX[it] + padX, maxY[it] + padY)
      }
    xyBounds =
      if (stratumXyBounds.isEmpty()) XyBounds(0.0, 0.0, -1.0, -1.0)
      else
        XyBounds(
          stratumXyBounds.minOf { it.minX },
          stratumXyBounds.minOf { it.minY },
          stratumXyBounds.maxOf { it.maxX },
          stratumXyBounds.maxOf { it.maxY },
        )
  }

  /** Stratum index of the first ring containing the point, or -1. */
  fun stratumOf(lat: Double, lng: Double): Int {
    val ring = index.find(lat, lng)
    return if (ring < 0) -1 else ringStratum[ring]
  }
}
