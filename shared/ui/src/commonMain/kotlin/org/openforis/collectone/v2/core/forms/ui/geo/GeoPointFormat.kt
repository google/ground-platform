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
package org.openforis.collectone.v2.core.forms.ui.geo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt

/** Rounds a geographic coordinate to 6 decimal places (~0.11 m precision). */
internal fun roundGeoCoord6(value: Double): Double =
  (value * 1_000_000.0).roundToInt() / 1_000_000.0

/** Formats horizontal GPS accuracy in meters (e.g. `"±3.2 m"`). */
fun formatGeoPointAccuracy(accuracyMeters: Double?): String {
  if (accuracyMeters == null) return "±? m"
  val tenths = (accuracyMeters * 10.0).roundToInt() / 10.0
  return "±$tenths m"
}
