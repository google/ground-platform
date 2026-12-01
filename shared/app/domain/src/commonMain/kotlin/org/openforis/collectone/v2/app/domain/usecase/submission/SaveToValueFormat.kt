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
package org.openforis.collectone.v2.app.domain.usecase.submission

import openforis.collectone.v1.forms.TypedValue
import org.openforis.collectone.v2.core.forms.temporal.formatIsoInstant
import org.openforis.collectone.v2.core.forms.temporal.formatIsoTime

/**
 * Formats an ODK Entities `save_to` [TypedValue] into the plain string stored in entity properties
 * (and shown in Web data tables and entity detail cards), using ISO-8601 for temporal values.
 */
internal fun formatSaveToValue(v: TypedValue): String =
  when {
    v.string_value != null -> v.string_value.orEmpty()
    v.double_value != null -> v.double_value.toString()
    v.int64_value != null -> v.int64_value.toString()
    v.int32_value != null -> v.int32_value.toString()
    v.bool_value != null -> v.bool_value.toString()
    v.date_value != null -> {
      val d = v.date_value!!
      if (d.year > 0) {
        "${d.year.toString().padStart(4, '0')}-${d.month.toString().padStart(2, '0')}-${d.day.toString().padStart(2, '0')}"
      } else {
        ""
      }
    }
    v.time_value != null -> formatIsoTime(v.time_value!!)
    v.timestamp_value != null -> formatIsoInstant(v.timestamp_value!!)
    v.geopoint_value != null -> "${v.geopoint_value!!.latitude} ${v.geopoint_value!!.longitude}"
    v.geoshape_value != null ->
      v.geoshape_value!!.points.joinToString("; ") { "${it.latitude} ${it.longitude}" }
    v.geotrace_value != null ->
      v.geotrace_value!!.points.joinToString("; ") { "${it.latitude} ${it.longitude}" }
    else -> ""
  }
