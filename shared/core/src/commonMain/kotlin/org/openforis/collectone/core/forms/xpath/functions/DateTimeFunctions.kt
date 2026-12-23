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
package org.openforis.collectone.core.forms.xpath.functions

import kotlin.math.floor
import org.openforis.collectone.core.forms.xpath.model.XPathTemporal
import org.openforis.collectone.core.forms.xpath.model.XPathValue

/** ODK XForms date and time functions (§6.5). */
internal object DateTimeFunctions {

  val table: Map<String, EagerFunctionSpec> = xpathFunctionTable {
    define("today", arity = 0..0) {
      val epochMillis = context.clockEpochMillis()
      val localMillis = epochMillis + context.utcOffsetMillis(epochMillis)
      val epochDays = floor(localMillis / 86400000.0).toLong()
      val date = XPathTemporal.epochDaysToDate(epochDays)
      XPathValue.DateVal(date)
    }
    define("now", arity = 0..0) {
      val epochDays = context.clockEpochMillis() / 86400000.0
      val instant = XPathTemporal.epochDaysToInstant(epochDays)
      XPathValue.TimestampVal(instant)
    }
    define("date", arity = 1..1) {
      // ODK XForms §6.5: returns empty string on unparsable strings or NaN instead of throwing.
      val arg = args[0].unwrapNodeSet()
      when (arg) {
        is XPathValue.DateVal -> arg
        else -> {
          val str = arg.toXPathString()
          XPathTemporal.tryParseDate(str)?.let {
            return@define XPathValue.DateVal(it)
          }
          val num = arg.toNumber()
          if (!num.isNaN()) {
            XPathValue.DateVal(XPathTemporal.epochDaysToDate(floor(num).toLong()))
          } else {
            XPathValue.Str("")
          }
        }
      }
    }
    define("date-time", arity = 1..1) {
      // ODK XForms §6.5: returns empty string on unparsable strings or NaN instead of throwing.
      val arg = args[0].unwrapNodeSet()
      when (arg) {
        is XPathValue.TimestampVal -> arg
        is XPathValue.DateVal ->
          XPathValue.TimestampVal(XPathTemporal.epochDaysToInstant(arg.toNumber()))
        else -> {
          val epochDays = XPathTemporal.tryParseToEpochDays(arg.toXPathString()) ?: arg.toNumber()
          if (!epochDays.isNaN()) {
            XPathValue.TimestampVal(XPathTemporal.epochDaysToInstant(epochDays))
          } else {
            XPathValue.Str("")
          }
        }
      }
    }
    define("decimal-date-time", arity = 1..1) {
      val arg = args[0].unwrapNodeSet()
      XPathValue.Number(arg.toNumber())
    }
    define("decimal-time", arity = 1..1) {
      val arg = args[0].unwrapNodeSet()
      when (arg) {
        is XPathValue.TimeVal -> XPathValue.Number(XPathTemporal.timeOfDayToDecimal(arg.value))
        else -> {
          val time = XPathTemporal.tryParseTime(arg.toXPathString())
          if (time != null) XPathValue.Number(XPathTemporal.timeOfDayToDecimal(time))
          else XPathValue.Number(Double.NaN)
        }
      }
    }
    define("format-date", "format-date-time", arity = 2..2) {
      // ODK XForms §6.5: format-date-time() is registered as an alias of format-date().
      val epochDays = args[0].toNumber()
      val pattern = args[1].toXPathString()
      XPathValue.Str(XPathTemporal.formatPattern(epochDays, pattern))
    }
  }
}
