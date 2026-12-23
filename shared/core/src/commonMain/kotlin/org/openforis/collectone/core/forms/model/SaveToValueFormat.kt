/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.core.forms.model

import com.google.type.Date
import org.openforis.collectone.core.forms.temporal.formatIsoInstant
import org.openforis.collectone.core.forms.temporal.formatIsoTime
import org.openforis.collectone.proto.forms.TypedValue

private const val YEAR_DIGITS = 4
private const val MONTH_AND_DAY_DIGITS = 2

/**
 * Formats an ODK Entities `save_to` [value] ([EntityState.properties]) as the plain string stored
 * in the properties of a map feature (and shown in data tables and map feature details), using ISO
 * 8601 for temporal values and `latitude longitude` (joined with `; `) for geometries. A value with
 * nothing set, or a date without a year, formats as `""`.
 */
public fun formatSaveToValue(value: TypedValue): String =
  value.string_value
    ?: value.double_value?.toString()
    ?: value.int64_value?.toString()
    ?: value.int32_value?.toString()
    ?: value.bool_value?.toString()
    ?: value.date_value?.let(::formatSaveToDate)
    ?: value.time_value?.let(::formatIsoTime)
    ?: value.timestamp_value?.let(::formatIsoInstant)
    ?: value.geopoint_value?.let { "${it.latitude} ${it.longitude}" }
    ?: value.geoshape_value?.points?.joinToString("; ") { "${it.latitude} ${it.longitude}" }
    ?: value.geotrace_value?.points?.joinToString("; ") { "${it.latitude} ${it.longitude}" }
    ?: ""

private fun formatSaveToDate(date: Date): String =
  if (date.year > 0) {
    "${date.year.toString().padStart(YEAR_DIGITS, '0')}-" +
      "${date.month.toString().padStart(MONTH_AND_DAY_DIGITS, '0')}-" +
      date.day.toString().padStart(MONTH_AND_DAY_DIGITS, '0')
  } else {
    ""
  }
