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
package org.openforis.collectone.ui

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer
import org.openforis.collectone.ui.datetime.hourAndMinuteOfDay
import org.openforis.collectone.ui.datetime.showsTimePickerDial

class TimeInputTest {

  @Test
  fun hourAndMinuteOfDay_dropsSecondsAndWrapsAtMidnight() {
    assertEquals(0 to 0, hourAndMinuteOfDay(0L))
    assertEquals(0 to 0, hourAndMinuteOfDay(59L))
    assertEquals(8 to 30, hourAndMinuteOfDay(8 * 3600L + 30 * 60L + 59L))
    assertEquals(23 to 59, hourAndMinuteOfDay(86_399L))
    assertEquals(1 to 2, hourAndMinuteOfDay(5 * 86_400L + 3600L + 120L + 7L))
    // Local clocks west of UTC can be negative near the epoch.
    assertEquals(23 to 59, hourAndMinuteOfDay(-1L))
  }

  @Test
  fun showsTimePickerDial_onlyWhereTheDialFits() {
    assertTrue(showsTimePickerDial(FormDensity.COMFORTABLE, maxWidth = 360.dp, maxHeight = 640.dp))
    assertFalse(showsTimePickerDial(FormDensity.COMPACT, maxWidth = 360.dp, maxHeight = 640.dp))
    assertFalse(showsTimePickerDial(FormDensity.DENSE, maxWidth = 360.dp, maxHeight = 640.dp))
    assertFalse(showsTimePickerDial(FormDensity.COMFORTABLE, maxWidth = 360.dp, maxHeight = 420.dp))
    assertFalse(showsTimePickerDial(FormDensity.COMFORTABLE, maxWidth = 300.dp, maxHeight = 640.dp))
  }

  @Test
  fun pickedTime_isStoredAsAValidXFormsTimeAndTimesWithSecondsStayReadable() {
    val formDef =
      XFormsXmlSerializer.deserializeFormDef(
        """
        <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml">
          <h:head>
            <h:title>Arrival</h:title>
            <model>
              <instance><data id="arrival"><arrival_time/></data></instance>
              <bind nodeset="/data/arrival_time" type="time"/>
            </model>
          </h:head>
          <h:body>
            <input ref="/data/arrival_time"><label>Arrival time</label></input>
          </h:body>
        </h:html>
        """
          .trimIndent()
      )

    // What the time picker stores: hours and minutes, zero seconds.
    val picked = FormRunnerViewModel(formDef = formDef)
    picked.updateTime("/data/arrival_time", hours = 8, minutes = 5)
    val pickedXml = XFormsXmlSerializer.serializeRecordInstance(picked.formState.recordInstance)
    // XForms `time` (ISO 8601): hours, minutes and seconds, so other XForms tools read it.
    assertTrue(pickedXml.contains("<arrival_time>08:05:00"), pickedXml)
    val reread =
      FormRunnerViewModel(
        formDef = formDef,
        existingRecord =
          XFormsXmlSerializer.deserializeRecordInstance(pickedXml, formDef = formDef),
      )
    val rereadTime = reread.formState.findFieldState("/data/arrival_time")?.value?.scalar_value
    assertEquals(8, rereadTime?.time_value?.hours)
    assertEquals(5, rereadTime?.time_value?.minutes)
    assertEquals(0, rereadTime?.time_value?.seconds)

    // An answer recorded with seconds elsewhere loads, and is shown with its seconds.
    val existing =
      FormRunnerViewModel(
        formDef = formDef,
        existingRecord =
          XFormsXmlSerializer.deserializeRecordInstance(
            """<data id="arrival"><arrival_time>07:05:09</arrival_time></data>""",
            formDef = formDef,
          ),
      )
    val existingTime =
      existing.formState.findFieldState("/data/arrival_time")?.value?.scalar_value?.time_value
    assertEquals(
      "07:05:09",
      existingTime?.let { formatTimeOfDay(it.hours, it.minutes, it.seconds) },
    )
  }
}
