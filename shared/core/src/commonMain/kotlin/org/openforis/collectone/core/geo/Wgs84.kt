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

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * WGS 84 ellipsoid helpers: authalic (equal-area) latitude, geodesic polygon area and local meter ↔
 * degree conversions.
 *
 * Formulas follow Snyder, "Map Projections: A Working Manual" (USGS Professional Paper 1395, 1987),
 * equations 3-11, 3-12 and 3-18. Polygon edges are treated as great-circle arcs on the authalic
 * sphere, which maps ellipsoidal area exactly; for densely sampled rings the result agrees with
 * ellipsoidal geodesic-polygon tools to well under 0.5%.
 */
public object Wgs84 {
  /** Semi-major axis in meters. */
  public const val A: Double = 6_378_137.0
  /** Flattening. */
  public const val F: Double = 1.0 / 298.257223563
  /** First eccentricity squared. */
  public const val E2: Double = F * (2 - F)

  private val E: Double = sqrt(E2)

  /** Snyder eq. 3-12 evaluated at the pole. */
  private val QP: Double = q(1.0)

  /** Radius of the sphere with the same surface area as the ellipsoid (≈ 6,371,007 m). */
  public val AUTHALIC_RADIUS: Double = A * sqrt(QP / 2)

  private const val DEG = PI / 180

  // Snyder eq. 3-18 series coefficients (authalic → geodetic latitude).
  private const val C2: Double = E2 / 3 + 31 * E2 * E2 / 180 + 517 * E2 * E2 * E2 / 5040
  private const val C4: Double = 23 * E2 * E2 / 360 + 251 * E2 * E2 * E2 / 3780
  private const val C6: Double = 761 * E2 * E2 * E2 / 45360

  /** Snyder eq. 3-12, as a function of sin(φ). */
  private fun q(sinPhi: Double): Double {
    val es = E * sinPhi
    return (1 - E2) * (sinPhi / (1 - es * es) - (1 / (2 * E)) * ln((1 - es) / (1 + es)))
  }

  /** Authalic latitude β (radians) for geodetic latitude φ (radians), Snyder eq. 3-11. */
  public fun authalicLatitude(phiRad: Double): Double {
    val ratio = (q(sin(phiRad)) / QP).coerceIn(-1.0, 1.0)
    return asin(ratio)
  }

  /** Geodetic latitude φ (radians) for authalic latitude β (radians), Snyder eq. 3-18. */
  public fun geodeticLatitude(betaRad: Double): Double =
    betaRad + C2 * sin(2 * betaRad) + C4 * sin(4 * betaRad) + C6 * sin(6 * betaRad)

  /** Meridional radius of curvature M(φ) in meters. */
  public fun meridionalRadius(latDeg: Double): Double {
    val s = sin(latDeg * DEG)
    val w = 1 - E2 * s * s
    return A * (1 - E2) / (w * sqrt(w))
  }

  /** Prime-vertical radius of curvature N(φ) in meters. */
  public fun primeVerticalRadius(latDeg: Double): Double {
    val s = sin(latDeg * DEG)
    return A / sqrt(1 - E2 * s * s)
  }

  /**
   * Area of a simple ring of WGS 84 coordinates, in square meters. [lats] and [lngs] hold the
   * vertices in degrees; a repeated closing vertex is allowed. Orientation does not matter.
   *
   * Uses the spherical-excess form `E = 2·atan2(tan(Δλ/2)·(tan(β₁/2) + tan(β₂/2)), 1 + tan(β₁/2)
   * ·tan(β₂/2))` per edge on the authalic sphere. Rings crossing the antimeridian are not
   * supported.
   */
  public fun ringAreaM2(lats: DoubleArray, lngs: DoubleArray, count: Int = lats.size): Double {
    if (count < 3) return 0.0
    var sum = 0.0
    var prevT = tan(authalicLatitude(lats[count - 1] * DEG) / 2)
    var prevLng = lngs[count - 1] * DEG
    for (i in 0 until count) {
      val t = tan(authalicLatitude(lats[i] * DEG) / 2)
      val lng = lngs[i] * DEG
      var dLng = lng - prevLng
      if (dLng > PI) dLng -= 2 * PI else if (dLng < -PI) dLng += 2 * PI
      sum += 2 * atan2(tan(dLng / 2) * (prevT + t), 1 + prevT * t)
      prevT = t
      prevLng = lng
    }
    return abs(sum) * AUTHALIC_RADIUS * AUTHALIC_RADIUS
  }

  /** [ringAreaM2] in hectares. */
  public fun ringAreaHa(lats: DoubleArray, lngs: DoubleArray, count: Int = lats.size): Double =
    ringAreaM2(lats, lngs, count) / 10_000.0

  /**
   * Approximate distance in meters between two nearby points, using the local radii of curvature at
   * their mean latitude. Accurate to ~0.1% for separations up to tens of kilometers, which is what
   * minimum-distance checks need.
   */
  public fun localDistanceM(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val midLat = (lat1 + lat2) / 2
    val dy = (lat2 - lat1) * DEG * meridionalRadius(midLat)
    val dx = (lng2 - lng1) * DEG * primeVerticalRadius(midLat) * cos(midLat * DEG)
    return sqrt(dx * dx + dy * dy)
  }
}
