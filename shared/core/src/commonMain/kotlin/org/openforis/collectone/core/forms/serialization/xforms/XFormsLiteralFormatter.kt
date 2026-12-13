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
package org.openforis.collectone.core.forms.serialization.xforms

import com.squareup.wire.Instant
import org.openforis.collectone.core.forms.temporal.formatIsoInstant
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.proto.forms.TypedValue

/**
 * Formats typed values as the text of XForms values: numbers, timestamps, and geopoints, geotraces,
 * and geoshapes.
 */
internal object XFormsLiteralFormatter {
  internal fun formatFieldValue(fieldValue: FieldValue?): String =
    when {
      fieldValue == null -> ""
      fieldValue.scalar_value != null -> formatTypedValue(fieldValue.scalar_value)
      fieldValue.list_value != null ->
        fieldValue.list_value.values.joinToString(" ") { formatTypedValue(it) }
      else -> ""
    }

  internal fun formatTypedValue(typedValue: TypedValue): String =
    when {
      typedValue.string_value != null -> typedValue.string_value
      typedValue.int32_value != null -> typedValue.int32_value.toString()
      typedValue.int64_value != null -> typedValue.int64_value.toString()
      typedValue.double_value != null -> formatDouble(typedValue.double_value)
      typedValue.bool_value != null -> if (typedValue.bool_value) "true" else "false"
      typedValue.date_value != null -> {
        val d = typedValue.date_value
        "${d.year.toString().padStart(4, '0')}-${d.month.toString().padStart(2, '0')}-${d.day.toString().padStart(2, '0')}"
      }
      typedValue.time_value != null -> {
        val t = typedValue.time_value
        val base =
          "${t.hours.toString().padStart(2, '0')}:${t.minutes.toString().padStart(2, '0')}:${t.seconds.toString().padStart(2, '0')}"
        if (t.nanos > 0) {
          val ms = (t.nanos / 1_000_000).toString().padStart(3, '0')
          "$base.$ms"
        } else {
          base
        }
      }
      typedValue.timestamp_value != null -> formatInstantIso8601(typedValue.timestamp_value)
      typedValue.geopoint_value != null -> formatGeoPoint(typedValue.geopoint_value)
      typedValue.geotrace_value != null ->
        typedValue.geotrace_value.points.joinToString("; ") { formatGeoPoint(it) }
      typedValue.geoshape_value != null ->
        typedValue.geoshape_value.points.joinToString("; ") { formatGeoPoint(it) }
      else -> ""
    }

  internal fun formatGeoPoint(gp: GeoPoint): String =
    "${formatDouble(gp.latitude)} ${formatDouble(gp.longitude)} ${formatDouble(gp.altitude_meters ?: 0.0)} ${formatDouble(gp.accuracy_meters ?: 0.0)}"

  internal fun formatDouble(value: Double): String {
    val asLong = value.toLong()
    return if (value == asLong.toDouble()) {
      asLong.toString()
    } else {
      value.toString()
    }
  }

  internal fun formatInstantIso8601(instant: Instant): String = formatIsoInstant(instant)
}
