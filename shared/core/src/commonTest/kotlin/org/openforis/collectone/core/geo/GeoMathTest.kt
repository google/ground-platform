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
package org.openforis.collectone.core.geo

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GeoMathTest {
  /**
   * A lat/lng quadrangle densified along its parallels, so great-circle edges follow the parallels
   * closely. Returned counter-clockwise without a closing vertex.
   */
  private fun quad(
    south: Double,
    west: Double,
    north: Double,
    east: Double,
    n: Int = 2000,
  ): Pair<DoubleArray, DoubleArray> {
    val lats = ArrayList<Double>()
    val lngs = ArrayList<Double>()
    for (i in 0..n) {
      lats.add(south)
      lngs.add(west + (east - west) * i / n)
    }
    for (i in 0..n) {
      lats.add(north)
      lngs.add(east - (east - west) * i / n)
    }
    return lats.toDoubleArray() to lngs.toDoubleArray()
  }

  private fun assertRelative(expected: Double, actual: Double, tolerance: Double) {
    assertTrue(
      abs(actual - expected) / expected <= tolerance,
      "expected $expected ± ${tolerance * 100}% but was $actual",
    )
  }

  @Test
  fun ringAreaHa_matchesEllipsoidalQuadrangles() {
    // Reference values: numerical integration of M(φ)·N(φ)·cos φ over each WGS 84 quadrangle.
    val (a1, b1) = quad(0.0, 0.0, 1.0, 1.0)
    assertRelative(1_230_846.39, Wgs84.ringAreaHa(a1, b1), 0.001)
    val (a2, b2) = quad(40.0, 0.0, 50.0, 10.0)
    assertRelative(87_509_769.07, Wgs84.ringAreaHa(a2, b2), 0.005)
    val (a3, b3) = quad(-35.0, 20.0, -20.0, 35.0)
    assertRelative(245_664_001.59, Wgs84.ringAreaHa(a3, b3), 0.005)
  }

  @Test
  fun ringAreaHa_ignoresOrientationAndClosingVertex() {
    val lats = doubleArrayOf(0.0, 0.0, 0.01, 0.01, 0.0)
    val lngs = doubleArrayOf(0.0, 0.01, 0.01, 0.0, 0.0)
    val ccw = Wgs84.ringAreaHa(lats, lngs)
    val cw = Wgs84.ringAreaHa(lats.reversedArray(), lngs.reversedArray())
    assertEquals(ccw, cw, 1e-9)
    assertRelative(123.08, ccw, 0.001)
  }
}
