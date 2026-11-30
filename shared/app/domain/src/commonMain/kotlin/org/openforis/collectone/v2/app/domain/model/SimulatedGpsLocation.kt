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
package org.openforis.collectone.v2.app.domain.model

/**
 * The device location the map simulates, in normalized survey coordinates: it stays inside the
 * survey's viewport and can be walked toward a navigation target one step at a time.
 */
object SimulatedGpsLocation {
  /** Lowest normalized coordinate the simulated location takes on either axis. */
  const val MIN = 0.10f

  /** Highest normalized coordinate the simulated location takes on either axis. */
  const val MAX = 0.90f

  /** Distance from the target under which a step lands on it. */
  const val ARRIVAL_METERS = 18

  /** Smallest share of the remaining way one step covers. */
  private const val MIN_STEP_FRACTION = 0.10f

  /** The position ([x], [y]) moved inside the survey's viewport, away from its edges. */
  fun clamped(x: Float, y: Float): Pair<Float, Float> = x.coerceIn(MIN, MAX) to y.coerceIn(MIN, MAX)

  /**
   * The position one step from ([currentX], [currentY]) along [vector]: [stepFraction] (clamped to
   * 10–100%) of the way to the vector's end, or the end itself once the vector is no longer than
   * [ARRIVAL_METERS].
   */
  fun steppedToward(
    currentX: Float,
    currentY: Float,
    vector: StraightLineVector,
    stepFraction: Float,
  ): Pair<Float, Float> {
    val targetX = vector.toNormalizedX
    val targetY = vector.toNormalizedY
    val fraction = stepFraction.coerceIn(MIN_STEP_FRACTION, 1.0f)
    val arrived = vector.distanceMeters <= ARRIVAL_METERS
    val nextX = if (arrived) targetX else currentX + (targetX - currentX) * fraction
    val nextY = if (arrived) targetY else currentY + (targetY - currentY) * fraction
    return nextX to nextY
  }
}
