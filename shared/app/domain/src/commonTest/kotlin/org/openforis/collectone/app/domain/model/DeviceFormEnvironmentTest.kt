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
package org.openforis.collectone.app.domain.model

import com.google.type.Date
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.datetime.FixedOffsetTimeZone
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import org.openforis.collectone.app.testing.FakeClock
import org.openforis.collectone.core.forms.engine.FormSession
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.forms.PreloadType
import org.openforis.collectone.proto.forms.PrimaryInstance
import org.openforis.collectone.proto.forms.RecordSchema

/** [deviceFormEnvironment] runs forms on the device's clock, in its time zone. */
class DeviceFormEnvironmentTest {
  private val clock = FakeClock(Instant.parse("2026-11-10T02:30:00Z"))
  private val newYork = FixedOffsetTimeZone(UtcOffset(hours = -5))

  @Test
  fun clock_isTheDeviceClock() {
    val environment = deviceFormEnvironment(clock, newYork)

    assertEquals(clock.current.toEpochMilliseconds(), environment.clockEpochMillis())
    clock.advanceBy(1.hours)
    assertEquals(clock.current.toEpochMilliseconds(), environment.clockEpochMillis())
  }

  @Test
  fun utcOffset_isTheTimeZoneOffset() {
    val environment = deviceFormEnvironment(clock, newYork)

    assertEquals(-5 * 3_600_000L, environment.utcOffsetMillis(clock.current.toEpochMilliseconds()))
    assertEquals(0L, deviceFormEnvironment(clock, TimeZone.UTC).utcOffsetMillis(0L))
  }

  @Test
  fun newRecord_getsTheDeviceDate_notTheEngineDefault() {
    val session =
      FormSession(formDef = todayForm, environment = deviceFormEnvironment(clock, newYork))

    // The engine's default clock is fixed at 2026-09-17; the device's local date is 2026-11-09.
    assertEquals(Date(2026, 11, 9), session.state.recordInstance.metadata?.today)
    assertEquals(
      Date(2026, 11, 9),
      session.state.fieldStates["/visit/visit_date"]?.value?.scalar_value?.date_value,
    )
  }

  private val todayForm =
    FormDef(
      form_id = "site_visit",
      version = "1",
      model =
        ModelDef(
          primary_instance =
            PrimaryInstance(
              record_schema =
                RecordSchema(
                  name = "visit",
                  fields =
                    listOf(FieldDefinition(name = "visit_date", type = DataType.DATA_TYPE_DATE)),
                )
            ),
          bindings =
            listOf(
              FieldBinding(
                field_path = "visit_date",
                type = DataType.DATA_TYPE_DATE,
                preload = PreloadType.PRELOAD_TYPE_DATE,
                preload_param = "today",
              )
            ),
        ),
    )
}
