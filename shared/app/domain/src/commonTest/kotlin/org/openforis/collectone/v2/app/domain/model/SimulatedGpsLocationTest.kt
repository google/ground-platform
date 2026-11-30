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

import kotlin.test.Test
import kotlin.test.assertEquals

/** Where the simulated device location may be, and how it walks to a navigation target. */
class SimulatedGpsLocationTest {
  private fun vector(toX: Float, toY: Float, distanceMeters: Int) =
    StraightLineVector(
      fromNormalizedX = 0f,
      fromNormalizedY = 0f,
      toNormalizedX = toX,
      toNormalizedY = toY,
      distanceMeters = distanceMeters,
      distance = MeasurementUnitSystem.METRIC.distance(distanceMeters),
      bearingDegrees = 0,
      cardinalDirection = "N",
      estimatedWalkMinutes = 0,
      hasArrived = false,
    )

  @Test
  fun clamped_keepsEachAxisBetweenTheBounds() {
    assertEquals(0.10f to 0.90f, SimulatedGpsLocation.clamped(-1f, 2f))
    assertEquals(0.90f to 0.10f, SimulatedGpsLocation.clamped(0.95f, 0.05f))
    assertEquals(0.40f to 0.60f, SimulatedGpsLocation.clamped(0.40f, 0.60f))
  }

  @Test
  fun steppedToward_coversTheFractionOfTheRemainingWay() {
    val next = SimulatedGpsLocation.steppedToward(0.2f, 0.4f, vector(0.6f, 0.8f, 500), 0.5f)

    assertEquals((0.2f + (0.6f - 0.2f) * 0.5f) to (0.4f + (0.8f - 0.4f) * 0.5f), next)
  }

  @Test
  fun steppedToward_clampsTheFractionToTenToOneHundredPercent() {
    val far = vector(0.6f, 0.8f, 500)

    assertEquals(
      SimulatedGpsLocation.steppedToward(0.2f, 0.4f, far, 0.10f),
      SimulatedGpsLocation.steppedToward(0.2f, 0.4f, far, 0f),
    )
    assertEquals(
      SimulatedGpsLocation.steppedToward(0.2f, 0.4f, far, 1f),
      SimulatedGpsLocation.steppedToward(0.2f, 0.4f, far, 3f),
    )
  }

  @Test
  fun steppedToward_landsOnTheTargetWithinTheArrivalDistance() {
    assertEquals(
      0.6f to 0.8f,
      SimulatedGpsLocation.steppedToward(0.2f, 0.4f, vector(0.6f, 0.8f, 18), 0.1f),
    )
    assertEquals(
      (0.2f + (0.6f - 0.2f) * 0.1f) to (0.4f + (0.8f - 0.4f) * 0.1f),
      SimulatedGpsLocation.steppedToward(0.2f, 0.4f, vector(0.6f, 0.8f, 19), 0.1f),
    )
  }
}
