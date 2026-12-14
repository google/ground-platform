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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.core.forms.serialization.TextProtoSerializer
import org.openforis.collectone.ui.compact.CompactQuestionStatus
import org.openforis.collectone.ui.compact.CompactStatusIcon

/** Submission and question cards in the stacked (web) form runner. */
@OptIn(ExperimentalTestApi::class)
class CompactFormRunnerUiTest {

  private fun ComposeUiTest.showRunner(
    controller: FormRunnerViewModel,
    onSubmitted: (FinalizationResult.Success) -> Unit = {},
  ) = setContent {
    AppTheme {
      CompactFormRunner(
        controller,
        modifier = Modifier.verticalScroll(rememberScrollState()),
        onSubmitted = onSubmitted,
      )
    }
  }

  @Test
  fun header_showsTheFormTitleAndAnsweredCount() = runComposeUiTest {
    showRunner(RunnerTestForms.speciesAndNotes())

    onNodeWithText("Tree Survey").assertExists()
    onNodeWithText("0 of 2 answered").assertExists()
  }

  @Test
  fun submit_withAnUnansweredRequiredQuestion_flagsItInsteadOfSubmitting() = runComposeUiTest {
    var submitted: FinalizationResult.Success? = null
    showRunner(RunnerTestForms.speciesAndNotes(), onSubmitted = { submitted = it })

    onNodeWithText("Review & submit").performClick()

    assertNull(submitted)
    onNodeWithText("1 question needs attention before submitting.").assertExists()
    onNodeWithText("Species is required").assertExists()
  }

  @Test
  fun submit_onceTheRequiredQuestionIsAnswered_reportsTheSubmission() = runComposeUiTest {
    var submitted: FinalizationResult.Success? = null
    showRunner(RunnerTestForms.speciesAndNotes(), onSubmitted = { submitted = it })

    onAllNodes(hasSetTextAction())[0].performTextInput("Baobab")
    onNodeWithText("Submit").performClick()

    assertNotNull(submitted)
  }

  @Test
  fun cascadingSelect_filtersOptionsPrunesStaleChildAndReopensCardInWebRunner() = runComposeUiTest {
    val controller = RunnerTestForms.cascadingCountryRegion()
    showRunner(controller)

    // Before Country is answered, Region prompts the collector to select Country first.
    onNodeWithText("Select an answer for 'Country' first").assertExists()

    // Selecting Kenya reveals Nairobi + Other on Region (and auto-collapses Country).
    onNodeWithText("Kenya").performClick()
    onNodeWithText("Nairobi").assertExists()
    onNodeWithText("Other").assertExists()
    onAllNodes(hasText("Kampala")).let { assertEquals(0, it.fetchSemanticsNodes().size) }

    // Selecting Nairobi answers Region (2 of 2 answered) and auto-collapses Region.
    onNodeWithText("Nairobi").performClick()
    onNodeWithText("2 of 2 answered").assertExists()

    // Re-open Country and switch to Uganda: stale "nairobi" is pruned (back to 1 of 2 answered)
    // and Region automatically re-expands showing Kampala + Other.
    onNodeWithText("Country").performClick()
    onNodeWithText("Uganda").performClick()
    assertNull(
      controller.formState.findFieldState("/data/region")?.value?.scalar_value?.string_value
    )
    onNodeWithText("1 of 2 answered").assertExists()
    onNodeWithText("Kampala").assertExists()
    onNodeWithText("Other").assertExists()
    onAllNodes(hasText("Nairobi")).let { assertEquals(0, it.fetchSemanticsNodes().size) }
  }

  @Test
  fun datePicker_inCompactKmlBalloonViewport_rendersWithoutOverlappingRowsOrButtons() =
    runDesktopComposeUiTest(width = 356, height = 280) {
      val controller = formController(datePickerForm)
      setContent {
        AppTheme {
          CompactFormRunner(
            controller,
            modifier = Modifier.verticalScroll(rememberScrollState()),
          )
        }
      }

      onNodeWithContentDescription("Select date").performClick()
      waitForIdle()

      // FormEnvironment.DEFAULT clock is 2026-09-17; advance to October 2026 to match the
      // Google Earth KML balloon screenshot scenario.
      onNodeWithText("September 2026").assertExists()
      onNodeWithContentDescription("Next month").performClick()
      waitForIdle()
      onNodeWithText("October 2026").assertExists()

      assertCompactDatePickerVerticalOrdering(
        monthLabel = "October 2026",
        weekDayTokens = listOf(" 1, ", " 8, ", " 15, ", " 22, ", " 29, "),
        maxViewportHeight = 280f,
      )

      // Pick October 15, 2026 and confirm.
      onAllNodesWithText(" 15, ", substring = true, useUnmergedTree = true).onFirst().performClick()
      onNodeWithText("OK").performClick()
      waitForIdle()

      val dateProto =
        controller.formState.findFieldState("/data/visit_date")?.value?.scalar_value?.date_value
      assertEquals(2026, dateProto?.year)
      assertEquals(10, dateProto?.month)
      assertEquals(15, dateProto?.day)
    }

  private fun ComposeUiTest.assertCompactDatePickerVerticalOrdering(
    monthLabel: String,
    weekDayTokens: List<String>,
    maxViewportHeight: Float,
  ) {
    val rows =
      listOf(
        "Month bar" to onNodeWithText(monthLabel).fetchSemanticsNode().boundsInRoot,
        "Weekday header" to onNodeWithText("W").fetchSemanticsNode().boundsInRoot,
      ) +
        weekDayTokens.mapIndexed { idx, token ->
          "Week ${idx + 1}" to
            onAllNodesWithText(token, substring = true, useUnmergedTree = true)
              .onFirst()
              .fetchSemanticsNode()
              .boundsInRoot
        }
    rows.zipWithNext { (upperName, upper), (lowerName, lower) ->
      assertTrue(
        upper.bottom <= lower.top + 1f,
        "$upperName ($upper) overlapped $lowerName ($lower)",
      )
    }
    val lastWeek = rows.last().second
    val cancelBounds = onNodeWithText("Cancel").fetchSemanticsNode().boundsInRoot
    val okBounds = onNodeWithText("OK").fetchSemanticsNode().boundsInRoot
    assertTrue(
      lastWeek.bottom <= okBounds.top + 1f,
      "Last week ($lastWeek) overlapped OK ($okBounds)",
    )
    assertTrue(
      lastWeek.bottom <= cancelBounds.top + 1f,
      "Last week ($lastWeek) overlapped Cancel ($cancelBounds)",
    )
    assertTrue(
      okBounds.bottom <= maxViewportHeight,
      "OK button ($okBounds) overflowed the ${maxViewportHeight}dp KML balloon viewport height",
    )
  }

  @Test
  fun datePicker_sixWeekMonthAndYearPicker_fitAndSelectCleanlyInCompactBalloon() =
    runDesktopComposeUiTest(width = 356, height = 280) {
      val controller = formController(datePickerForm2)
      setContent {
        AppTheme {
          CompactFormRunner(
            controller,
            modifier = Modifier.verticalScroll(rememberScrollState()),
          )
        }
      }

      onNodeWithContentDescription("Select date").performClick()
      waitForIdle()

      // Navigate back to August 2026 (a 6-week month: Aug 1 is Saturday, Aug 30-31 are in row 6).
      onNodeWithContentDescription("Previous month").performClick()
      waitForIdle()
      onNodeWithText("August 2026").assertExists()

      val weekdayBounds = onNodeWithText("W").fetchSemanticsNode().boundsInRoot
      val firstWeekBounds =
        onAllNodesWithText(" 1, ", substring = true, useUnmergedTree = true)
          .onFirst()
          .fetchSemanticsNode()
          .boundsInRoot
      val sixthWeekBounds =
        onAllNodesWithText(" 31, ", substring = true, useUnmergedTree = true)
          .onFirst()
          .fetchSemanticsNode()
          .boundsInRoot
      val okBounds = onNodeWithText("OK").fetchSemanticsNode().boundsInRoot

      assertTrue(
        weekdayBounds.bottom <= firstWeekBounds.top + 1f,
        "Weekday header ($weekdayBounds) overlapped week 1 ($firstWeekBounds) in 6-week month",
      )
      assertTrue(
        sixthWeekBounds.bottom <= okBounds.top + 1f,
        "Sixth week ($sixthWeekBounds) overlapped OK button ($okBounds) in 6-week month",
      )

      // Toggle the year picker, select 2025, and pick August 31, 2025.
      onNodeWithText("August 2026").performClick()
      waitForIdle()
      onNodeWithText("2025").performClick()
      waitForIdle()
      onNodeWithText("August 2025").assertExists()

      onAllNodesWithText(" 31, ", substring = true, useUnmergedTree = true).onFirst().performClick()
      onNodeWithText("OK").performClick()
      waitForIdle()

      val dateProto =
        controller.formState.findFieldState("/data/visit_date")?.value?.scalar_value?.date_value
      assertEquals(2025, dateProto?.year)
      assertEquals(8, dateProto?.month)
      assertEquals(31, dateProto?.day)
    }

  @Test
  fun googleEarthVariant_incompatibleGeometry_showsTitleHintAndFallbackWarning_andSubmits() =
    runComposeUiTest {
      val baseController = formController(googleEarthVariantForm)
      val controller =
        FormRunnerViewModel(
          formDef = baseController.session.compiledForm.formDef,
          variant = FormVariant.GOOGLE_EARTH,
        )
      var submitted: FinalizationResult.Success? = null
      setContent {
        AppTheme {
          CompactFormRunner(
            controller,
            modifier = Modifier.verticalScroll(rememberScrollState()),
            onSubmitted = { submitted = it },
            variant = FormVariant.GOOGLE_EARTH,
          )
        }
      }

      // Question title and hint text are rendered alongside the user-friendly fallback warning,
      // while the incompatible geometry control is omitted.
      onNodeWithText("Plot GPS center").assertExists()
      onNodeWithText("Stand directly over the center monument").assertExists()
      onNodeWithTag("variant_incompatible_warning_/data/gps_center").assertExists()
      onNodeWithText(
          "Location questions aren't available on Google Earth. This question will be skipped. Contact the survey organizer to resolve this."
        )
        .assertExists()
      onNodeWithText("Capture GPS", substring = true).assertDoesNotExist()

      // Answering the compatible required field allows submission cleanly.
      onAllNodes(hasSetTextAction())[0].performTextInput("Ada Lovelace")
      onNodeWithText("Submit").performClick()
      assertNotNull(submitted)
    }

  @Test
  fun webVariant_gpsOnlyGeometry_rendersMapDrawingWithoutCompatibilityWarning() = runComposeUiTest {
    val controller = formController(webVariantForm)
    setContent {
      AppTheme {
        CompactFormRunner(
          controller,
          modifier = Modifier.verticalScroll(rememberScrollState()),
          geometryInput = CompactGeometryInput.MapDrawing(),
          variant = FormVariant.WEB,
        )
      }
    }

    onNodeWithText("Plot GPS center *").assertExists()
    onNodeWithText("Click the map to place the point").assertExists()
    onNodeWithTag("variant_incompatible_warning_/data/gps_center").assertDoesNotExist()
    onNodeWithText("Draw on map").assertExists()
  }

  @Test
  fun unansweredQuestions_showOneBasedNumberBadge_andAnsweredSwitchToCheckmarkWithoutRenumbering() =
    runComposeUiTest {
      val controller = formController(unansweredQuestionsForm)
      showRunner(controller)

      // All three start unanswered with 1-based numbered grey circle badges.
      onNodeWithTag("compact_question_number_1", useUnmergedTree = true)
        .assertIsDisplayed()
        .assertContentDescriptionEquals("Pending")
      onNodeWithTag("compact_question_number_2", useUnmergedTree = true)
        .assertIsDisplayed()
        .assertContentDescriptionEquals("Pending")
      onNodeWithTag("compact_question_number_3", useUnmergedTree = true)
        .assertIsDisplayed()
        .assertContentDescriptionEquals("Pending")
      onNodeWithText("1", useUnmergedTree = true).assertIsDisplayed()
      onNodeWithText("2", useUnmergedTree = true).assertIsDisplayed()
      onNodeWithText("3", useUnmergedTree = true).assertIsDisplayed()
      assertEquals(
        0,
        onAllNodesWithContentDescription("Answered", useUnmergedTree = true)
          .fetchSemanticsNodes()
          .size,
      )

      // Answer question 1: checkmark replaces badge 1 while questions 2 and 3 keep their numbers.
      onAllNodes(hasSetTextAction())[0].performTextInput("Baobab")
      waitForIdle()
      onNodeWithTag("compact_question_number_1", useUnmergedTree = true).assertDoesNotExist()
      onNodeWithContentDescription("Answered", useUnmergedTree = true).assertIsDisplayed()
      onNodeWithTag("compact_question_number_2", useUnmergedTree = true).assertIsDisplayed()
      onNodeWithTag("compact_question_number_3", useUnmergedTree = true).assertIsDisplayed()

      // Clear question 1: numbered badge 1 returns.
      onAllNodes(hasSetTextAction())[0].performTextClearance()
      waitForIdle()
      onNodeWithTag("compact_question_number_1", useUnmergedTree = true).assertIsDisplayed()
      assertEquals(
        0,
        onAllNodesWithContentDescription("Answered", useUnmergedTree = true)
          .fetchSemanticsNodes()
          .size,
      )

      // Skip optional question 2: skipped indicator replaces badge 2 while 1 and 3 stay numbered.
      onAllNodesWithText("Skip").onFirst().performClick()
      waitForIdle()
      onNodeWithTag("compact_question_number_1", useUnmergedTree = true).assertIsDisplayed()
      onNodeWithTag("compact_question_number_2", useUnmergedTree = true).assertDoesNotExist()
      onNodeWithContentDescription("Skipped", useUnmergedTree = true).assertIsDisplayed()
      onNodeWithTag("compact_question_number_3", useUnmergedTree = true).assertIsDisplayed()
    }

  @Test
  fun questionFilter_numbersFirstVisibleQuestionAsOne() = runComposeUiTest {
    val controller = formController(questionFilterForm)
    setContent {
      AppTheme {
        CompactFormRunner(
          controller = controller,
          modifier = Modifier.verticalScroll(rememberScrollState()),
          questionFilter = { it.stepKey != "/data/plot_ref" },
        )
      }
    }

    onNodeWithTag("compact_question_number_1", useUnmergedTree = true).assertIsDisplayed()
    onNodeWithTag("compact_question_number_2", useUnmergedTree = true).assertIsDisplayed()
    onNodeWithTag("compact_question_number_3", useUnmergedTree = true).assertDoesNotExist()
  }

  @Test
  fun compactStatusIcon_rendersMultiDigitNumbersAndThemeVariants() = runComposeUiTest {
    setContent {
      GoogleEarthTheme {
        Row {
          CompactStatusIcon(status = CompactQuestionStatus.PENDING, questionNumber = 1)
          CompactStatusIcon(status = CompactQuestionStatus.PENDING, questionNumber = 12)
          CompactStatusIcon(status = CompactQuestionStatus.PENDING, questionNumber = 105)
          CompactStatusIcon(status = CompactQuestionStatus.ANSWERED, questionNumber = 2)
          CompactStatusIcon(status = CompactQuestionStatus.SKIPPED, questionNumber = 3)
          CompactStatusIcon(status = CompactQuestionStatus.INVALID, questionNumber = 4)
        }
      }
    }

    onNodeWithTag("compact_question_number_1", useUnmergedTree = true)
      .assertIsDisplayed()
      .assertContentDescriptionEquals("Pending")
    onNodeWithText("1", useUnmergedTree = true).assertIsDisplayed()
    onNodeWithTag("compact_question_number_12", useUnmergedTree = true)
      .assertIsDisplayed()
      .assertContentDescriptionEquals("Pending")
    onNodeWithText("12", useUnmergedTree = true).assertIsDisplayed()
    onNodeWithTag("compact_question_number_105", useUnmergedTree = true)
      .assertIsDisplayed()
      .assertContentDescriptionEquals("Pending")
    onNodeWithText("105", useUnmergedTree = true).assertIsDisplayed()
    // Non-pending statuses keep their icons instead of showing a number badge.
    onNodeWithTag("compact_question_number_2", useUnmergedTree = true).assertDoesNotExist()
    onNodeWithTag("compact_question_number_3", useUnmergedTree = true).assertDoesNotExist()
    onNodeWithTag("compact_question_number_4", useUnmergedTree = true).assertDoesNotExist()
    onNodeWithContentDescription("Answered", useUnmergedTree = true).assertIsDisplayed()
    onNodeWithContentDescription("Skipped", useUnmergedTree = true).assertIsDisplayed()
    onNodeWithContentDescription("Needs attention", useUnmergedTree = true).assertIsDisplayed()
  }

  @Test
  fun googleEarthVariant_rendersMoreDenselyThanStandardWebCompact() =
    runDesktopComposeUiTest(width = 800, height = 1600) {
      val formDef = TextProtoSerializer.deserializeFormDef(googleEarthVariantForm2)
      val webController = FormRunnerViewModel(formDef = formDef, variant = FormVariant.WEB)
      val earthController =
        FormRunnerViewModel(formDef = formDef, variant = FormVariant.GOOGLE_EARTH)
      var webHeight = 0
      var earthHeight = 0

      setContent {
        Row {
          Box(modifier = Modifier.width(360.dp)) {
            AppTheme {
              CompactFormRunner(
                controller = webController,
                showHeader = false,
                variant = FormVariant.WEB,
                modifier = Modifier.onGloballyPositioned { webHeight = it.size.height },
              )
            }
          }
          Box(modifier = Modifier.width(360.dp)) {
            GoogleEarthTheme {
              CompactFormRunner(
                controller = earthController,
                showHeader = false,
                variant = FormVariant.GOOGLE_EARTH,
                modifier = Modifier.onGloballyPositioned { earthHeight = it.size.height },
              )
            }
          }
        }
      }

      waitForIdle()
      assertTrue(webHeight > 0, "Expected web compact form to have positive height")
      assertTrue(earthHeight > 0, "Expected Google Earth dense form to have positive height")
      assertTrue(
        earthHeight < webHeight * 0.85,
        "Expected Google Earth balloon form ($earthHeight px) to be at least 15% denser than web compact ($webHeight px)",
      )
      onAllNodesWithTag("compact_question_card").assertCountEquals(3)
      onAllNodesWithTag("compact_question_flat").assertCountEquals(3)
    }
}

private val datePickerForm =
  """
  form_id: "farms"
  title: "Farm Survey"
  version: "1"
  model {
    primary_instance {
      record_schema {
        name: "data"
        title: "Farm Survey"
        fields { name: "visit_date" type: TYPE_DATE }
      }
    }
    bindings { field_path: "visit_date" type: TYPE_DATE }
  }
  view {
    components {
      control {
        field_ref: "visit_date"
        type: CONTROL_INPUT
        label { text: "Date of farm visit" }
      }
    }
  }
  """
    .trimIndent()

private val datePickerForm2 =
  """
  form_id: "farms"
  title: "Farm Survey"
  version: "1"
  model {
    primary_instance {
      record_schema {
        name: "data"
        title: "Farm Survey"
        fields { name: "visit_date" type: TYPE_DATE }
      }
    }
    bindings { field_path: "visit_date" type: TYPE_DATE }
  }
  view {
    components {
      control {
        field_ref: "visit_date"
        type: CONTROL_INPUT
        label { text: "Date of farm visit" }
      }
    }
  }
  """
    .trimIndent()

private val googleEarthVariantForm =
  """
  form_id: "plot_check"
  title: "Plot Check"
  version: "1"
  model {
    primary_instance {
      record_schema {
        name: "data"
        title: "Plot Check"
        fields { name: "observer" type: TYPE_STRING }
        fields { name: "gps_center" type: TYPE_GEOPOINT }
      }
    }
    bindings { field_path: "observer" type: TYPE_STRING required_expression: "true()" }
    bindings {
      field_path: "gps_center"
      type: TYPE_GEOPOINT
      required_expression: "true()"
    }
  }
  view {
    components {
      control {
        field_ref: "observer"
        type: CONTROL_INPUT
        label { text: "Observer name" }
      }
    }
    components {
      control {
        field_ref: "gps_center"
        type: CONTROL_INPUT
        label { text: "Plot GPS center" }
        hint { text: "Stand directly over the center monument" }
      }
    }
  }
  """
    .trimIndent()

private val webVariantForm =
  """
  form_id: "plot_check"
  title: "Plot Check"
  version: "1"
  model {
    primary_instance {
      record_schema {
        name: "data"
        title: "Plot Check"
        fields { name: "gps_center" type: TYPE_GEOPOINT }
      }
    }
    bindings { field_path: "gps_center" type: TYPE_GEOPOINT required_expression: "true()" }
  }
  view {
    components {
      control {
        field_ref: "gps_center"
        type: CONTROL_INPUT
        label { text: "Plot GPS center" }
        hint { text: "Click the map to place the point" }
      }
    }
  }
  """
    .trimIndent()

private val unansweredQuestionsForm =
  """
  form_id: "plot_check"
  title: "Plot Check"
  version: "1"
  model {
    primary_instance {
      record_schema {
        name: "data"
        title: "Plot Check"
        fields { name: "species" type: TYPE_STRING }
        fields { name: "notes" type: TYPE_STRING }
        fields { name: "observer" type: TYPE_STRING }
      }
    }
    bindings { field_path: "species" type: TYPE_STRING required_expression: "true()" }
    bindings { field_path: "notes" type: TYPE_STRING }
    bindings { field_path: "observer" type: TYPE_STRING }
  }
  view {
    components {
      control { field_ref: "species" type: CONTROL_INPUT label { text: "Tree species" } }
    }
    components {
      control { field_ref: "notes" type: CONTROL_INPUT label { text: "Field notes" } }
    }
    components {
      control {
        field_ref: "observer"
        type: CONTROL_INPUT
        label { text: "Observer name" }
      }
    }
  }
  """
    .trimIndent()

private val questionFilterForm =
  """
  form_id: "entity_form"
  title: "Entity Form"
  version: "1"
  model {
    primary_instance {
      record_schema {
        name: "data"
        title: "Entity Form"
        fields { name: "plot_ref" type: TYPE_STRING }
        fields { name: "land_cover" type: TYPE_STRING }
        fields { name: "notes" type: TYPE_STRING }
      }
    }
    bindings { field_path: "plot_ref" type: TYPE_STRING }
    bindings { field_path: "land_cover" type: TYPE_STRING }
    bindings { field_path: "notes" type: TYPE_STRING }
  }
  view {
    components {
      control { field_ref: "plot_ref" type: CONTROL_INPUT label { text: "Target plot" } }
    }
    components {
      control { field_ref: "land_cover" type: CONTROL_INPUT label { text: "Land cover" } }
    }
    components {
      control { field_ref: "notes" type: CONTROL_INPUT label { text: "Notes" } }
    }
  }
  """
    .trimIndent()

private val googleEarthVariantForm2 =
  """
  form_id: "plot_check"
  title: "Plot check"
  model {
    primary_instance {
      record_schema {
        name: "data"
        title: "Plot check"
        fields { name: "notes" type: TYPE_STRING }
        fields { name: "cover" type: TYPE_SELECT_ONE }
        fields { name: "ok" type: TYPE_BOOLEAN }
      }
    }
    bindings { field_path: "notes" type: TYPE_STRING }
    bindings { field_path: "cover" type: TYPE_SELECT_ONE }
    bindings { field_path: "ok" type: TYPE_BOOLEAN }
  }
  view {
    components {
      control { field_ref: "notes" type: CONTROL_INPUT label { text: "Plot notes" } }
    }
    components {
      control {
        field_ref: "cover"
        type: CONTROL_SELECT_ONE
        label { text: "Land cover" }
        choices { value: "forest" label { text: "Forest" } }
        choices { value: "cropland" label { text: "Cropland" } }
        choices { value: "grassland" label { text: "Grassland" } }
      }
    }
    components {
      control { field_ref: "ok" type: CONTROL_INPUT label { text: "Verified" } }
    }
  }
  """
    .trimIndent()
