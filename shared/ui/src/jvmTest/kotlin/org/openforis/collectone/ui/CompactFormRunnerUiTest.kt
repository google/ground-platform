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
import androidx.compose.ui.test.assertIsNotEnabled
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
import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer
import org.openforis.collectone.ui.compact.CompactQuestionStatus
import org.openforis.collectone.ui.compact.CompactStatusIcon

/** Submission and repeat hubs in the stacked (web) form runner. */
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
  fun repeatHub_withoutEntries_saysSo() = runComposeUiTest {
    showRunner(RunnerTestForms.branchRepeat())

    onNodeWithText("No repeat entries added yet.").assertExists()
  }

  @Test
  fun repeatSection_addEntry_framesTheEntrysQuestionsInline() = runComposeUiTest {
    val controller = RunnerTestForms.branchRepeat()
    showRunner(controller)

    onNodeWithText("Add Branch entry").performClick()

    onNodeWithText("Branch #1").assertExists()
    onNodeWithText("Not started").assertExists()
    onNodeWithText("Branch length (m)").assertExists()
    onNodeWithText("Add another Branch entry").assertExists()
    // The entry's frame names it, so cards no longer repeat their position or a dead link.
    onNodeWithText("Entry #1 of 1", substring = true).assertDoesNotExist()
    onNodeWithText("All entries").assertDoesNotExist()
    onNodeWithText("Edit").assertDoesNotExist()
    assertEquals(1, controller.steps.count { it.repeatContext?.repeatIndex == 1 })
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
  fun repeatSection_entryStatus_followsItsAnswers() = runComposeUiTest {
    val controller = RunnerTestForms.branchRepeat()
    controller.addRepeatInstanceAndOpen("/data/branch")
    showRunner(controller)

    onNode(hasSetTextAction()).performTextInput("3")

    onNodeWithText("Complete").assertExists()
  }

  @Test
  fun repeatSection_deletingAnEntryWithAnswers_asksFirst() = runComposeUiTest {
    val controller = RunnerTestForms.branchRepeat()
    controller.addRepeatInstanceAndOpen("/data/branch")
    controller.addRepeatInstanceAndOpen("/data/branch")
    controller.updateDouble("/data/branch[1]/length_m", 2.5)
    showRunner(controller)

    onNodeWithText("2 entries").assertExists()
    onNodeWithContentDescription("Delete Branch #1").performClick()
    onNodeWithText("Delete Branch #1?").assertExists()
    onNodeWithText("Delete").performClick()

    onNodeWithText("1 entry").assertExists()
    assertNull(onAllNodesWithText("Branch #2").fetchSemanticsNodes().firstOrNull())
  }

  @Test
  fun repeatSection_deletingAnEmptyEntry_needsNoConfirmation() = runComposeUiTest {
    val controller = RunnerTestForms.branchRepeat()
    controller.addRepeatInstanceAndOpen("/data/branch")
    showRunner(controller)

    onNodeWithContentDescription("Delete Branch #1").performClick()

    onNodeWithText("No repeat entries added yet.").assertExists()
  }

  @Test
  fun repeatSection_readOnly_hasNoDeleteAndADisabledAdd() = runComposeUiTest {
    val controller = RunnerTestForms.branchRepeat()
    controller.addRepeatInstanceAndOpen("/data/branch")
    setContent {
      AppTheme {
        CompactFormRunner(
          controller,
          modifier = Modifier.verticalScroll(rememberScrollState()),
          readOnly = true,
        )
      }
    }

    onNodeWithContentDescription("Delete Branch #1").assertDoesNotExist()
    onNodeWithText("Add another Branch entry").assertIsNotEnabled()
  }

  @Test
  fun datePicker_inCompactKmlBalloonViewport_rendersWithoutOverlappingRowsOrButtons() =
    runDesktopComposeUiTest(width = 356, height = 280) {
      val controller =
        formController(
          title = "Farm Survey",
          model =
            """
            <instance><data id="farms" version="1"><visit_date/></data></instance>
            <bind nodeset="/data/visit_date" type="date"/>
            """,
          body = """<input ref="/data/visit_date"><label>Date of farm visit</label></input>""",
        )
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
      val controller =
        formController(
          title = "Farm Survey",
          model =
            """
            <instance><data id="farms" version="1"><visit_date/></data></instance>
            <bind nodeset="/data/visit_date" type="date"/>
            """,
          body =
            """
            <input ref="/data/visit_date"><label>Date of farm visit</label></input>
            """,
        )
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
      val baseController =
        formController(
          title = "Plot Check",
          model =
            """
            <instance>
              <data id="plot_check" version="1">
                <observer/>
                <gps_center/>
              </data>
            </instance>
            <bind nodeset="/data/observer" type="string" required="true()"/>
            <bind nodeset="/data/gps_center" type="geopoint" required="true()"/>
            """,
          body =
            """
            <input ref="/data/observer"><label>Observer name</label></input>
            <input ref="/data/gps_center">
              <label>Plot GPS center</label>
              <hint>Stand directly over the center monument</hint>
            </input>
            """,
        )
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
    val controller =
      formController(
        title = "Plot Check",
        model =
          """
            <instance>
              <data id="plot_check" version="1">
                <gps_center/>
              </data>
            </instance>
            <bind nodeset="/data/gps_center" type="geopoint" required="true()"/>
            """,
        body =
          """
            <input ref="/data/gps_center">
              <label>Plot GPS center</label>
              <hint>Click the map to place the point</hint>
            </input>
            """,
      )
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
      val controller =
        formController(
          title = "Plot Check",
          model =
            """
            <instance>
              <data id="plot_check" version="1">
                <species/>
                <notes/>
                <observer/>
              </data>
            </instance>
            <bind nodeset="/data/species" type="string" required="true()"/>
            <bind nodeset="/data/notes" type="string"/>
            <bind nodeset="/data/observer" type="string"/>
            """,
          body =
            """
            <input ref="/data/species"><label>Tree species</label></input>
            <input ref="/data/notes"><label>Field notes</label></input>
            <input ref="/data/observer"><label>Observer name</label></input>
            """,
        )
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
    val controller =
      formController(
        title = "Entity Form",
        model =
          """
          <instance>
            <data id="entity_form" version="1">
              <plot_ref/>
              <land_cover/>
              <notes/>
            </data>
          </instance>
          <bind nodeset="/data/plot_ref" type="string"/>
          <bind nodeset="/data/land_cover" type="string"/>
          <bind nodeset="/data/notes" type="string"/>
          """,
        body =
          """
          <input ref="/data/plot_ref"><label>Target plot</label></input>
          <input ref="/data/land_cover"><label>Land cover</label></input>
          <input ref="/data/notes"><label>Notes</label></input>
          """,
      )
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
      val formDef =
        XFormsXmlSerializer.deserializeFormDef(
          """
          <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml">
            <h:head>
              <h:title>Plot check</h:title>
              <model>
                <instance><data id="plot_check"><notes/><cover/><ok/></data></instance>
                <bind nodeset="/data/notes" type="string"/>
                <bind nodeset="/data/cover" type="select1"/>
                <bind nodeset="/data/ok" type="boolean"/>
              </model>
            </h:head>
            <h:body>
              <input ref="/data/notes"><label>Plot notes</label></input>
              <select1 ref="/data/cover">
                <label>Land cover</label>
                <item><label>Forest</label><value>forest</value></item>
                <item><label>Cropland</label><value>cropland</value></item>
                <item><label>Grassland</label><value>grassland</value></item>
              </select1>
              <input ref="/data/ok"><label>Verified</label></input>
            </h:body>
          </h:html>
          """
            .trimIndent()
        )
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
