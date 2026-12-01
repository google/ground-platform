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
package org.openforis.collectone.v2.core.forms.serialization.json

import com.google.type.TimeOfDay
import com.squareup.wire.Instant
import com.squareup.wire.ofEpochSecond
import org.openforis.collectone.v2.core.forms.xpath.model.TemporalUtils

/** ISO 8601 and RFC 3339 text of dates, times of day, and timestamps in proto JSON. */
internal object ProtoJsonTemporal {
  private val ISO_DATE_REGEX = Regex("""^\d{4}-\d{2}-\d{2}$""")

  private val ISO_TIME_REGEX = Regex("""^\d{2}:\d{2}:\d{2}(?:\.\d{1,9})?$""")

  private val RFC3339_TIMESTAMP_REGEX =
    Regex("""^\d{4}-\d{2}-\d{2}[Tt]\d{2}:\d{2}:\d{2}(?:\.\d{1,9})?(?:[Zz]|[+-]\d{2}:\d{2})$""")

  internal fun isIsoDateLiteral(str: String): Boolean =
    ISO_DATE_REGEX.matches(str) && TemporalUtils.tryParseDate(str) != null

  internal fun isIsoTimeLiteral(str: String): Boolean =
    ISO_TIME_REGEX.matches(str) && TemporalUtils.tryParseTime(str) != null

  internal fun isRfc3339TimestampLiteral(str: String): Boolean =
    RFC3339_TIMESTAMP_REGEX.matches(str) && TemporalUtils.tryParseDate(str) != null

  internal fun looksLikeTemporalLiteral(str: String): Boolean =
    isIsoDateLiteral(str) || isIsoTimeLiteral(str) || isRfc3339TimestampLiteral(str)

  internal fun formatIsoTimeOfDay(time: TimeOfDay): String {
    val base =
      "${time.hours.toString().padStart(2, '0')}:${time.minutes.toString().padStart(2, '0')}:${time.seconds.toString().padStart(2, '0')}"
    val nano = time.nanos
    val frac =
      when {
        nano == 0 -> ""
        nano % 1_000_000 == 0 -> "." + (nano / 1_000_000).toString().padStart(3, '0')
        nano % 1_000 == 0 -> "." + (nano / 1_000).toString().padStart(6, '0')
        else -> "." + nano.toString().padStart(9, '0')
      }
    return "$base$frac"
  }

  internal fun formatRfc3339Timestamp(instant: Instant): String {
    val epochSec = instant.getEpochSecond()
    val nano = instant.getNano()
    val days = if (epochSec >= 0L) epochSec / 86400L else ((epochSec + 1L) / 86400L) - 1L
    val remSec = ((epochSec % 86400L) + 86400L) % 86400L
    val date = TemporalUtils.epochDaysToDate(days)
    val hours = (remSec / 3600L).toInt()
    val minutes = ((remSec % 3600L) / 60L).toInt()
    val seconds = (remSec % 60L).toInt()
    val dateStr = TemporalUtils.formatDate(date)
    val timeStr =
      "${hours.toString().padStart(2, '0')}:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    val fracStr =
      when {
        nano == 0 -> ""
        nano % 1_000_000 == 0 -> "." + (nano / 1_000_000).toString().padStart(3, '0')
        nano % 1_000 == 0 -> "." + (nano / 1_000).toString().padStart(6, '0')
        else -> "." + nano.toString().padStart(9, '0')
      }
    return "${dateStr}T${timeStr}${fracStr}Z"
  }

  internal fun parseRfc3339Timestamp(str: String): Instant {
    val trimmed = str.trim()
    val date =
      TemporalUtils.tryParseDate(trimmed)
        ?: throw IllegalArgumentException("Invalid RFC 3339 timestamp: $str")
    val baseDays = TemporalUtils.dateToEpochDays(date.year, date.month, date.day)
    if (!trimmed.contains('T') && !trimmed.contains('t')) {
      return ofEpochSecond(baseDays * 86400L, 0L)
    }
    val afterT = trimmed.substringAfter('T', trimmed.substringAfter('t'))
    var offsetSeconds = 0L
    val timePart: String
    if (afterT.endsWith('Z') || afterT.endsWith('z')) {
      timePart = afterT.dropLast(1)
    } else if (afterT.contains('+')) {
      timePart = afterT.substringBefore('+')
      offsetSeconds = parseTzOffset(afterT.substringAfter('+'))
    } else if (afterT.lastIndexOf('-') > 0) {
      val idx = afterT.lastIndexOf('-')
      timePart = afterT.substring(0, idx)
      offsetSeconds = -parseTzOffset(afterT.substring(idx + 1))
    } else {
      timePart = afterT
    }
    val time =
      TemporalUtils.tryParseTime(timePart)
        ?: throw IllegalArgumentException("Invalid time in RFC 3339 timestamp: $str")
    val epochSec =
      baseDays * 86400L + time.hours * 3600L + time.minutes * 60L + time.seconds.toLong() -
        offsetSeconds
    return ofEpochSecond(epochSec, time.nanos.toLong())
  }

  private fun parseTzOffset(tz: String): Long {
    val parts = tz.split(':')
    val h = parts.getOrNull(0)?.toLongOrNull() ?: 0L
    val m = parts.getOrNull(1)?.toLongOrNull() ?: 0L
    return h * 3600L + m * 60L
  }
}
