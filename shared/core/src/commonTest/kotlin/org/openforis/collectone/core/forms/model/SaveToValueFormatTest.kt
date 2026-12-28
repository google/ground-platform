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
import com.google.type.TimeOfDay
import com.squareup.wire.ofEpochSecond
import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.proto.forms.GeoShape
import org.openforis.collectone.proto.forms.GeoTrace
import org.openforis.collectone.proto.forms.TypedValue

class SaveToValueFormatTest {
  @Test
  fun scalars_formatAsPlainText() {
    assertEquals("coffee", formatSaveToValue(TypedValue(string_value = "coffee")))
    assertEquals("", formatSaveToValue(TypedValue(string_value = "")))
    assertEquals("1.5", formatSaveToValue(TypedValue(double_value = 1.5)))
    assertEquals("42", formatSaveToValue(TypedValue(int64_value = 42L)))
    assertEquals("-7", formatSaveToValue(TypedValue(int32_value = -7)))
    assertEquals("true", formatSaveToValue(TypedValue(bool_value = true)))
    assertEquals("false", formatSaveToValue(TypedValue(bool_value = false)))
  }

  @Test
  fun temporalValues_formatAsIso8601() {
    assertEquals(
      "2026-03-09",
      formatSaveToValue(TypedValue(date_value = Date(year = 2026, month = 3, day = 9))),
    )
    assertEquals(
      "0987-12-31",
      formatSaveToValue(TypedValue(date_value = Date(year = 987, month = 12, day = 31))),
    )
    assertEquals(
      "08:05:09",
      formatSaveToValue(TypedValue(time_value = TimeOfDay(hours = 8, minutes = 5, seconds = 9))),
    )
    assertEquals(
      "2026-01-02T03:04:05Z",
      formatSaveToValue(TypedValue(timestamp_value = ofEpochSecond(1_767_323_045L, 0L))),
    )
  }

  @Test
  fun dateWithoutYear_formatsAsEmpty() {
    assertEquals("", formatSaveToValue(TypedValue(date_value = Date(month = 3, day = 9))))
  }

  @Test
  fun geometries_formatAsLatitudeLongitudePairs() {
    val a = GeoPoint(latitude = -1.25, longitude = 36.5)
    val b = GeoPoint(latitude = 2.0, longitude = 3.0)

    assertEquals("-1.25 36.5", formatSaveToValue(TypedValue(geopoint_value = a)))
    assertEquals(
      "-1.25 36.5; 2.0 3.0",
      formatSaveToValue(TypedValue(geoshape_value = GeoShape(points = listOf(a, b)))),
    )
    assertEquals(
      "-1.25 36.5; 2.0 3.0",
      formatSaveToValue(TypedValue(geotrace_value = GeoTrace(points = listOf(a, b)))),
    )
    assertEquals("", formatSaveToValue(TypedValue(geoshape_value = GeoShape())))
  }

  @Test
  fun unsetValue_formatsAsEmpty() {
    assertEquals("", formatSaveToValue(TypedValue()))
  }
}
