/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */
package org.openforis.collectone.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.core.forms.serialization.TextProtoSerializer
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.proto.forms.TypedValue
import org.openforis.collectone.ui.choice.BooleanInputOptions
import org.openforis.collectone.ui.geo.formatGeoPointAccuracy
import org.openforis.collectone.ui.geo.formatGeoPointCoordinates
import org.openforis.collectone.ui.geo.geoPointPrimaryTriggerLabel
import org.openforis.collectone.ui.resources.Res
import org.openforis.collectone.ui.resources.forms_add_point
import org.openforis.collectone.ui.resources.forms_capture_location
import org.openforis.collectone.ui.resources.forms_no
import org.openforis.collectone.ui.resources.forms_yes

class FormRunnerViewModelTest {

  private val sampleForm =
    """
    form_id: "baobab_survey"
    title: "Baobab Tree Survey"
    version: "1"
    model {
      primary_instance {
        record_schema {
          name: "data"
          title: "Baobab Tree Survey"
          fields { name: "species" type: DATA_TYPE_STRING }
          fields { name: "height_m" type: DATA_TYPE_DOUBLE }
          fields { name: "giant_notes" type: DATA_TYPE_STRING }
          fields { name: "branch_length_m" type: DATA_TYPE_DOUBLE }
        }
      }
      bindings { field_path: "species" type: DATA_TYPE_STRING required_expression: "true()" }
      bindings {
        field_path: "height_m"
        type: DATA_TYPE_DOUBLE
        constraint_expression: ". > 0"
        constraint_message: "Height must be positive"
      }
      bindings {
        field_path: "giant_notes"
        type: DATA_TYPE_STRING
        relevant_expression: "/data/height_m >= 20"
      }
      bindings { field_path: "branch_length_m" type: DATA_TYPE_DOUBLE }
    }
    view {
      components {
        control { field_ref: "species" type: CONTROL_TYPE_INPUT label { text: "Tree Species" } }
      }
      components {
        control { field_ref: "height_m" type: CONTROL_TYPE_INPUT label { text: "Height (meters)" } }
      }
      components {
        control {
          field_ref: "giant_notes"
          type: CONTROL_TYPE_INPUT
          label { text: "Giant Baobab Notes" }
        }
      }
      components {
        control {
          field_ref: "branch_length_m"
          type: CONTROL_TYPE_INPUT
          label { text: "Branch Length (m)" }
        }
      }
    }
    """
      .trimIndent()

  @Test
  fun overview_opensAndCloses() {
    val controller =
      FormRunnerViewModel(formDef = TextProtoSerializer.deserializeFormDef(sampleForm))

    controller.openOverview()
    assertTrue(controller.isOverviewOpen)

    controller.closeOverview()
    assertFalse(controller.isOverviewOpen)
  }

  @Test
  fun overview_closesWhenJumpingToAStep() {
    val controller =
      FormRunnerViewModel(formDef = TextProtoSerializer.deserializeFormDef(sampleForm))
    controller.openOverview()

    controller.jumpToStep(1)

    assertFalse(controller.isOverviewOpen)
  }

  @Test
  fun singleQuestionNavigationAndDynamicRelevanceUpdatesSteps() {
    val formDef = TextProtoSerializer.deserializeFormDef(sampleForm)
    val controller = FormRunnerViewModel(formDef = formDef)

    // Initially:
    // 0: /data/species
    // 1: /data/height_m
    // (/data/giant_notes is not relevant because height_m is empty)
    // 2: /data/branch_length_m
    // 3: SummaryStep
    assertEquals(4, controller.totalSteps)
    assertEquals(0, controller.currentStepIndex)
    val step0 = assertIs<FormWizardStep.QuestionStep>(controller.currentStep)
    assertEquals("/data/species", step0.control.canonicalPath)

    // Attempt to advance without filling required species -> blocked by validation
    assertFalse(controller.nextStep(enforceValidation = true))
    assertTrue(controller.showCurrentStepValidationWarning)
    assertEquals(0, controller.currentStepIndex)

    // Fill species and advance to height_m
    controller.updateString("/data/species", "Adansonia digitata")
    assertTrue(controller.nextStep(enforceValidation = true))
    assertEquals(1, controller.currentStepIndex)
    val step1 = assertIs<FormWizardStep.QuestionStep>(controller.currentStep)
    assertEquals("/data/height_m", step1.control.canonicalPath)

    // Set height_m = 25.0 -> /data/giant_notes dynamically becomes relevant!
    controller.updateDouble("/data/height_m", 25.0)
    assertEquals(5, controller.totalSteps)
    assertEquals(1, controller.currentStepIndex) // Anchored on /data/height_m

    // Advance -> now lands on the newly relevant /data/giant_notes step!
    assertTrue(controller.nextStep(enforceValidation = true))
    val step2 = assertIs<FormWizardStep.QuestionStep>(controller.currentStep)
    assertEquals("/data/giant_notes", step2.control.canonicalPath)
  }

  @Test
  fun answersAreReportedToOnRecordUpdated_andTheFormFinalizes() {
    val formDef = TextProtoSerializer.deserializeFormDef(sampleForm)
    var latestRecord = ""
    val controller =
      FormRunnerViewModel(
        formDef = formDef,
        onRecordUpdated = { record, _ ->
          latestRecord = TextProtoSerializer.serializeRecordInstance(record)
        },
      )

    controller.updateString("/data/species", "Adansonia grandidieri")
    controller.updateDouble("/data/height_m", 12.5)
    controller.updateDouble("/data/branch_length_m", 4.2)
    assertTrue(latestRecord.contains("Adansonia grandidieri"))

    val finalization = controller.finalizeForm()
    assertIs<FinalizationResult.Success>(finalization)
  }

  @Test
  fun geoPointTriggerAndCoordinateFormatting_supportsCaptureLocationAndAddPointWhenPanned() {
    // 1. Trigger label switches between "Capture location" (unpanned GPS) and "Add point" (panned)
    assertEquals(Res.string.forms_capture_location, geoPointPrimaryTriggerLabel(isPanned = false))
    assertEquals(Res.string.forms_add_point, geoPointPrimaryTriggerLabel(isPanned = true))

    // 2. Coordinate and accuracy formatting for UI display
    assertEquals(
      "1.292066° S, 36.821946° E",
      formatGeoPointCoordinates(latitude = -1.292066, longitude = 36.821946),
    )
    assertEquals("±3.2 m", formatGeoPointAccuracy(3.2))
    assertEquals("±14.2 m", formatGeoPointAccuracy(14.2))
  }

  private fun plotSurveyController(locationRequired: Boolean): FormRunnerViewModel {
    val requiredExpression = if (locationRequired) "true()" else ""
    val geoForm =
      """
      form_id: "plot_survey"
      title: "Plot Survey"
      version: "1"
      model {
        primary_instance {
          record_schema {
            name: "data"
            title: "Plot Survey"
            fields { name: "plot_location" type: DATA_TYPE_GEOPOINT }
            fields { name: "optional_notes" type: DATA_TYPE_STRING }
          }
        }
        bindings {
          field_path: "plot_location"
          type: DATA_TYPE_GEOPOINT
          required_expression: "$requiredExpression"
        }
        bindings { field_path: "optional_notes" type: DATA_TYPE_STRING }
      }
      view {
        components {
          control {
            field_ref: "plot_location"
            type: CONTROL_TYPE_INPUT
            label { text: "Capture Plot Location" }
            appearance: "placement-map"
          }
        }
        components {
          control {
            field_ref: "optional_notes"
            type: CONTROL_TYPE_INPUT
            label { text: "Optional Notes" }
          }
        }
      }
      """
        .trimIndent()
    return FormRunnerViewModel(formDef = TextProtoSerializer.deserializeFormDef(geoForm))
  }

  @Test
  fun geoPointCaptureGating_requiredQuestion_blocksNextUntilCaptured() {
    val controller = plotSurveyController(locationRequired = true)

    // Step 0: /data/plot_location (geopoint, required)
    val step0 = assertIs<FormWizardStep.QuestionStep>(controller.currentStep)
    assertEquals("/data/plot_location", step0.control.canonicalPath)
    assertTrue(controller.isCurrentStepWaitingForLocationCapture)
    assertFalse(controller.isCurrentStepOptional)

    // "Next" is disabled / blocked while location capture is pending
    assertFalse(controller.nextStep(enforceValidation = true))
    assertEquals(0, controller.currentStepIndex)
    assertTrue(controller.showCurrentStepValidationWarning)

    // Capture location -> now Next is unblocked!
    controller.updateGeoPoint(
      path = "/data/plot_location",
      latitude = -1.292066,
      longitude = 36.821946,
      altitudeMeters = 1680.0,
      accuracyMeters = 3.2,
    )
    assertFalse(controller.isCurrentStepWaitingForLocationCapture)
    assertTrue(controller.nextStep(enforceValidation = true))
    assertEquals(1, controller.currentStepIndex)

    // Go back and Undo point selection -> Next is disabled again!
    controller.previousStep()
    assertEquals(0, controller.currentStepIndex)
    assertFalse(controller.isCurrentStepWaitingForLocationCapture)

    // Undo action clears field
    controller.clearField("/data/plot_location")
    assertTrue(controller.isCurrentStepWaitingForLocationCapture)
    assertFalse(controller.nextStep(enforceValidation = true))
  }

  @Test
  fun geoPointCaptureGating_optionalQuestionLeftEmpty_letsNextMoveOn() {
    val controller = plotSurveyController(locationRequired = false)

    // Step 0: /data/plot_location (geopoint, optional) has no answer: nothing to wait for.
    val step0 = assertIs<FormWizardStep.QuestionStep>(controller.currentStep)
    assertEquals("/data/plot_location", step0.control.canonicalPath)
    assertTrue(controller.isCurrentStepOptional)
    assertFalse(controller.isCurrentStepWaitingForLocationCapture)

    // "Next" moves past it without a warning.
    assertTrue(controller.nextStep(enforceValidation = true))
    assertEquals(1, controller.currentStepIndex)
    assertFalse(controller.showCurrentStepValidationWarning)
    val step1 = assertIs<FormWizardStep.QuestionStep>(controller.currentStep)
    assertEquals("/data/optional_notes", step1.control.canonicalPath)

    // Capturing and then clearing the point leaves the question empty again.
    controller.previousStep()
    controller.updateGeoPoint(
      path = "/data/plot_location",
      latitude = -1.292066,
      longitude = 36.821946,
      altitudeMeters = 1680.0,
      accuracyMeters = 3.2,
    )
    controller.clearField("/data/plot_location")
    assertFalse(controller.isCurrentStepWaitingForLocationCapture)
    assertTrue(controller.nextStep(enforceValidation = true))
  }

  @Test
  fun geoTraceAndGeoShapeCaptureGating_requiresMinimumVertices_andSupportsUndoAndSkip() {
    val controller = FormRunnerViewModel(formDef = geometrySurveyFormDef())
    val p1 =
      GeoPoint(
        latitude = -1.292066,
        longitude = 36.821946,
        altitude_meters = 1680.0,
        accuracy_meters = 3.2,
      )
    val p2 =
      GeoPoint(
        latitude = -1.293100,
        longitude = 36.822500,
        altitude_meters = 1682.0,
        accuracy_meters = 3.5,
      )
    val p3 =
      GeoPoint(
        latitude = -1.294200,
        longitude = 36.823800,
        altitude_meters = 1685.0,
        accuracy_meters = 4.0,
      )

    // 1. Step 0: /data/trail_path (geotrace) requires at least 2 vertices
    assertEquals(0, controller.currentStepIndex)
    assertTrue(controller.isCurrentStepWaitingForLocationCapture)

    // Adding 1 vertex is not enough for linestring (needs >= 2)
    controller.updateGeoTrace("/data/trail_path", listOf(p1))
    assertTrue(controller.isCurrentStepWaitingForLocationCapture)
    assertFalse(controller.nextStep(enforceValidation = true))

    // Adding 2nd vertex satisfies linestring requirement
    controller.updateGeoTrace("/data/trail_path", listOf(p1, p2))
    assertFalse(controller.isCurrentStepWaitingForLocationCapture)
    assertTrue(controller.nextStep(enforceValidation = true))
    assertEquals(1, controller.currentStepIndex)

    // 2. Step 1: /data/field_boundary (geoshape) requires at least 3 vertices
    val step1 = assertIs<FormWizardStep.QuestionStep>(controller.currentStep)
    assertEquals("/data/field_boundary", step1.control.canonicalPath)
    // Optional and still empty: nothing to wait for.
    assertFalse(controller.isCurrentStepWaitingForLocationCapture)

    // Adding 2 vertices is not enough for closed polygon (needs >= 3)
    controller.updateGeoShape("/data/field_boundary", listOf(p1, p2))
    assertTrue(controller.isCurrentStepWaitingForLocationCapture)
    assertFalse(controller.nextStep(enforceValidation = true))

    // Adding 3rd vertex satisfies polygon requirement
    controller.updateGeoShape("/data/field_boundary", listOf(p1, p2, p3))
    assertFalse(controller.isCurrentStepWaitingForLocationCapture)

    // Undo last vertex (back to 2) -> gates again!
    controller.updateGeoShape("/data/field_boundary", listOf(p1, p2))
    assertTrue(controller.isCurrentStepWaitingForLocationCapture)
    assertFalse(controller.nextStep(enforceValidation = true))

    // Clearing the half-drawn shape leaves the optional question empty, and Next moves on
    assertTrue(controller.isCurrentStepOptional)
    controller.updateGeoShape("/data/field_boundary", emptyList())
    assertFalse(controller.isCurrentStepWaitingForLocationCapture)
    assertTrue(controller.nextStep(enforceValidation = true))
    assertEquals(2, controller.currentStepIndex)
    val step2 = assertIs<FormWizardStep.QuestionStep>(controller.currentStep)
    assertEquals("/data/notes", step2.control.canonicalPath)
  }

  private fun geometrySurveyFormDef() =
    TextProtoSerializer.deserializeFormDef(
      """
      form_id: "geometry_survey"
      title: "Geometry Survey"
      version: "1"
      model {
        primary_instance {
          record_schema {
            name: "data"
            title: "Geometry Survey"
            fields { name: "trail_path" type: DATA_TYPE_GEOTRACE }
            fields { name: "field_boundary" type: DATA_TYPE_GEOSHAPE }
            fields { name: "notes" type: DATA_TYPE_STRING }
          }
        }
        bindings { field_path: "trail_path" type: DATA_TYPE_GEOTRACE required_expression: "true()" }
        bindings { field_path: "field_boundary" type: DATA_TYPE_GEOSHAPE }
        bindings { field_path: "notes" type: DATA_TYPE_STRING }
      }
      view {
        components {
          control {
            field_ref: "trail_path"
            type: CONTROL_TYPE_INPUT
            label { text: "Trail Path" }
            appearance: "placement-map"
          }
        }
        components {
          control {
            field_ref: "field_boundary"
            type: CONTROL_TYPE_INPUT
            label { text: "Field Boundary" }
            appearance: "walk-or-draw"
          }
        }
        components { control { field_ref: "notes" type: CONTROL_TYPE_INPUT label { text: "Notes" } } }
      }
      """
        .trimIndent()
    )

  @Test
  fun booleanInputOptionsAndDisplay_usesYesAndNoWithoutTrueOrFalse() {
    assertEquals(
      listOf(true to Res.string.forms_yes, false to Res.string.forms_no),
      BooleanInputOptions,
    )
    assertEquals(
      "Yes",
      formatFieldValueForDisplay(
        FieldValue(scalar_value = TypedValue(bool_value = true)),
        DataType.DATA_TYPE_BOOLEAN,
      ),
    )
    assertEquals(
      "No",
      formatFieldValueForDisplay(
        FieldValue(scalar_value = TypedValue(bool_value = false)),
        DataType.DATA_TYPE_BOOLEAN,
      ),
    )
    assertEquals("(Unanswered)", formatFieldValueForDisplay(null, DataType.DATA_TYPE_BOOLEAN))
  }

  @Test
  fun nextStep_staysOnAnInvalidAnswer_andMovesOnOnceItIsResolved() {
    val formDef = TextProtoSerializer.deserializeFormDef(sampleForm)
    val controller = FormRunnerViewModel(formDef = formDef)

    // Step 0 (/data/species) is required and empty: Next stays and shows the validation warning
    assertFalse(controller.isCurrentStepOptional)
    assertFalse(controller.nextStep(enforceValidation = true))
    assertTrue(controller.showCurrentStepValidationWarning)
    assertFalse(controller.isCurrentStepWaitingForLocationCapture)

    // Answer step 0 and advance to step 1 (/data/height_m), which is optional with a constraint
    controller.updateString("/data/species", "Adansonia digitata")
    assertTrue(controller.nextStep(enforceValidation = true))
    assertTrue(controller.isCurrentStepOptional)

    // An invalid answer (-5.0 violates . > 0) holds an optional question back too
    controller.updateDouble("/data/height_m", -5.0)
    assertFalse(controller.nextStep(enforceValidation = true))
    assertTrue(controller.showCurrentStepValidationWarning)

    // Clearing the answer leaves the optional question empty, so Next moves on
    controller.clearField("/data/height_m")
    assertTrue(controller.nextStep(enforceValidation = true))
  }

  @Test
  fun cascadingSelects_evaluatesParentInfoAndPrunesInvalidChildAnswers() {
    val controller = FormRunnerViewModel(formDef = cascadingCountryRegionFormDef())
    val regionStep =
      controller.steps.filterIsInstance<FormWizardStep.QuestionStep>().first {
        it.control.canonicalPath == "/data/region"
      }

    // Initially parent is unanswered:
    val initialInfo = controller.parentQuestionInfoFor(regionStep.control)
    assertNotNull(initialInfo)
    assertFalse(initialInfo.isAnswered)
    assertEquals("Country", initialInfo.label)

    // Answer country = "kenya":
    controller.updateString("/data/country", "kenya")
    val kenyaInfo = controller.parentQuestionInfoFor(regionStep.control)
    assertNotNull(kenyaInfo)
    assertTrue(kenyaInfo.isAnswered)
    assertEquals(listOf("kenya"), kenyaInfo.selectedValues)

    // Answer region = "nairobi":
    controller.updateString("/data/region", "nairobi")
    assertEquals(
      "nairobi",
      controller.formState.findFieldState("/data/region")?.value?.scalar_value?.string_value,
    )

    // Change country to "uganda" -> "nairobi" is invalid for uganda, so region must be cleared:
    controller.updateString("/data/country", "uganda")
    val ugandaInfo = controller.parentQuestionInfoFor(regionStep.control)
    assertNotNull(ugandaInfo)
    assertTrue(ugandaInfo.isAnswered)
    assertEquals(listOf("uganda"), ugandaInfo.selectedValues)
    assertTrue(
      controller.formState
        .findFieldState("/data/region")
        ?.value
        ?.scalar_value
        ?.string_value
        .isNullOrBlank()
    )

    // Answer region = "kampala" (valid for uganda):
    controller.updateString("/data/region", "kampala")
    assertEquals(
      "kampala",
      controller.formState.findFieldState("/data/region")?.value?.scalar_value?.string_value,
    )

    // Clear country -> region must be cleared because parent is unanswered:
    controller.clearField("/data/country")
    val clearedInfo = controller.parentQuestionInfoFor(regionStep.control)
    assertNotNull(clearedInfo)
    assertFalse(clearedInfo.isAnswered)
    assertTrue(
      controller.formState
        .findFieldState("/data/region")
        ?.value
        ?.scalar_value
        ?.string_value
        .isNullOrBlank()
    )

    // Set choice with empty parent_value ("all_region"):
    controller.updateString("/data/country", "kenya")
    controller.updateString("/data/region", "all_region")
    assertEquals(
      "all_region",
      controller.formState.findFieldState("/data/region")?.value?.scalar_value?.string_value,
    )
    // Switch to uganda: "all_region" has empty parent_value, so it stays valid!
    controller.updateString("/data/country", "uganda")
    assertEquals(
      "all_region",
      controller.formState.findFieldState("/data/region")?.value?.scalar_value?.string_value,
    )
  }

  private fun cascadingCountryRegionFormDef(): org.openforis.collectone.proto.forms.FormDef {
    val cascadeForm =
      """
      form_id: "cascade_test"
      title: "Cascade Test"
      model {
        primary_instance {
          record_schema {
            name: "data"
            title: "Cascade Test"
            fields { name: "country" type: DATA_TYPE_SELECT_ONE }
            fields { name: "region" type: DATA_TYPE_SELECT_ONE }
          }
        }
        bindings { field_path: "country" type: DATA_TYPE_SELECT_ONE }
        bindings { field_path: "region" type: DATA_TYPE_SELECT_ONE }
      }
      view {
        components {
          control {
            field_ref: "country"
            type: CONTROL_TYPE_SELECT_ONE
            label { text: "Country" }
            choices { value: "kenya" label { text: "Kenya" } }
            choices { value: "uganda" label { text: "Uganda" } }
          }
        }
        components {
          control {
            field_ref: "region"
            type: CONTROL_TYPE_SELECT_ONE
            label { text: "Region" }
            choices { value: "nairobi" label { text: "Nairobi" } }
            choices { value: "mombasa" label { text: "Mombasa" } }
            choices { value: "kampala" label { text: "Kampala" } }
            choices { value: "all_region" label { text: "All" } }
          }
        }
      }
      """
        .trimIndent()
    val baseDef = TextProtoSerializer.deserializeFormDef(cascadeForm)
    val updatedComponents =
      baseDef.view!!.components.map { comp ->
        val ctrl = comp.control ?: return@map comp
        if (ctrl.field_ref == "region") {
          comp.copy(
            control =
              ctrl.copy(
                parent_question_key = "country",
                choices =
                  ctrl.choices.map { choice ->
                    when (choice.value_) {
                      "nairobi",
                      "mombasa" -> choice.copy(parent_value = "kenya")
                      "kampala" -> choice.copy(parent_value = "uganda")
                      else -> choice
                    }
                  },
              )
          )
        } else comp
      }
    return baseDef.copy(view = baseDef.view!!.copy(components = updatedComponents))
  }
}
