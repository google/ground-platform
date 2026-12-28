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
package org.openforis.collectone.core.forms.xpath.model

import com.google.type.Date
import com.google.type.TimeOfDay
import com.squareup.wire.Instant
import com.squareup.wire.ofEpochSecond
import kotlin.math.floor
import kotlin.math.roundToLong
import org.openforis.collectone.core.forms.temporal.CivilDate
import org.openforis.collectone.core.forms.temporal.formatIsoInstant
import org.openforis.collectone.core.forms.temporal.formatIsoTime
import org.openforis.collectone.core.forms.temporal.parseIsoOffsetSeconds
import org.openforis.collectone.core.forms.temporal.toCivilDate
import org.openforis.collectone.core.forms.temporal.toProtoDate

/**
 * Pure Kotlin Multiplatform civil calendar and ISO-8601 date/time utilities for XPath temporal
 * arithmetic and XForms date formatting (`format-date`, `format-date-time`, `decimal-date-time`,
 * `decimal-time`, `today`, `now`).
 */
internal object XPathTemporal {

  private val SHORT_MONTH_NAMES =
    arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

  // 1970-01-01 was a Thursday (day of week index 4 if Sun=0..Sat=6)
  private val SHORT_WEEKDAY_NAMES = arrayOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

  /** Converts a proleptic Gregorian calendar date to epoch days since 1970-01-01. */
  fun dateToEpochDays(year: Int, month: Int, day: Int): Long =
    CivilDate(year, month, day).toEpochDays()

  /** Converts epoch days since 1970-01-01 to a [Date] message. */
  fun epochDaysToDate(epochDays: Long): Date = CivilDate.fromEpochDays(epochDays).toProtoDate()

  /** Returns the day of week name (`Sun`..`Sat`) for epoch days since 1970-01-01. */
  fun dayOfWeekShortName(epochDays: Long): String {
    // 1970-01-01 (day 0) is Thursday (index 4)
    val idx = ((epochDays + 4L) % 7L + 7L).toInt() % 7
    return SHORT_WEEKDAY_NAMES[idx]
  }

  /**
   * A date as the number XForms uses for date arithmetic: whole days since 1970-01-01 (ODK XForms
   * spec, "Data Types": dates convert to numbers of days since the epoch).
   */
  fun dateToEpochDays(date: Date): Double =
    dateToEpochDays(date.year, date.month, date.day).toDouble()

  /** An instant as fractional days since 1970-01-01T00:00Z, so `decimal-date-time()` math works. */
  fun timestampToEpochDays(instant: Instant): Double =
    (instant.getEpochSecond().toDouble() + instant.getNano().toDouble() / 1_000_000_000.0) / 86400.0

  /**
   * A time of day as the fraction of a day elapsed since midnight (`0.5` is noon), matching
   * `decimal-time()` in the ODK XForms spec.
   */
  fun timeOfDayToDecimal(time: TimeOfDay): Double =
    (time.hours * 3600.0 +
      time.minutes * 60.0 +
      time.seconds.toDouble() +
      time.nanos / 1_000_000_000.0) / 86400.0

  fun formatDate(date: Date): String = date.toCivilDate().toIsoString()

  fun formatTime(time: TimeOfDay): String = formatIsoTime(time)

  fun formatTimestamp(instant: Instant): String = formatIsoInstant(instant)

  /** Parses an ISO-8601 date (`YYYY-MM-DD`) or date-time string into a [Date] if valid, or null. */
  fun tryParseDate(str: String): Date? {
    val trimmed = str.trim()
    val parts = trimmed.takeIf { it.length >= 10 }?.substring(0, 10)?.split('-')
    if (parts == null || parts.size != 3) return null
    val y = parts[0].toIntOrNull()
    val m = parts[1].toIntOrNull()?.takeIf { it in 1..12 }
    val d = parts[2].toIntOrNull()?.takeIf { it in 1..31 }
    return if (y != null && m != null && d != null) Date(year = y, month = m, day = d) else null
  }

  /**
   * Parses an ISO-8601 time (`HH:MM` or `HH:MM:SS` or `HH:MM:SS.sss`) into a [TimeOfDay] if valid.
   */
  fun tryParseTime(str: String): TimeOfDay? {
    val trimmed = str.trim()
    val timeOnly =
      if (trimmed.contains('T')) {
        trimmed.substringAfter('T').substringBefore('Z').substringBefore('+')
      } else {
        trimmed.substringBefore('Z').substringBefore('+')
      }
    val colonParts = timeOnly.split(':')
    if (colonParts.size < 2) return null
    val h = colonParts[0].toIntOrNull()?.takeIf { it in 0..23 }
    val m = colonParts[1].toIntOrNull()?.takeIf { it in 0..59 }
    val secAndNanos = parseSecondsAndNanos(colonParts.getOrNull(2))
    return if (h != null && m != null && secAndNanos != null) {
      TimeOfDay(hours = h, minutes = m, seconds = secAndNanos.first, nanos = secAndNanos.second)
    } else {
      null
    }
  }

  private fun parseSecondsAndNanos(secondsPart: String?): Pair<Int, Int>? {
    if (secondsPart == null) return 0 to 0
    val secParts = secondsPart.split('.')
    val s = secParts[0].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
    val nanos =
      if (secParts.size > 1) {
        secParts[1].take(9).padEnd(9, '0').toIntOrNull() ?: 0
      } else {
        0
      }
    return s to nanos
  }

  /**
   * Parses an ISO-8601 timestamp (`YYYY-MM-DDTHH:MM:SS[.sss][Z|+/-HH:MM]`) or date into epoch days.
   */
  fun tryParseToEpochDays(str: String): Double? {
    val trimmed = str.trim()
    val date = tryParseDate(trimmed) ?: return null
    val baseDays = dateToEpochDays(date)
    val timeAndOffset =
      if (trimmed.contains('T')) splitTimeAndOffset(trimmed.substringAfter('T')) else null
    val time = timeAndOffset?.let { tryParseTime(it.first) }
    return if (timeAndOffset == null || time == null) {
      baseDays
    } else {
      val timeSec =
        time.hours * 3600.0 +
          time.minutes * 60.0 +
          time.seconds.toDouble() +
          time.nanos / 1_000_000_000.0
      baseDays + (timeSec - timeAndOffset.second.toDouble()) / 86400.0
    }
  }

  private fun splitTimeAndOffset(afterT: String): Pair<String, Long> =
    when {
      afterT.endsWith('Z') || afterT.endsWith('z') -> afterT.dropLast(1) to 0L
      afterT.contains('+') ->
        afterT.substringBefore('+') to parseIsoOffsetSeconds(afterT.substringAfter('+'))
      afterT.lastIndexOf('-') > 0 -> {
        val idx = afterT.lastIndexOf('-')
        afterT.substring(0, idx) to -parseIsoOffsetSeconds(afterT.substring(idx + 1))
      }
      else -> afterT to 0L
    }

  /**
   * Formats a date or date-time using XForms `format-date` / `format-date-time` pattern tokens:
   * - `%Y`: 4-digit year
   * - `%y`: 2-digit year
   * - `%m`: 0-padded month (01-12)
   * - `%n`: numeric month (1-12)
   * - `%b`: short month name (Jan-Dec)
   * - `%d`: 0-padded day (01-31)
   * - `%e`: numeric day (1-31)
   * - `%a`: short weekday name (Sun-Sat)
   * - `%H`: 0-padded 24-hour (00-23)
   * - `%h`: numeric 24-hour (0-23)
   * - `%M`: 0-padded minute (00-59)
   * - `%S`: 0-padded second (00-59)
   * - `%3`: 0-padded milliseconds (000-999)
   */
  fun formatPattern(epochDays: Double, pattern: String): String {
    if (epochDays.isNaN()) return ""
    val wholeDays = floor(epochDays).toLong()
    val fracDay = epochDays - wholeDays.toDouble()
    val totalMillisInDay = (fracDay * 86400000.0).roundToLong().coerceIn(0L, 86399999L)
    val totalSecInDay = totalMillisInDay / 1000L
    val millis = (totalMillisInDay % 1000L).toInt()
    val hours = (totalSecInDay / 3600L).toInt()
    val minutes = ((totalSecInDay % 3600L) / 60L).toInt()
    val seconds = (totalSecInDay % 60L).toInt()

    val date = epochDaysToDate(wholeDays)
    val sb = StringBuilder()
    var i = 0
    while (i < pattern.length) {
      val c = pattern[i]
      if (c == '%' && i + 1 < pattern.length) {
        when (val token = pattern[i + 1]) {
          'Y' -> sb.append(date.year.toString().padStart(4, '0'))
          'y' -> sb.append((date.year % 100).toString().padStart(2, '0'))
          'm' -> sb.append(date.month.toString().padStart(2, '0'))
          'n' -> sb.append(date.month.toString())
          'b' -> sb.append(SHORT_MONTH_NAMES.getOrElse(date.month - 1) { "" })
          'd' -> sb.append(date.day.toString().padStart(2, '0'))
          'e' -> sb.append(date.day.toString())
          'a' -> sb.append(dayOfWeekShortName(wholeDays))
          'H' -> sb.append(hours.toString().padStart(2, '0'))
          'h' -> sb.append(hours.toString())
          'M' -> sb.append(minutes.toString().padStart(2, '0'))
          'S' -> sb.append(seconds.toString().padStart(2, '0'))
          '3' -> sb.append(millis.toString().padStart(3, '0'))
          '%' -> sb.append('%')
          else -> {
            sb.append('%')
            sb.append(token)
          }
        }
        i += 2
      } else {
        sb.append(c)
        i++
      }
    }
    return sb.toString()
  }

  /**
   * The instant [epochDays] fractional days after 1970-01-01T00:00Z; the inverse of
   * [timestampToEpochDays], rounded to the nearest nanosecond.
   */
  fun epochDaysToInstant(epochDays: Double): Instant {
    val totalSeconds = floor(epochDays * 86400.0).toLong()
    val nanos = ((epochDays * 86400.0 - totalSeconds.toDouble()) * 1_000_000_000.0).roundToLong()
    return ofEpochSecond(totalSeconds, nanos)
  }
}
