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
import okio.ByteString
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.encodeUtf8
import openforis.collectone.v1.forms.DataType
import openforis.collectone.v1.forms.GeoPoint
import openforis.collectone.v1.forms.GeoShape
import openforis.collectone.v1.forms.GeoTrace
import openforis.collectone.v1.forms.TypedValue
import org.openforis.collectone.core.forms.temporal.formatIsoInstantWithMillis
import org.openforis.collectone.core.forms.temporal.formatIsoTime
import org.openforis.collectone.core.forms.temporal.parseIsoOffsetSeconds
import org.openforis.collectone.core.forms.temporal.toCivilDate

/**
 * The text of scalar values in instance XML, parsed and formatted: binary content, geopoints,
 * traces and shapes, numbers, booleans, dates, times of day, and instants.
 */
internal object RecordInstanceScalarText {
  private data class ParsedTimeAndOffset(val timePart: String, val offsetSeconds: Long)

  /**
   * Parses the text of one instance node into a [TypedValue] of [explicitType], or of a type
   * inferred from the text when [explicitType] is `null`.
   *
   * Blank or malformed text for a typed (non-string) field gives an unset [TypedValue] (no member
   * of the `value` oneof set), so unanswered or invalid external import values are dropped rather
   * than coerced into `0`, `false`, a zero date, or `0 0`. ODK XForms spec, "Bind Attributes":
   * `required` asks for a non-empty value, so an empty node is how an instance represents "no
   * answer". An unset value formats back to empty text ([formatScalarValue]), so the empty element
   * survives XML -> proto -> XML.
   */
  internal fun parseScalarValue(text: String, explicitType: DataType?): TypedValue {
    if (explicitType != null) {
      return parseExplicitTypedValue(text, explicitType)
    }

    // Heuristic inference when no explicit schema DataType is provided
    if (text.isEmpty()) {
      return TypedValue(string_value = "")
    }

    // Check for GeoShape / GeoTrace (semicolon-separated coordinate list)
    if (text.contains(';')) {
      val points =
        text
          .split(';')
          .map { it.trim() }
          .filter { it.isNotEmpty() }
          .mapNotNull { tryParseGeoPoint(it) }
      if (points.size >= 2 && points.size == text.split(';').count { it.isNotBlank() }) {
        val first = points.first()
        val last = points.last()
        return if (
          points.size >= 3 && first.latitude == last.latitude && first.longitude == last.longitude
        ) {
          TypedValue(geoshape_value = GeoShape(points = points))
        } else {
          TypedValue(geotrace_value = GeoTrace(points = points))
        }
      }
    }

    // Check for single GeoPoint ("lat lon alt acc" or "lat lon")
    tryParseGeoPoint(text)?.let {
      val tokens = text.trim().split(WHITESPACE_REGEX)
      if (tokens.size == 4 || (tokens.size == 2 && tokens.all { t -> t.contains('.') })) {
        return TypedValue(geopoint_value = it)
      }
    }

    // Check for ISO-8601 DateTime (YYYY-MM-DDTHH:MM:SS...)
    if (ISO_INSTANT_REGEX.matches(text)) {
      tryParseIsoInstant(text)?.let {
        return TypedValue(timestamp_value = it)
      }
    }

    // Check for ISO Date (YYYY-MM-DD)
    if (ISO_DATE_REGEX.matches(text)) {
      tryParseDate(text)?.let {
        return TypedValue(date_value = it)
      }
    }

    // Check for ISO Time (HH:MM:SS or HH:MM:SS.sss)
    if (ISO_TIME_REGEX.matches(text)) {
      tryParseTimeOfDay(text)?.let {
        return TypedValue(time_value = it)
      }
    }

    // Check for Boolean
    if (text == "true" || text == "false") {
      return TypedValue(bool_value = text.toBoolean())
    }

    // Check for Integer
    if (INT_REGEX.matches(text)) {
      val longVal = text.toLongOrNull()
      if (longVal != null) {
        return if (longVal in Int.MIN_VALUE..Int.MAX_VALUE) {
          TypedValue(int32_value = longVal.toInt())
        } else {
          TypedValue(int64_value = longVal)
        }
      }
    }

    // Check for Double
    if (DECIMAL_REGEX.matches(text)) {
      text.toDoubleOrNull()?.let {
        return TypedValue(double_value = it)
      }
    }

    return TypedValue(string_value = text)
  }

  internal fun formatScalarValue(typed: TypedValue): String =
    when {
      typed.string_value != null -> typed.string_value
      typed.int32_value != null -> typed.int32_value.toString()
      typed.int64_value != null -> typed.int64_value.toString()
      typed.double_value != null -> formatDouble(typed.double_value)
      typed.bool_value != null -> typed.bool_value.toString()
      typed.date_value != null -> formatDate(typed.date_value)
      typed.time_value != null -> formatTimeOfDay(typed.time_value)
      typed.timestamp_value != null -> formatIsoInstant(typed.timestamp_value)
      typed.geopoint_value != null -> formatGeoPoint(typed.geopoint_value)
      typed.geotrace_value != null ->
        typed.geotrace_value.points.joinToString("; ") { formatGeoPoint(it) }
      typed.geoshape_value != null ->
        typed.geoshape_value.points.joinToString("; ") { formatGeoPoint(it) }
      typed.binary_value != null -> formatBinaryValue(typed.binary_value)
      else -> ""
    }

  private const val BASE64_BINARY_PREFIX = "base64:"

  /**
   * Formats a [DataType.TYPE_BINARY] value for XForms submission XML.
   *
   * Per the ODK / OpenRosa Form Submission API (used by ODK Collect, KoboToolbox, and Enketo),
   * binary fields store the attachment **filename** in the XML element (`<photo>image.jpg</photo>`)
   * while the media bytes travel as a separate `multipart/form-data` part. When [bytes] is a valid
   * printable UTF-8 string (and does not itself start with [BASE64_BINARY_PREFIX]), it is emitted
   * verbatim as the attachment filename. When [bytes] holds raw binary data (non-UTF-8 sequences or
   * XML-invalid control bytes), calling `ByteString.utf8()` would silently corrupt non-UTF-8 bytes
   * into `U+FFFD`; we instead emit a `base64:`-prefixed payload so standalone XML serialization
   * still round-trips byte-for-byte.
   */
  private fun formatBinaryValue(bytes: ByteString): String {
    if (bytes.size == 0) return ""
    val decoded = bytes.utf8()
    val roundTripsAsPrintableUtf8 =
      !decoded.startsWith(BASE64_BINARY_PREFIX) &&
        !decoded.contains('\uFFFD') &&
        decoded.encodeUtf8() == bytes &&
        decoded.all { ch -> ch >= ' ' || ch == '\t' || ch == '\n' || ch == '\r' }
    return if (roundTripsAsPrintableUtf8) {
      decoded
    } else {
      BASE64_BINARY_PREFIX + bytes.base64()
    }
  }

  private fun parseExplicitTypedValue(text: String, explicitType: DataType): TypedValue {
    if (explicitType in STRING_BACKED_TYPES) return TypedValue(string_value = text)
    if (text.isBlank()) return TypedValue()
    val trimmed = text.trim()
    val parsed =
      when (explicitType) {
        DataType.TYPE_INT32 -> trimmed.toIntOrNull()?.let { TypedValue(int32_value = it) }
        DataType.TYPE_INT64 -> trimmed.toLongOrNull()?.let { TypedValue(int64_value = it) }
        DataType.TYPE_DOUBLE ->
          trimmed.toDoubleOrNull()?.takeIf { it.isFinite() }?.let { TypedValue(double_value = it) }
        DataType.TYPE_BOOLEAN -> tryParseBoolean(trimmed)?.let { TypedValue(bool_value = it) }
        DataType.TYPE_BINARY -> parseBinaryValue(text)
        else -> parseTemporalOrGeoValue(trimmed, explicitType)
      }
    return parsed ?: TypedValue()
  }

  private fun parseTemporalOrGeoValue(trimmed: String, explicitType: DataType): TypedValue? =
    when (explicitType) {
      DataType.TYPE_DATE -> tryParseDate(trimmed)?.let { TypedValue(date_value = it) }
      DataType.TYPE_TIME -> tryParseTimeOfDay(trimmed)?.let { TypedValue(time_value = it) }
      DataType.TYPE_DATETIME ->
        tryParseIsoInstant(trimmed)?.let { TypedValue(timestamp_value = it) }
      DataType.TYPE_GEOPOINT -> tryParseGeoPoint(trimmed)?.let { TypedValue(geopoint_value = it) }
      DataType.TYPE_GEOTRACE ->
        tryParseGeoPoints(trimmed)?.let { TypedValue(geotrace_value = GeoTrace(points = it)) }
      DataType.TYPE_GEOSHAPE ->
        tryParseGeoPoints(trimmed)?.let { TypedValue(geoshape_value = GeoShape(points = it)) }
      else -> TypedValue(string_value = trimmed)
    }

  private fun parseBinaryValue(text: String): TypedValue {
    if (text.startsWith(BASE64_BINARY_PREFIX)) {
      val payload = text.removePrefix(BASE64_BINARY_PREFIX).decodeBase64() ?: return TypedValue()
      return TypedValue(binary_value = payload)
    }
    return TypedValue(binary_value = text.encodeUtf8())
  }

  // --- Geospatial Formatting & Parsing ---

  private fun formatGeoPoint(pt: GeoPoint): String =
    "${formatDouble(pt.latitude)} ${formatDouble(pt.longitude)} ${formatDouble(pt.altitude_meters ?: 0.0)} ${formatDouble(pt.accuracy_meters ?: 0.0)}"

  private fun tryParseGeoPoint(text: String): GeoPoint? {
    val parts = text.trim().split(WHITESPACE_REGEX)
    if (parts.size < 2 || parts.size > 4) {
      return null
    }
    val lat = parts[0].toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
    val lon = parts[1].toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
    if (lat < -90.0 || lat > 90.0 || lon < -180.0 || lon > 180.0) {
      return null
    }
    val alt =
      if (parts.size >= 3) {
        parts[2].toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
      } else {
        null
      }
    val acc =
      if (parts.size >= 4) {
        parts[3].toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
      } else {
        null
      }
    return GeoPoint(latitude = lat, longitude = lon, altitude_meters = alt, accuracy_meters = acc)
  }

  private fun tryParseGeoPoints(text: String): List<GeoPoint>? {
    val tokens = text.split(';').map { it.trim() }.filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return null
    val points = tokens.map { tryParseGeoPoint(it) ?: return null }
    return points
  }

  private fun formatDouble(value: Double): String {
    val asLong = value.toLong()
    return if (value == asLong.toDouble()) asLong.toString() else value.toString()
  }

  private fun tryParseBoolean(text: String): Boolean? =
    when (text.trim().lowercase()) {
      "true",
      "1",
      "yes" -> true
      "false",
      "0",
      "no" -> false
      else -> null
    }

  // --- Date / Time / Instant Pure-Kotlin Formatting & Parsing ---

  internal fun formatDate(date: Date): String = date.toCivilDate().toIsoString()

  internal fun tryParseDate(text: String): Date? {
    val parts = text.trim().split('-')
    if (parts.size < 3) return null
    val year = parts[0].toIntOrNull()?.takeIf { it > 0 }
    val month = parts[1].toIntOrNull()?.takeIf { it in 1..12 }
    val day = parts[2].take(2).toIntOrNull()?.takeIf { it in 1..31 }
    return if (year != null && month != null && day != null) {
      Date(year = year, month = month, day = day)
    } else {
      null
    }
  }

  private fun formatTimeOfDay(time: TimeOfDay): String = formatIsoTime(time)

  private fun tryParseTimeOfDay(text: String): TimeOfDay? {
    val clean = text.trim().substringBefore('Z').substringBefore('+').substringBefore('-')
    val parts = clean.split(':')
    if (parts.size < 2) return null
    val hours = parts[0].toIntOrNull()?.takeIf { it in 0..23 }
    val minutes = parts[1].toIntOrNull()?.takeIf { it in 0..59 }
    val secParts = parts.getOrNull(2)?.split('.').orEmpty()
    val seconds = if (secParts.isEmpty()) 0 else secParts[0].toIntOrNull()?.takeIf { it in 0..59 }
    val nanos = if (secParts.size < 2) 0 else secParts[1].padEnd(9, '0').take(9).toIntOrNull()
    val validHm = hours != null && minutes != null
    val validSn = seconds != null && nanos != null
    return if (validHm && validSn) {
      TimeOfDay(hours = hours, minutes = minutes, seconds = seconds, nanos = nanos)
    } else {
      null
    }
  }

  internal fun formatIsoInstant(instant: Instant): String = formatIsoInstantWithMillis(instant)

  internal fun tryParseIsoInstant(text: String): Instant? {
    val clean = text.trim()
    val tIndex = clean.indexOf('T').takeIf { it >= 0 } ?: clean.indexOf(' ')
    return if (tIndex < 0) {
      tryParseDate(clean)?.let { ofEpochSecond(it.toCivilDate().toEpochDays() * 86400L, 0L) }
    } else {
      val date = tryParseDate(clean.substring(0, tIndex))
      val parsedTimeAndOffset = extractTimeAndOffset(clean.substring(tIndex + 1))
      val time = tryParseTimeOfDay(parsedTimeAndOffset.timePart)
      if (date != null && time != null) {
        val days = date.toCivilDate().toEpochDays()
        val totalSeconds =
          days * 86400L + time.hours * 3600L + time.minutes * 60L + time.seconds -
            parsedTimeAndOffset.offsetSeconds
        ofEpochSecond(totalSeconds, time.nanos.toLong())
      } else {
        null
      }
    }
  }

  private fun extractTimeAndOffset(rawTimeAndZone: String): ParsedTimeAndOffset {
    if (rawTimeAndZone.endsWith("Z", ignoreCase = true)) {
      return ParsedTimeAndOffset(rawTimeAndZone.dropLast(1), 0L)
    }
    val plusIdx = rawTimeAndZone.indexOf('+')
    val minusIdx = rawTimeAndZone.lastIndexOf('-')
    val signIdx = maxOf(plusIdx, minusIdx)
    if (signIdx > 0) {
      val sign = if (rawTimeAndZone[signIdx] == '+') 1 else -1
      val offsetStr = rawTimeAndZone.substring(signIdx + 1)
      val offsetSeconds = sign * parseIsoOffsetSeconds(offsetStr)
      return ParsedTimeAndOffset(rawTimeAndZone.substring(0, signIdx), offsetSeconds)
    }
    return ParsedTimeAndOffset(rawTimeAndZone, 0L)
  }

  internal val WHITESPACE_REGEX = Regex("\\s+")

  /**
   * Types whose values are kept as `string_value`, where blank text is a valid (empty) string
   * rather than a missing typed value. Every type [parseScalarValue] has no typed parser for is
   * here, because it also stores those as strings.
   */
  private val STRING_BACKED_TYPES =
    setOf(
      DataType.DATA_TYPE_UNSPECIFIED,
      DataType.TYPE_STRING,
      DataType.TYPE_SELECT_ONE,
      DataType.TYPE_SELECT_MULTIPLE,
      DataType.TYPE_MESSAGE,
    )

  private val ISO_INSTANT_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}[T ]\\d{2}:\\d{2}:\\d{2}.*$")

  private val ISO_DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")

  private val ISO_TIME_REGEX = Regex("^\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?$")

  private val INT_REGEX = Regex("^-?\\d+$")

  private val DECIMAL_REGEX = Regex("^-?\\d+\\.\\d+$")
}
