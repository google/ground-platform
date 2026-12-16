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
package org.openforis.collectone.app.data.seed

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.seed.backend.AllQuestionTypesShowcaseData
import org.openforis.collectone.app.data.seed.backend.BackendStaticSurveysData
import org.openforis.collectone.core.forms.engine.FormEngine
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.core.forms.model.FormState
import org.openforis.collectone.core.forms.model.ValidationStatus
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.proto.forms.GeoShape
import org.openforis.collectone.proto.forms.GeoTrace
import org.openforis.collectone.proto.forms.TypedValue
import org.openforis.collectone.proto.forms.TypedValueList
import org.openforis.collectone.proto.forms.ViewComponent

class AllQuestionTypesShowcaseTest {
  private fun allControls(components: List<ViewComponent>): List<ControlDef> = buildList {
    for (component in components) {
      component.control?.let(::add)
      component.group?.let { addAll(allControls(it.components)) }
      component.repeat?.let { addAll(allControls(it.components)) }
    }
  }

  private fun str(value: String) = FieldValue(scalar_value = TypedValue(string_value = value))

  private fun intVal(value: Int) = FieldValue(scalar_value = TypedValue(int32_value = value))

  private fun doubleVal(value: Double) = FieldValue(scalar_value = TypedValue(double_value = value))

  private fun multi(vararg values: String) =
    FieldValue(list_value = TypedValueList(values = values.map { TypedValue(string_value = it) }))

  private fun assertRejectsThenAccepts(
    state: FormState,
    path: String,
    invalid: FieldValue,
    valid: FieldValue,
  ): FormState {
    val invalidState = FormEngine.updateFieldValue(state, path, invalid)
    assertIs<ValidationStatus.Invalid>(invalidState.fieldStates[path]?.validationStatus)
    val validState = FormEngine.updateFieldValue(invalidState, path, valid)
    assertEquals(ValidationStatus.Valid, validState.fieldStates[path]?.validationStatus)
    return validState
  }

  @Test
  fun surveyHasTwoStandaloneFormsAndKenyaCoffeeRemainsSeparate() {
    val surveys = BackendStaticSurveysData.defaultSampleSurveys()
    val showcase = surveys.first { it.id == AllQuestionTypesShowcaseData.SURVEY_ID }
    assertEquals("All Question Types & Validation Showcase", showcase.title)

    val kenya = surveys.first { it.id == BackendStaticSurveysData.DEFAULT_ACTIVE_SURVEY_ID }
    assertEquals("Kenya Coffee Traceability & Shade-Tree Survey", kenya.title)

    val forms = BackendStaticSurveysData.formsForSurvey(AllQuestionTypesShowcaseData.SURVEY_ID)
    assertEquals(2, forms.size)
    assertEquals(
      listOf(
        AllQuestionTypesShowcaseData.FORM_ALL_QUESTIONS_ID,
        AllQuestionTypesShowcaseData.FORM_VALIDATION_CHECKS_ID,
      ),
      forms.map { it.id },
    )
    assertTrue(forms.none { it.requiresEntity })
  }

  @Test
  fun allQuestionTypesForm_hasNoRequiredOrGpsAccuracyRulesAndCanBeSkippedEmpty() {
    val formDef = AllQuestionTypesShowcaseData.allQuestionTypesFormDefinition
    val bindings = formDef.proto.model?.bindings.orEmpty()
    assertTrue(
      bindings.none { it.required_expression.isNotBlank() },
      "No binding in All Question Types should be required",
    )
    assertTrue(
      bindings.none { it.constraint_expression.isNotBlank() },
      "No binding in All Question Types should have blocking constraints",
    )

    val controls = allControls(formDef.proto.view?.components.orEmpty())
    assertTrue(
      controls.none { (it.geo_config?.accuracy_threshold_meters ?: 0.0) > 0.0 },
      "No control in All Question Types should enforce GPS accuracy threshold",
    )
    assertTrue(
      controls.none { (it.geo_config?.warning_threshold_meters ?: 0.0) > 0.0 },
      "No control in All Question Types should enforce GPS warning accuracy threshold",
    )

    val dataTypes = bindings.map { it.type }.toSet()
    val expectedTypes =
      setOf(
        DataType.DATA_TYPE_STRING,
        DataType.DATA_TYPE_INT32,
        DataType.DATA_TYPE_DOUBLE,
        DataType.DATA_TYPE_BOOLEAN,
        DataType.DATA_TYPE_DATE,
        DataType.DATA_TYPE_TIME,
        DataType.DATA_TYPE_DATETIME,
        DataType.DATA_TYPE_SELECT_ONE,
        DataType.DATA_TYPE_SELECT_MULTIPLE,
        DataType.DATA_TYPE_GEOPOINT,
        DataType.DATA_TYPE_GEOTRACE,
        DataType.DATA_TYPE_GEOSHAPE,
        DataType.DATA_TYPE_BINARY,
      )
    assertTrue(
      dataTypes.containsAll(expectedTypes),
      "Missing data types: ${expectedTypes - dataTypes}",
    )

    val state = FormEngine.initialize(formDef.proto)
    assertIs<FinalizationResult.Success>(FormEngine.finalize(state))
  }

  @Test
  fun validationChecksForm_hasNoRequiredOrGpsAccuracyRulesAndAllowsEmptySubmission() {
    val formDef = AllQuestionTypesShowcaseData.validationChecksFormDefinition
    val bindings = formDef.proto.model?.bindings.orEmpty()
    assertTrue(
      bindings.none { it.required_expression.isNotBlank() },
      "No binding in Validation Checks should be required",
    )

    val controls = allControls(formDef.proto.view?.components.orEmpty())
    assertTrue(
      controls.none { (it.geo_config?.accuracy_threshold_meters ?: 0.0) > 0.0 },
      "No control in Validation Checks should enforce GPS accuracy threshold",
    )

    val state = FormEngine.initialize(formDef.proto)
    assertIs<FinalizationResult.Success>(FormEngine.finalize(state))
  }

  @Test
  fun validationChecksForm_validatesScalarAndCrossFieldConstraints() {
    var state =
      FormEngine.initialize(AllQuestionTypesShowcaseData.validationChecksFormDefinition.proto)
    state = assertRejectsThenAccepts(state, "/data/site_code", str("AB"), str("SITE-01"))
    state = assertRejectsThenAccepts(state, "/data/plot_tag", str("bad-tag"), str("KE-1042"))
    state =
      assertRejectsThenAccepts(
        state,
        "/data/contact_email",
        str("not-an-email"),
        str("collector@example.org"),
      )
    state = assertRejectsThenAccepts(state, "/data/tree_count", intVal(0), intVal(42))
    state = assertRejectsThenAccepts(state, "/data/soil_ph", doubleVal(2.0), doubleVal(6.5))

    state = FormEngine.updateFieldValue(state, "/data/min_height_m", doubleVal(12.0))
    state = assertRejectsThenAccepts(state, "/data/max_height_m", doubleVal(8.0), doubleVal(15.0))

    state = FormEngine.updateFieldValue(state, "/data/forest_share_pct", intVal(70))
    state = assertRejectsThenAccepts(state, "/data/cropland_share_pct", intVal(40), intVal(30))

    assertIs<FinalizationResult.Success>(FormEngine.finalize(state))
  }

  @Test
  fun validationChecksForm_validatesSelectGeometryAndConditionalConstraints() {
    var state =
      FormEngine.initialize(AllQuestionTypesShowcaseData.validationChecksFormDefinition.proto)
    state =
      assertRejectsThenAccepts(
        state,
        "/data/observed_threats",
        multi("logging"),
        multi("logging", "wildfire"),
      )
    state =
      assertRejectsThenAccepts(
        state,
        "/data/disturbance_flags",
        multi("none", "fire"),
        multi("none"),
      )

    val shortLine =
      FieldValue(
        scalar_value =
          TypedValue(
            geotrace_value =
              GeoTrace(points = listOf(GeoPoint(46.2260, 6.1470), GeoPoint(46.22601, 6.1470)))
          )
      )
    val validLine =
      FieldValue(
        scalar_value =
          TypedValue(
            geotrace_value =
              GeoTrace(points = listOf(GeoPoint(46.2260, 6.1470), GeoPoint(46.2270, 6.1470)))
          )
      )
    state = assertRejectsThenAccepts(state, "/data/transect_line", shortLine, validLine)

    val tinyPolygon =
      FieldValue(
        scalar_value =
          TypedValue(
            geoshape_value =
              GeoShape(
                points =
                  listOf(
                    GeoPoint(46.2260, 6.1470),
                    GeoPoint(46.22601, 6.1470),
                    GeoPoint(46.22601, 6.14701),
                    GeoPoint(46.2260, 6.1470),
                  )
              )
          )
      )
    val validPolygon =
      FieldValue(
        scalar_value =
          TypedValue(
            geoshape_value =
              GeoShape(
                points =
                  listOf(
                    GeoPoint(46.2260, 6.1470),
                    GeoPoint(46.2270, 6.1470),
                    GeoPoint(46.2270, 6.1485),
                    GeoPoint(46.2260, 6.1485),
                    GeoPoint(46.2260, 6.1470),
                  )
              )
          )
      )
    state = assertRejectsThenAccepts(state, "/data/parcel_polygon", tinyPolygon, validPolygon)

    state = FormEngine.updateFieldValue(state, "/data/has_permit", str("yes"))
    state = assertRejectsThenAccepts(state, "/data/permit_number", str("INVALID"), str("PRM-1234"))

    assertIs<FinalizationResult.Success>(FormEngine.finalize(state))
  }
}
