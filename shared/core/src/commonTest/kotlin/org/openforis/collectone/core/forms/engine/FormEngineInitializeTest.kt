/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.core.forms.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.openforis.collectone.core.forms.buildRecordNode
import org.openforis.collectone.core.forms.model.PlatformEffectRequest
import org.openforis.collectone.proto.forms.ActionDef
import org.openforis.collectone.proto.forms.ActionType
import org.openforis.collectone.proto.forms.AuditConfig
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.EventType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.forms.PreloadType
import org.openforis.collectone.proto.forms.PrimaryInstance
import org.openforis.collectone.proto.forms.RecordSchema

class FormEngineInitializeTest {

  @Test
  fun initialize_withUuidGenerator_setsInstanceId() {
    val state = FormEngine.initialize(householdPreloadForm, environment = householdEnvironment())

    assertEquals(
      "uuid:11111111-2222-4333-8444-555555555555",
      state.recordInstance.metadata?.instance_id,
    )
  }

  @Test
  fun initialize_withDeviceProperties_setsMetadataDeviceId() {
    val state = FormEngine.initialize(householdPreloadForm, environment = householdEnvironment())

    assertEquals("pixel-9-pro", state.recordInstance.metadata?.device_id)
  }

  @Test
  fun initialize_newRecord_startsWithTheFormAuditConfig() {
    val auditConfig = AuditConfig(enabled = true, location_priority = "high")
    val form =
      householdPreloadForm.copy(
        model = householdPreloadForm.model?.copy(audit_config = auditConfig)
      )

    val state = FormEngine.initialize(form, environment = householdEnvironment())

    assertEquals(auditConfig, state.recordInstance.metadata?.audit_config)
  }

  @Test
  fun initialize_formWithoutAuditConfig_startsWithNone() {
    val state = FormEngine.initialize(householdPreloadForm, environment = householdEnvironment())

    assertNull(state.recordInstance.metadata?.audit_config)
  }

  @Test
  fun initialize_appliesDefaultValues() {
    val state = FormEngine.initialize(householdPreloadForm, environment = householdEnvironment())

    assertEquals("Kenya", state.findFieldState("country")?.value?.scalar_value?.string_value)
  }

  @Test
  fun initialize_appliesPropertyPreload() {
    val state = FormEngine.initialize(householdPreloadForm, environment = householdEnvironment())

    assertEquals(
      "pixel-9-pro",
      state.findFieldState("device_id")?.value?.scalar_value?.string_value,
    )
  }

  @Test
  fun initialize_simAndPhonePropertyPreloads_produceNoValue() {
    val state = FormEngine.initialize(householdPreloadForm, environment = householdEnvironment())

    for (field in listOf("phone", "sim", "subscriber")) {
      assertNull(state.findFieldState(field)?.value, field)
    }
  }

  @Test
  fun initialize_appliesContextPreload() {
    val state = FormEngine.initialize(householdPreloadForm, environment = householdEnvironment())

    assertEquals(
      "supervisor",
      state.findFieldState("session_role")?.value?.scalar_value?.string_value,
    )
  }

  @Test
  fun initialize_runsFirstLoadSetValueAction() {
    val state = FormEngine.initialize(householdPreloadForm, environment = householdEnvironment())

    assertEquals(
      "init-Kenya",
      state.findFieldState("initialized_flag")?.value?.scalar_value?.string_value,
    )
  }

  @Test
  fun initialize_queuesFirstLoadSetGeopointRequest() {
    val state = FormEngine.initialize(householdPreloadForm, environment = householdEnvironment())

    assertEquals(
      listOf(PlatformEffectRequest.SetGeopointRequest("/household/initial_gps")),
      state.pendingRequests,
    )
  }

  private val householdPreloadForm: FormDef =
    FormDef(
      form_id = "household_survey",
      version = "2026091801",
      model =
        ModelDef(
          primary_instance =
            PrimaryInstance(
              record_schema =
                RecordSchema(
                  name = "household",
                  fields =
                    listOf(
                      FieldDefinition(name = "country", type = DataType.DATA_TYPE_STRING),
                      FieldDefinition(name = "device_id", type = DataType.DATA_TYPE_STRING),
                      FieldDefinition(name = "phone", type = DataType.DATA_TYPE_STRING),
                      FieldDefinition(name = "sim", type = DataType.DATA_TYPE_STRING),
                      FieldDefinition(name = "subscriber", type = DataType.DATA_TYPE_STRING),
                      FieldDefinition(name = "session_role", type = DataType.DATA_TYPE_STRING),
                      FieldDefinition(name = "initialized_flag", type = DataType.DATA_TYPE_STRING),
                      FieldDefinition(name = "initial_gps", type = DataType.DATA_TYPE_GEOPOINT),
                    ),
                ),
              default_values = buildRecordNode { string("country", "Kenya") },
            ),
          bindings =
            listOf(
              FieldBinding(
                field_path = "device_id",
                type = DataType.DATA_TYPE_STRING,
                preload = PreloadType.PRELOAD_TYPE_PROPERTY,
                preload_param = "deviceid",
              ),
              FieldBinding(
                field_path = "phone",
                type = DataType.DATA_TYPE_STRING,
                preload = PreloadType.PRELOAD_TYPE_PROPERTY,
                preload_param = "phonenumber",
              ),
              FieldBinding(
                field_path = "sim",
                type = DataType.DATA_TYPE_STRING,
                preload = PreloadType.PRELOAD_TYPE_PROPERTY,
                preload_param = "simserial",
              ),
              FieldBinding(
                field_path = "subscriber",
                type = DataType.DATA_TYPE_STRING,
                preload = PreloadType.PRELOAD_TYPE_PROPERTY,
                preload_param = "subscriberid",
              ),
              FieldBinding(
                field_path = "session_role",
                type = DataType.DATA_TYPE_STRING,
                preload = PreloadType.PRELOAD_TYPE_CONTEXT,
                preload_param = "role",
              ),
            ),
          actions =
            listOf(
              ActionDef(
                events = listOf(EventType.EVENT_TYPE_INSTANCE_FIRST_LOAD),
                type = ActionType.ACTION_TYPE_SET_VALUE,
                target_field = "initialized_flag",
                value_expression = "concat('init-', /household/country)",
              ),
              ActionDef(
                events = listOf(EventType.EVENT_TYPE_INSTANCE_FIRST_LOAD),
                type = ActionType.ACTION_TYPE_SET_GEOPOINT,
                target_field = "initial_gps",
              ),
            ),
        ),
    )

  private fun householdEnvironment() =
    FormEnvironment(
      clockEpochMillis = { 1789689600000L },
      uuidGenerator = { "11111111-2222-4333-8444-555555555555" },
      deviceProperties =
        mapOf(
          "deviceid" to "pixel-9-pro",
          "phonenumber" to "+254700000000",
          "simserial" to "8925400000000000000",
          "subscriber_id" to "639020000000000",
        ),
      contextParams = mapOf("role" to "supervisor"),
    )
}
