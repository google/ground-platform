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

import com.google.type.Date
import com.google.type.TimeOfDay
import com.squareup.wire.Instant
import com.squareup.wire.ofEpochSecond
import org.openforis.collectone.core.forms.temporal.parseIsoOffsetSeconds
import org.openforis.collectone.core.forms.temporal.toCivilDate
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.proto.forms.GeoShape
import org.openforis.collectone.proto.forms.GeoTrace
import org.openforis.collectone.proto.forms.TypedValue

/**
 * Parses the text of XForms values into typed values: dates, times, timestamps, and geopoints,
 * geotraces, and geoshapes.
 */
internal object XFormsLiteralParser {
  /**
   * Parses a default value from the primary instance as [dataType]. Unparsable numbers become 0 and
   * booleans false, but unparsable dates, times, and geometry are kept as the original string so no
   * authored text is lost on the round trip.
   */
  // Flat when dispatcher mapping each DataType enum branch to its literal parser.
  @Suppress("CyclomaticComplexMethod")
  internal fun parseTypedLiteral(text: String, dataType: DataType): TypedValue =
    when (dataType) {
      DataType.DATA_TYPE_INT32 -> TypedValue(int32_value = text.toIntOrNull() ?: 0)
      DataType.DATA_TYPE_INT64 -> TypedValue(int64_value = text.toLongOrNull() ?: 0L)
      DataType.DATA_TYPE_DOUBLE -> TypedValue(double_value = text.toDoubleOrNull() ?: 0.0)
      DataType.DATA_TYPE_BOOLEAN ->
        TypedValue(bool_value = text.lowercase() == "true" || text == "1")
      DataType.DATA_TYPE_DATE ->
        parseDateLiteral(text)?.let { TypedValue(date_value = it) }
          ?: TypedValue(string_value = text)
      DataType.DATA_TYPE_TIME ->
        parseTimeLiteral(text)?.let { TypedValue(time_value = it) }
          ?: TypedValue(string_value = text)
      DataType.DATA_TYPE_DATETIME ->
        parseTimestampLiteral(text)?.let { TypedValue(timestamp_value = it) }
          ?: TypedValue(string_value = text)
      DataType.DATA_TYPE_GEOPOINT ->
        parseGeoPointString(text)?.let { TypedValue(geopoint_value = it) }
          ?: TypedValue(string_value = text)
      DataType.DATA_TYPE_GEOTRACE ->
        parseGeoTraceString(text)?.let { TypedValue(geotrace_value = it) }
          ?: TypedValue(string_value = text)
      DataType.DATA_TYPE_GEOSHAPE ->
        parseGeoShapeString(text)?.let { TypedValue(geoshape_value = it) }
          ?: TypedValue(string_value = text)
      else -> TypedValue(string_value = text)
    }

  /**
   * Parses `YYYY-MM-DD` (XML Schema `date`), ignoring anything after the day such as a time zone or
   * a `T...` time. Doesn't check that the date exists.
   */
  internal fun parseDateLiteral(text: String): Date? {
    val parts = text.trim().split('-')
    val y = parts.getOrNull(0)?.toIntOrNull()
    val m = parts.getOrNull(1)?.toIntOrNull()
    val d = parts.getOrNull(2)?.take(2)?.toIntOrNull()
    return if (y != null && m != null && d != null) Date(year = y, month = m, day = d) else null
  }

  /**
   * Parses `HH:MM[:SS[.fraction]]` (XML Schema `time`), dropping any zone designator: a time of day
   * has no date to apply an offset to. Fractions keep up to nanosecond precision.
   */
  internal fun parseTimeLiteral(text: String): TimeOfDay? {
    val clean = text.trim().substringBefore('Z').substringBefore('+').substringBefore('-')
    val parts = clean.split(':')
    val h = parts.getOrNull(0)?.toIntOrNull()
    val m = parts.getOrNull(1)?.toIntOrNull()
    if (h == null || m == null) return null
    val secParts = if (parts.size >= 3) parts[2].split('.') else listOf("0")
    val s = secParts[0].toIntOrNull() ?: 0
    val nanos =
      if (secParts.size > 1) {
        secParts[1].padEnd(9, '0').take(9).toIntOrNull() ?: 0
      } else {
        0
      }
    return TimeOfDay(hours = h, minutes = m, seconds = s, nanos = nanos)
  }

  /**
   * Parses an XML Schema `dateTime` (`YYYY-MM-DDTHH:MM:SS[.fraction][Z|±HH:MM]`) as an instant; a
   * value without a zone designator is read as UTC. Returns `null` for anything else, including a
   * bare date.
   */
  internal fun parseTimestampLiteral(text: String): Instant? {
    val datePart = text.substringBefore('T')
    val timePart = text.substringAfter('T', "")
    val date = if (timePart.isNotEmpty()) parseDateLiteral(datePart) else null
    val time = if (date != null) parseTimeLiteral(timePart) else null
    if (date == null || time == null) return null
    return runCatching {
      val epochDays = date.toCivilDate().toEpochDays()
      val epochSeconds = epochDays * 86400L + time.hours * 3600L + time.minutes * 60L + time.seconds
      ofEpochSecond(epochSeconds - zoneOffsetSeconds(timePart), time.nanos.toLong())
    }
      .getOrNull()
  }

  /**
   * Signed seconds of the zone designator ending [timeAndZone] (`Z`, `+HH:MM` or `-HH:MM`; XML
   * Schema 1.0 part 2, section 3.2.7), or 0 when it has none. Matches how record values are read
   * (`RecordInstanceScalarText.tryParseIsoInstant`), so a default and an answer written with the
   * same offset name the same instant.
   */
  private fun zoneOffsetSeconds(timeAndZone: String): Long {
    if (timeAndZone.endsWith("Z", ignoreCase = true)) return 0L
    val signIdx = maxOf(timeAndZone.indexOf('+'), timeAndZone.lastIndexOf('-'))
    if (signIdx <= 0) return 0L
    val sign = if (timeAndZone[signIdx] == '+') 1 else -1
    return sign * parseIsoOffsetSeconds(timeAndZone.substring(signIdx + 1))
  }

  /**
   * Parses ODK geopoint text, `lat lon [altitude [accuracy]]` separated by whitespace. Missing
   * altitude and accuracy stay `null` here, unlike `XPathValue.parseGeoPointString`, which reads
   * them as 0 for computed values.
   */
  internal fun parseGeoPointString(text: String): GeoPoint? {
    val parts = text.trim().split(XFormsParseRules.WHITESPACE_REGEX).filter { it.isNotEmpty() }
    val lat = parts.getOrNull(0)?.toDoubleOrNull()
    val lon = parts.getOrNull(1)?.toDoubleOrNull()
    return if (lat != null && lon != null) {
      GeoPoint(
        latitude = lat,
        longitude = lon,
        altitude_meters = parts.getOrNull(2)?.toDoubleOrNull(),
        accuracy_meters = parts.getOrNull(3)?.toDoubleOrNull(),
      )
    } else null
  }

  /** Parses ODK geotrace text: geopoints separated by `;`, skipping unparsable points. */
  internal fun parseGeoTraceString(text: String): GeoTrace? {
    val points =
      text
        .split(';')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .mapNotNull { parseGeoPointString(it) }
    if (points.isEmpty()) return null
    return GeoTrace(points = points)
  }

  /**
   * Parses ODK geoshape text like [parseGeoTraceString]; the closing point that repeats the first
   * one is kept as written.
   */
  internal fun parseGeoShapeString(text: String): GeoShape? {
    val points =
      text
        .split(';')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .mapNotNull { parseGeoPointString(it) }
    if (points.isEmpty()) return null
    return GeoShape(points = points)
  }
}
