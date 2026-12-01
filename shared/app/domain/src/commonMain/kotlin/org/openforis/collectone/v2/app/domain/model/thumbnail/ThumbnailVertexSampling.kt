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
package org.openforis.collectone.v2.app.domain.model.thumbnail

import kotlin.math.roundToInt
import org.openforis.collectone.v2.map.LatLng

internal fun stripClosingVertex(ring: List<LatLng>): List<LatLng> =
  if (ring.size >= 2 && ring.first() == ring.last()) ring.dropLast(1) else ring

/**
 * Returns at most [maxCount] elements sampled evenly across this list (always including the first
 * and last elements when [maxCount] `>= 2`) so spatial distributions and bounding boxes are
 * preserved when subsampling large datasets.
 */
fun <T> List<T>.sampleEvenly(maxCount: Int): List<T> {
  if (maxCount <= 0) return emptyList()
  if (size <= maxCount) return this
  if (maxCount == 1) return listOf(first())
  val lastIndex = size - 1
  val step = lastIndex.toDouble() / (maxCount - 1).toDouble()
  return List(maxCount) { i -> this[(i * step).roundToInt().coerceIn(0, lastIndex)] }
}
