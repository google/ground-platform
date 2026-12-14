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
package org.openforis.collectone.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.core.forms.serialization.TextProtoSerializer
import org.openforis.collectone.ui.compact.CompactFormLayoutState
import org.openforis.collectone.ui.compact.CompactQuestionStatus
import org.openforis.collectone.ui.compact.compactFormProgress
import org.openforis.collectone.ui.compact.compactFormQuestions
import org.openforis.collectone.ui.compact.compactQuestionNumbers
import org.openforis.collectone.ui.compact.compactQuestionStatus
import org.openforis.collectone.ui.resources.Res
import org.openforis.collectone.ui.resources.forms_review_and_submit

class CompactFormRunnerTest {

  private val formTextProto =
    """
    form_id: "compact"
    title: "Compact Layout"
    version: "1"
    model {
      primary_instance {
        record_schema {
          name: "data"
          title: "Compact Layout"
          fields { name: "species" type: TYPE_STRING }
          fields { name: "height_m" type: TYPE_DOUBLE }
          fields { name: "giant_notes" type: TYPE_STRING }
          fields { name: "soil" type: TYPE_STRING }
          fields { name: "slope" type: TYPE_STRING }
        }
      }
      bindings { field_path: "species" type: TYPE_STRING required_expression: "true()" }
      bindings {
        field_path: "height_m"
        type: TYPE_DOUBLE
        constraint_expression: ". > 0"
        constraint_message: "Height must be positive"
      }
      bindings {
        field_path: "giant_notes"
        type: TYPE_STRING
        relevant_expression: "/data/height_m >= 20"
      }
      bindings { field_path: "soil" type: TYPE_STRING }
      bindings { field_path: "slope" type: TYPE_STRING }
    }
    view {
      components {
        control { field_ref: "species" type: CONTROL_INPUT label { text: "Tree Species" } }
      }
      components {
        control { field_ref: "height_m" type: CONTROL_INPUT label { text: "Height (meters)" } }
      }
      components {
        control {
          field_ref: "giant_notes"
          type: CONTROL_INPUT
          label { text: "Giant Baobab Notes" }
        }
      }
      components { control { field_ref: "soil" type: CONTROL_INPUT label { text: "Soil" } } }
      components { control { field_ref: "slope" type: CONTROL_INPUT label { text: "Slope" } } }
    }
    """
      .trimIndent()

  private fun controller() =
    FormRunnerViewModel(formDef = TextProtoSerializer.deserializeFormDef(formTextProto))

  private fun questionPaths(controller: FormRunnerViewModel) =
    compactFormQuestions(controller.steps).map { it.stepKey }

  @Test
  fun compactFormQuestions_listsRelevantQuestionsAndDropsReviewStep() {
    val controller = controller()
    val questions = compactFormQuestions(controller.steps)

    // One card per relevant question; /data/giant_notes is not relevant yet.
    assertEquals(
      listOf("/data/species", "/data/height_m", "/data/soil", "/data/slope"),
      questionPaths(controller),
    )

    // The controller still ends with the "Review & submit" step (submission relies on it), but the
    // compact stack has no entry for it.
    val review = assertIs<FormWizardStep.SummaryStep>(controller.steps.last())
    assertEquals(FormUiText.Resource(Res.string.forms_review_and_submit), review.title)
    assertTrue(questions.none { it.stepKey == review.stepKey || it.title == review.title })
  }

  @Test
  fun compactFormQuestions_followsRelevance() {
    val controller = controller()
    controller.updateDouble("/data/height_m", 25.0)
    assertTrue("/data/giant_notes" in questionPaths(controller))
    controller.updateDouble("/data/height_m", 5.0)
    assertFalse("/data/giant_notes" in questionPaths(controller))
  }

  @Test
  fun compactQuestionStatus_reflectsValueSkipAndValidation() {
    val controller = controller()
    fun control(path: String) =
      compactFormQuestions(controller.steps).first { it.stepKey == path }.control

    // Empty required question is pending (not invalid) until the collector tries to submit.
    assertEquals(
      CompactQuestionStatus.PENDING,
      compactQuestionStatus(control("/data/species"), isSkipped = false),
    )
    // A required question can't be skipped.
    assertEquals(
      CompactQuestionStatus.PENDING,
      compactQuestionStatus(control("/data/species"), isSkipped = true),
    )
    // Optional empty question marked skipped.
    assertEquals(
      CompactQuestionStatus.SKIPPED,
      compactQuestionStatus(control("/data/height_m"), isSkipped = true),
    )
    // A value wins over a stale skip mark.
    controller.updateDouble("/data/height_m", 12.0)
    assertEquals(
      CompactQuestionStatus.ANSWERED,
      compactQuestionStatus(control("/data/height_m"), isSkipped = true),
    )
    // A value violating its constraint is invalid.
    controller.updateDouble("/data/height_m", -3.0)
    assertEquals(
      CompactQuestionStatus.INVALID,
      compactQuestionStatus(control("/data/height_m"), isSkipped = false),
    )
  }

  @Test
  fun compactFormProgress_countsEveryStatus() {
    val controller = controller()
    val layout = CompactFormLayoutState()
    controller.updateString("/data/species", "Adansonia digitata")
    layout.skip("/data/soil")
    controller.updateDouble("/data/height_m", -1.0)

    val progress = compactFormProgress(compactFormQuestions(controller.steps), layout::isSkipped)
    assertEquals(1, progress.answered)
    assertEquals(1, progress.skipped)
    assertEquals(1, progress.invalid)
    assertEquals(1, progress.pending) // /data/slope
    // Four question cards; the "Review & Submit" step is not counted in `n of m answered`.
    assertEquals(4, progress.total)
    assertEquals(0.5f, progress.fraction)
  }

  @Test
  fun layoutState_tracksExpansionAndSkips() {
    val layout = CompactFormLayoutState(initiallyExpandAll = false)
    assertFalse(layout.isExpanded("/data/species"))
    layout.toggle("/data/species")
    assertTrue(layout.isExpanded("/data/species"))

    layout.skip("/data/height_m")
    assertTrue(layout.isSkipped("/data/height_m"))
    assertFalse(layout.isExpanded("/data/height_m"))

    layout.expandAll(listOf("/data/a", "/data/b"))
    assertTrue(layout.isExpanded("/data/a") && layout.isExpanded("/data/b"))
    layout.collapseAll(listOf("/data/a", "/data/b"))
    assertFalse(layout.isExpanded("/data/a") || layout.isExpanded("/data/b"))

    // Both the read-only preview and interactive sessions start with every card expanded.
    assertTrue(CompactFormLayoutState().isExpanded("/data/anything"))
    assertTrue(CompactFormLayoutState(initiallyExpandAll = true).isExpanded("/data/anything"))
  }

  @Test
  fun layoutState_autoCollapsesOnceWhenQuestionBecomesAnswered() {
    val layout = CompactFormLayoutState(autoCollapseOnAnswer = true)
    val path = "/data/species"
    assertTrue(layout.isExpanded(path))

    // The first status seen never collapses, even if it's already answered (defaults, calculated).
    assertFalse(layout.onStatusChanged("/data/prefilled", CompactQuestionStatus.ANSWERED))
    assertTrue(layout.isExpanded("/data/prefilled"))

    // Pending → pending keeps the card open; pending → answered collapses it.
    assertFalse(layout.onStatusChanged(path, CompactQuestionStatus.PENDING))
    assertFalse(layout.onStatusChanged(path, CompactQuestionStatus.PENDING))
    assertTrue(layout.isExpanded(path))
    assertTrue(layout.onStatusChanged(path, CompactQuestionStatus.ANSWERED))
    assertFalse(layout.isExpanded(path))

    // A manual re-open wins: an unchanged answered status doesn't collapse the card again.
    layout.toggle(path)
    assertTrue(layout.isExpanded(path))
    assertFalse(layout.onStatusChanged(path, CompactQuestionStatus.ANSWERED))
    assertTrue(layout.isExpanded(path))

    // Clearing the answer and re-answering is a new transition, so it collapses once more.
    assertFalse(layout.onStatusChanged(path, CompactQuestionStatus.PENDING))
    assertTrue(layout.isExpanded(path))
    assertTrue(layout.onStatusChanged(path, CompactQuestionStatus.ANSWERED))
    assertFalse(layout.isExpanded(path))

    // Invalid → answered also counts as becoming answered.
    assertFalse(layout.onStatusChanged("/data/height_m", CompactQuestionStatus.INVALID))
    assertTrue(layout.onStatusChanged("/data/height_m", CompactQuestionStatus.ANSWERED))
    assertFalse(layout.isExpanded("/data/height_m"))

    // When an auto-collapsed card's answer is cleared (e.g. pruned by a cascading select parent
    // change), it re-expands so the collector sees the refreshed choices right away.
    assertFalse(layout.onStatusChanged("/data/height_m", CompactQuestionStatus.PENDING))
    assertTrue(layout.isExpanded("/data/height_m"))
  }

  @Test
  fun layoutState_withoutAutoCollapse_keepsAnsweredCardsExpanded() {
    val readOnly = CompactFormLayoutState(autoCollapseOnAnswer = false)
    assertFalse(readOnly.onStatusChanged("/data/species", CompactQuestionStatus.PENDING))
    assertFalse(readOnly.onStatusChanged("/data/species", CompactQuestionStatus.ANSWERED))
    assertTrue(readOnly.isExpanded("/data/species"))
  }

  @Test
  fun compactQuestionNumbers_assignsOneBasedIndicesInDisplayOrder() {
    val controller = controller()

    val questions = compactFormQuestions(controller.steps)
    val numbers = compactQuestionNumbers(questions)

    assertEquals(
      mapOf("/data/species" to 1, "/data/height_m" to 2, "/data/soil" to 3, "/data/slope" to 4),
      numbers,
    )

    // Filtering out the leading question shifts numbering so the first visible card stays 1.
    val filtered = questions.filter { it.stepKey != "/data/species" }
    val filteredNumbers = compactQuestionNumbers(filtered)
    assertEquals(1, filteredNumbers["/data/height_m"])
    assertEquals(2, filteredNumbers["/data/soil"])
    assertEquals(3, filteredNumbers["/data/slope"])
    assertNull(filteredNumbers["/data/species"])

    // Answering question 2 keeps its index (and inserts conditional giant_notes right after it).
    controller.updateDouble("/data/height_m", 25.0)
    val withConditional = compactQuestionNumbers(compactFormQuestions(controller.steps))
    assertEquals(1, withConditional["/data/species"])
    assertEquals(2, withConditional["/data/height_m"])
    assertEquals(3, withConditional["/data/giant_notes"])
    assertEquals(4, withConditional["/data/soil"])
    assertEquals(5, withConditional["/data/slope"])
  }

  @Test
  fun variantIncompatibility_marksQuestionsSkipped_andSkipsRequiredValidationOnVariant() {
    val formDef = variantFallbackFormDef()

    fun control(c: FormRunnerViewModel, path: String) =
      compactFormQuestions(c.steps).first { it.stepKey == path }.control

    // 1. Mobile supports all four field types, so unanswered required GPS and photo block finalize.
    val mobileController = FormRunnerViewModel(formDef = formDef, variant = FormVariant.MOBILE)
    mobileController.updateString("/data/species", "Baobab")
    assertNull(
      incompatibleQuestionTypeForVariant(
        control(mobileController, "/data/gps_point"),
        FormVariant.MOBILE,
      )
    )
    assertNull(
      incompatibleQuestionTypeForVariant(
        control(mobileController, "/data/tree_photo"),
        FormVariant.MOBILE,
      )
    )
    val mobileResult =
      assertIs<FinalizationResult.ValidationFailure>(mobileController.finalizeForm())
    assertEquals(
      setOf("/data/gps_point", "/data/tree_photo"),
      mobileResult.errors.map { it.fieldPath }.toSet(),
    )

    // 2. Web allows both GPS-only and map-enabled geometry (drawn on the web map without GPS
    // lock) as well as photo uploads, so all required fields remain active.
    val webController = FormRunnerViewModel(formDef = formDef, variant = FormVariant.WEB)
    webController.updateString("/data/species", "Baobab")
    assertNull(
      incompatibleQuestionTypeForVariant(control(webController, "/data/gps_point"), FormVariant.WEB)
    )
    assertEquals(
      CompactQuestionStatus.PENDING,
      compactQuestionStatus(
        control(webController, "/data/gps_point"),
        isSkipped = false,
        variant = FormVariant.WEB,
      ),
    )
    assertNull(
      incompatibleQuestionTypeForVariant(control(webController, "/data/map_point"), FormVariant.WEB)
    )
    assertNull(
      incompatibleQuestionTypeForVariant(
        control(webController, "/data/tree_photo"),
        FormVariant.WEB,
      )
    )
    val webResult = assertIs<FinalizationResult.ValidationFailure>(webController.finalizeForm())
    assertEquals(
      setOf("/data/gps_point", "/data/tree_photo"),
      webResult.errors.map { it.fieldPath }.toSet(),
    )

    // 3. Google Earth skips all geometry and media upload fields, allowing submission once
    // compatible required fields are answered.
    assertGoogleEarthVariantSkipsIncompatibleQuestions(formDef, ::control)
  }

  private fun assertGoogleEarthVariantSkipsIncompatibleQuestions(
    formDef: org.openforis.collectone.proto.forms.FormDef,
    control:
      (
        FormRunnerViewModel,
        String,
      ) -> org.openforis.collectone.core.forms.model.ControlState,
  ) {
    val earthController = FormRunnerViewModel(formDef = formDef, variant = FormVariant.GOOGLE_EARTH)
    earthController.updateString("/data/species", "Baobab")
    assertEquals(
      IncompatibleQuestionType.LOCATION,
      incompatibleQuestionTypeForVariant(
        control(earthController, "/data/gps_point"),
        FormVariant.GOOGLE_EARTH,
      ),
    )
    assertEquals(
      IncompatibleQuestionType.LOCATION,
      incompatibleQuestionTypeForVariant(
        control(earthController, "/data/map_point"),
        FormVariant.GOOGLE_EARTH,
      ),
    )
    assertEquals(
      IncompatibleQuestionType.PHOTO,
      incompatibleQuestionTypeForVariant(
        control(earthController, "/data/tree_photo"),
        FormVariant.GOOGLE_EARTH,
      ),
    )
    val earthProgress =
      compactFormProgress(
        compactFormQuestions(earthController.steps),
        isSkipped = { false },
        variant = FormVariant.GOOGLE_EARTH,
      )
    assertEquals(1, earthProgress.answered)
    assertEquals(3, earthProgress.skipped)
    assertEquals(0, earthProgress.pending)
    assertIs<FinalizationResult.Success>(earthController.finalizeForm())
  }

  private fun variantFallbackFormDef() =
    TextProtoSerializer.deserializeFormDef(
      """
      form_id: "variant_fallback"
      title: "Variant Fallback"
      version: "1"
      model {
        primary_instance {
          record_schema {
            name: "data"
            title: "Variant Fallback"
            fields { name: "species" type: TYPE_STRING }
            fields { name: "gps_point" type: TYPE_GEOPOINT }
            fields { name: "map_point" type: TYPE_GEOPOINT }
            fields { name: "tree_photo" type: TYPE_BINARY }
          }
        }
        bindings { field_path: "species" type: TYPE_STRING required_expression: "true()" }
        bindings { field_path: "gps_point" type: TYPE_GEOPOINT required_expression: "true()" }
        bindings { field_path: "map_point" type: TYPE_GEOPOINT }
        bindings { field_path: "tree_photo" type: TYPE_BINARY required_expression: "true()" }
      }
      view {
        components {
          control { field_ref: "species" type: CONTROL_INPUT label { text: "Species" } }
        }
        components {
          control { field_ref: "gps_point" type: CONTROL_INPUT label { text: "GPS Stake" } }
        }
        components {
          control {
            field_ref: "map_point"
            type: CONTROL_INPUT
            label { text: "Map Pin" }
            appearance: "placement-map"
          }
        }
        components {
          control {
            field_ref: "tree_photo"
            type: CONTROL_UPLOAD
            label { text: "Tree Photo" }
            media_type: "image/*"
          }
        }
      }
      """
        .trimIndent()
    )
}
