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
package org.openforis.collectone.ui

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.media.MediaCapture
import org.openforis.collectone.core.forms.temporal.formatIsoInstant
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.ui.resources.Res
import org.openforis.collectone.ui.resources.forms_no
import org.openforis.collectone.ui.resources.forms_polygon_vertex_count
import org.openforis.collectone.ui.resources.forms_trace_point_count
import org.openforis.collectone.ui.resources.forms_unanswered
import org.openforis.collectone.ui.resources.forms_yes

/** The words [formatFieldValue] needs, so the same formatting serves English data and the UI. */
private class FieldValueWords(
  val unanswered: String,
  val yes: String,
  val no: String,
  val tracePoints: (Int) -> String,
  val polygonVertices: (Int) -> String,
)

/** English words, for answer summaries stored as data (e.g. a submission's field entries). */
private val EnglishFieldValueWords =
  FieldValueWords(
    unanswered = "(Unanswered)",
    yes = "Yes",
    no = "No",
    tracePoints = { "$it trace points" },
    polygonVertices = { "$it polygon vertices" },
  )

/**
 * Formats a [FieldValue] into a human-readable English summary string. Hosts use it to store answer
 * summaries as data; the form UI shows the localized [fieldValueDisplayText] instead.
 */
fun formatFieldValueForDisplay(value: FieldValue?, dataType: DataType): String =
  formatFieldValue(value, dataType, EnglishFieldValueWords)

/**
 * Formats a [FieldValue] into a human-readable summary in the current locale, for read-only
 * displays and review cards.
 */
@Composable
fun fieldValueDisplayText(value: FieldValue?, dataType: DataType): String {
  // Plurals need their count up front; a value holds at most one geometry, so the resolved
  // phrases always match the count formatFieldValue asks for.
  val traceCount = value?.scalar_value?.geotrace_value?.points?.size ?: 0
  val shapeCount = value?.scalar_value?.geoshape_value?.points?.size ?: 0
  val tracePoints =
    pluralStringResource(Res.plurals.forms_trace_point_count, traceCount, traceCount)
  val polygonVertices =
    pluralStringResource(Res.plurals.forms_polygon_vertex_count, shapeCount, shapeCount)
  val words =
    FieldValueWords(
      unanswered = stringResource(Res.string.forms_unanswered),
      yes = stringResource(Res.string.forms_yes),
      no = stringResource(Res.string.forms_no),
      tracePoints = { tracePoints },
      polygonVertices = { polygonVertices },
    )
  return formatFieldValue(value, dataType, words)
}

private fun formatFieldValue(
  value: FieldValue?,
  dataType: DataType,
  words: FieldValueWords,
): String {
  if (value == null) return words.unanswered
  val list = value.list_value
  if (list != null) {
    return if (list.values.isEmpty()) words.unanswered
    else list.values.mapNotNull { it.string_value }.joinToString(", ")
  }
  val scalar = value.scalar_value ?: return words.unanswered
  return formatScalarValue(value, scalar, dataType, words) ?: words.unanswered
}

private fun formatScalarValue(
  value: FieldValue,
  scalar: org.openforis.collectone.proto.forms.TypedValue,
  dataType: DataType,
  words: FieldValueWords,
): String? =
  when (dataType) {
    DataType.DATA_TYPE_BOOLEAN -> scalar.bool_value?.let { if (it) words.yes else words.no }
    DataType.DATA_TYPE_INT32 -> (scalar.int32_value ?: scalar.int64_value?.toInt())?.toString()
    DataType.DATA_TYPE_INT64 -> (scalar.int64_value ?: scalar.int32_value?.toLong())?.toString()
    DataType.DATA_TYPE_DOUBLE -> scalar.double_value?.toString()
    DataType.DATA_TYPE_DATE -> formatDateScalar(scalar.date_value)
    DataType.DATA_TYPE_TIME ->
      scalar.time_value?.let { t -> formatTimeOfDay(t.hours, t.minutes, t.seconds) }
    DataType.DATA_TYPE_DATETIME -> scalar.timestamp_value?.let(::formatIsoInstant)
    DataType.DATA_TYPE_GEOPOINT ->
      scalar.geopoint_value?.let { gp ->
        "${gp.latitude}, ${gp.longitude} (±${gp.accuracy_meters}m)"
      }
    DataType.DATA_TYPE_GEOTRACE ->
      scalar.geotrace_value?.let { gt -> words.tracePoints(gt.points.size) }
    DataType.DATA_TYPE_GEOSHAPE ->
      scalar.geoshape_value?.let { gs -> words.polygonVertices(gs.points.size) }
    DataType.DATA_TYPE_BINARY -> MediaCapture.attachmentFileName(value)
    else -> formatFallbackScalar(scalar, words)
  }

private fun formatDateScalar(date: com.google.type.Date?): String? =
  date
    ?.takeIf { it.year > 0 }
    ?.let { d ->
      "${d.year.toString().padStart(4, '0')}-${d.month.toString().padStart(2, '0')}-${d.day.toString().padStart(2, '0')}"
    }

private fun formatFallbackScalar(
  scalar: org.openforis.collectone.proto.forms.TypedValue,
  words: FieldValueWords,
): String? =
  scalar.string_value?.takeIf { it.isNotEmpty() }
    ?: scalar.int64_value?.toString()
    ?: scalar.int32_value?.toString()
    ?: scalar.double_value?.toString()
    ?: scalar.bool_value?.let { if (it) words.yes else words.no }

/**
 * A time of day as collectors read it: 24-hour `HH:MM`, or `HH:MM:SS` when [seconds] isn't zero.
 * Time questions are answered to the minute, so seconds only appear on answers recorded elsewhere.
 */
internal fun formatTimeOfDay(hours: Int, minutes: Int, seconds: Int = 0): String {
  fun two(value: Int) = value.toString().padStart(2, '0')
  return if (seconds == 0) "${two(hours)}:${two(minutes)}"
  else "${two(hours)}:${two(minutes)}:${two(seconds)}"
}
