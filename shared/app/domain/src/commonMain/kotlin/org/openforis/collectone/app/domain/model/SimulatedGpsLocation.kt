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
package org.openforis.collectone.app.domain.model

/**
 * The device location the map simulates, in normalized survey coordinates: it stays inside the
 * survey's viewport.
 */
object SimulatedGpsLocation {
  /** Lowest normalized coordinate the mock location takes on either axis. */
  const val MIN = 0.10f

  /** Highest normalized coordinate the mock location takes on either axis. */
  const val MAX = 0.90f

  /** The position ([x], [y]) moved inside the survey's viewport, away from its edges. */
  fun clamped(x: Float, y: Float): Pair<Float, Float> = x.coerceIn(MIN, MAX) to y.coerceIn(MIN, MAX)
}
