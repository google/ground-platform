/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.core.impact

/**
 * UCUM unit normalization for the units seed concepts use (The Unified Code for Units of Measure,
 * case-sensitive codes, https://ucum.org/ucum).
 */
public object ImpactUnits {
  /**
   * Size of each supported case-sensitive UCUM code in its dimension's smallest supported unit.
   * Factors are whole numbers so conversions multiply and divide exact values.
   */
  private class UnitFactor(val dimension: String, val size: Double)

  private val UNITS: Map<String, UnitFactor> =
    mapOf(
      // Area, in m2. UCUM: `har` is the hectare (`ha` would be hecto-annum).
      "m2" to UnitFactor("area", 1.0),
      "har" to UnitFactor("area", 10_000.0),
      "km2" to UnitFactor("area", 1_000_000.0),
      // Mass, in g. UCUM: `t` is the metric tonne.
      "g" to UnitFactor("mass", 1.0),
      "kg" to UnitFactor("mass", 1_000.0),
      "t" to UnitFactor("mass", 1_000_000.0),
      // Length, in cm.
      "cm" to UnitFactor("length", 1.0),
      "m" to UnitFactor("length", 100.0),
      "km" to UnitFactor("length", 100_000.0),
      // Volume, in L. UCUM defines both `l` and `L` for the liter.
      "L" to UnitFactor("volume", 1.0),
      "l" to UnitFactor("volume", 1.0),
      "m3" to UnitFactor("volume", 1_000.0),
    )

  /**
   * Converts [value] in [from] to [to] (UCUM codes `har`, `m2`, `km2`, `g`, `kg`, `t`, `cm`, `m`,
   * `km`, `m3`, `L`/`l`), or `null` if either unit is unsupported or they measure different things.
   * Codes are case-sensitive, as in UCUM. Identical codes always convert to themselves (so concepts
   * with other units, such as `%`, accept values stated in their own unit). Blank units are
   * unitless and only convert to blank.
   */
  public fun convert(value: Double, from: String, to: String): Double? {
    if (from.isBlank() || to.isBlank()) return if (from.isBlank() && to.isBlank()) value else null
    if (from == to) return value
    val source = UNITS[from] ?: return null
    val target = UNITS[to] ?: return null
    if (source.dimension != target.dimension) return null
    return value * source.size / target.size
  }
}
