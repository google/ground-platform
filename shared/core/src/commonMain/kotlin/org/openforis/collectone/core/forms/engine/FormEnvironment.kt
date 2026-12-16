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
package org.openforis.collectone.core.forms.engine

import kotlin.random.Random
import org.openforis.collectone.core.forms.xpath.EvaluationContext
import org.openforis.collectone.core.forms.xpath.SecondaryInstanceProvider
import org.openforis.collectone.core.forms.xpath.model.XPathValue
import org.openforis.collectone.proto.forms.GeoPoint

/**
 * Runtime environment hooks supplied to [FormEngine] for preload evaluation, secondary dataset
 * resolution, deterministic clocks, and UUID/PRNG generation.
 */
public data class FormEnvironment(
  /**
   * Supplier for current UTC epoch milliseconds (`today()`, `now()`, `PRELOAD_TYPE_TIMESTAMP`).
   * Defaults to a fixed instant (2026-09-17T00:00:00Z) for deterministic tests, so apps collecting
   * data must supply the device clock.
   */
  val clockEpochMillis: () -> Long = { EvaluationContext.DEFAULT_EPOCH_MILLIS },
  /**
   * Offset in milliseconds of the local time zone from UTC at a UTC epoch-millisecond instant.
   * `today()`, the `date` and `time` preloads, and `<meta><today>` take the local calendar day and
   * time of day, as in ODK Collect; timestamps (`now()`, `start`, `end`) stay instants. Defaults to
   * UTC.
   */
  val utcOffsetMillis: (epochMillis: Long) -> Long = { 0L },
  /** Optional deterministic seed for `random()`, `uuid()`, and `ItemsetDef.randomize`. */
  val randomSeed: Long? = null,
  /**
   * Generator for raw RFC 4122 v4 UUID strings (e.g., `"550e8400-e29b-41d4-a716-446655440000"`).
   * `PRELOAD_TYPE_UID` automatically prefixes `"uuid:"` if not already present.
   */
  val uuidGenerator: () -> String = { generateRfc4122Uuid(randomSeed) },
  /**
   * Client device and user properties for `PRELOAD_TYPE_PROPERTY` bindings (e.g., `"deviceid"`,
   * `"email"`, `"username"`). The SIM and phone properties of ODK XForms (`"subscriberid"`,
   * `"simserial"`, `"phonenumber"`) are not supported: [getDeviceProperty] has no value for them.
   */
  val deviceProperties: Map<String, String> = emptyMap(),
  /** Session context parameters for `PRELOAD_TYPE_CONTEXT` bindings. */
  val contextParams: Map<String, String> = emptyMap(),
  /**
   * Optional custom secondary dataset provider for `instance('id')`, `pulldata()`, and dynamic
   * `ItemsetDef` queries. If `null`, inline datasets from `FormDef.model.secondary_instances` are
   * used automatically.
   */
  val secondaryInstanceProvider: SecondaryInstanceProvider? = null,
  /** Additional named variables accessible in XPath expressions via `$var`. */
  val variables: Map<String, XPathValue> = emptyMap(),
  /**
   * Optional synchronous location provider for `odk:setgeopoint` (`ACTION_TYPE_SET_GEOPOINT`)
   * actions. When provided, `odk:setgeopoint` populates the target field immediately in addition to
   * emitting a
   * [ org.openforis.collectone.core.forms.model.PlatformEffectRequest.SetGeopointRequest ].
   */
  val locationProvider: (() -> GeoPoint?)? = null,
  /**
   * Relative or canonical field paths that are skipped on the active form variant (for example,
   * GPS-only geometry fields on web, or geometry and media upload fields inside Google Earth map
   * balloons) so they do not fail `required` or `constraint` validation during navigation or
   * finalization.
   */
  val skippedFieldPaths: Set<String> = emptySet(),
) {
  /** The local wall-clock time now: [clockEpochMillis] shifted by [utcOffsetMillis]. */
  public fun localClockEpochMillis(): Long = clockEpochMillis().let { it + utcOffsetMillis(it) }

  /**
   * Resolves a device property case-insensitively (supporting aliases like `device_id`). The SIM
   * and phone properties have no value, whatever [deviceProperties] holds.
   */
  public fun getDeviceProperty(param: String): String? {
    val normalized = param.trim().lowercase().replace("_", "")
    if (normalized in UNSUPPORTED_DEVICE_PROPERTIES) return null
    for ((k, v) in deviceProperties) {
      if (k.trim().lowercase().replace("_", "") == normalized) {
        return v
      }
    }
    return null
  }

  public companion object {
    /** Default pure-KMP deterministic environment. */
    public val DEFAULT: FormEnvironment = FormEnvironment()

    private val HEX_CHARS = "0123456789abcdef".toCharArray()

    /**
     * The ODK XForms SIM and phone properties, which are not supported: these identifiers are
     * sensitive, and mobile platforms no longer expose them.
     */
    private val UNSUPPORTED_DEVICE_PROPERTIES = setOf("subscriberid", "simserial", "phonenumber")

    internal fun generateRfc4122Uuid(seed: Long? = null): String {
      val rng = if (seed != null) Random(seed) else Random.Default
      val bytes = ByteArray(16)
      rng.nextBytes(bytes)
      // Set version to 4 (0100xxxx)
      bytes[6] = ((bytes[6].toInt() and 0x0f) or 0x40).toByte()
      // Set variant to RFC 4122 (10xxxxxx)
      bytes[8] = ((bytes[8].toInt() and 0x3f) or 0x80).toByte()

      val sb = StringBuilder(36)
      for (i in 0 until 16) {
        when (i) {
          4,
          6,
          8,
          10 -> sb.append('-')
        }
        val b = bytes[i].toInt() and 0xff
        sb.append(HEX_CHARS[b ushr 4])
        sb.append(HEX_CHARS[b and 0x0f])
      }
      return sb.toString()
    }
  }
}
