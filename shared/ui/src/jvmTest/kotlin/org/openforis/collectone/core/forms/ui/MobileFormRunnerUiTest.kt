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
package org.openforis.collectone.core.forms.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.core.forms.ui.geo.GEO_MAP_FRAME_TAG
import org.openforis.collectone.core.forms.ui.mobile.REPEAT_ENTRY_BAR_TAG

/**
 * Next / Review / Submit navigation, repeat hubs and entries, and the review in the
 * one-question-per-screen runner.
 */
@OptIn(ExperimentalTestApi::class)
class MobileFormRunnerUiTest {

  private fun ComposeUiTest.showRunner(
    controller: FormRunnerViewModel,
    onSubmitted: (FinalizationResult.Success) -> Unit = {},
  ) = setContent { AppTheme { MobileFormRunner(controller, onSubmitted = onSubmitted) } }

  @Test
  fun header_showsTheFormTitleAndStepPosition() = runComposeUiTest {
    showRunner(RunnerTestForms.speciesAndNotes())

    onNodeWithText("Tree Survey").assertExists()
    onNodeWithText("Step 1 of 3").assertExists()
  }

  @Test
  fun header_showsTheHostsContextInsteadOfTheStepPosition() = runComposeUiTest {
    val controller = RunnerTestForms.speciesAndNotes()
    setContent {
      AppTheme { MobileFormRunner(controller, headerContext = { Text("Plot 7 • GeoID 42") }) }
    }

    onNodeWithText("Tree Survey").assertExists()
    onNodeWithText("Plot 7 • GeoID 42").assertExists()
    onNodeWithText("Step 1 of 3").assertDoesNotExist()
  }

  @Test
  fun header_hasOneCloseButtonAndNoStepsButton() = runComposeUiTest {
    var closed = 0
    setContent {
      AppTheme { MobileFormRunner(RunnerTestForms.speciesAndNotes(), onClose = { closed++ }) }
    }

    onNodeWithText("Steps (3)").assertDoesNotExist()
    onNodeWithContentDescription("Close form").performClick()

    assertEquals(1, closed)
  }

  @Test
  fun stepChip_opensTheStepSheet_whichClosesWithItsCloseButton() = runComposeUiTest {
    val controller = RunnerTestForms.speciesAndNotes()
    showRunner(controller)
    onNodeWithText("All form steps (3)").assertDoesNotExist()

    onNodeWithText("1 / 3").performClick()

    onNodeWithText("All form steps (3)").assertExists()
    // The step's own Back / Next bar stays under the sheet's scrim, not inside the list.
    onNodeWithContentDescription("Close list").performClick()

    assertFalse(controller.isOverviewOpen)
    onNodeWithText("All form steps (3)").assertDoesNotExist()
    assertEquals(0, controller.currentStepIndex)
  }

  @Test
  fun stepSheet_tappingAStep_jumpsToItAndClosesTheSheet() = runComposeUiTest {
    val controller = RunnerTestForms.speciesAndNotes()
    showRunner(controller)

    onNodeWithText("1 / 3").performClick()
    onNodeWithText("2. ", substring = true).performClick()

    assertEquals(1, controller.currentStepIndex)
    assertFalse(controller.isOverviewOpen)
    onNodeWithText("2 / 3").assertExists()
  }

  @Test
  fun review_editIconJumpsBackToTheQuestion() = runComposeUiTest {
    val controller = RunnerTestForms.speciesAndNotes()
    controller.updateString("/data/species", "Baobab")
    controller.jumpToStep(controller.steps.lastIndex)
    showRunner(controller)

    onNodeWithText("Review answers").assertExists()
    onAllNodesWithContentDescription("Edit")[0].performClick()

    assertEquals(0, controller.currentStepIndex)
  }

  @Test
  fun next_onAnUnansweredRequiredQuestion_staysAndShowsTheError() = runComposeUiTest {
    val controller = RunnerTestForms.speciesAndNotes()
    showRunner(controller)

    onNodeWithText("Next").performClick()

    assertEquals(0, controller.currentStepIndex)
    onNodeWithText("Species is required").assertExists()
  }

  @Test
  fun next_afterAnsweringTheQuestion_movesToTheNextStep() = runComposeUiTest {
    val controller = RunnerTestForms.speciesAndNotes()
    showRunner(controller)

    onNode(hasSetTextAction()).performTextInput("Baobab")
    onNodeWithText("Next").performClick()

    onNodeWithText("Step 2 of 3").assertExists()
  }

  @Test
  fun lastQuestion_offersReviewInsteadOfNext_andNoSkip() = runComposeUiTest {
    val controller = RunnerTestForms.speciesAndNotes()
    controller.updateString("/data/species", "Baobab")
    controller.nextStep()
    showRunner(controller)

    // Notes is optional and empty: there is no Skip, and Review moves on.
    onNodeWithText("Skip").assertDoesNotExist()
    onNodeWithText("Next").assertDoesNotExist()
    onNodeWithText("Review").performClick()

    assertIs<FormWizardStep.SummaryStep>(controller.currentStep)
  }

  @Test
  fun submit_onAValidForm_reportsTheFinalizedSubmission() = runComposeUiTest {
    val controller = RunnerTestForms.speciesAndNotes()
    controller.updateString("/data/species", "Baobab")
    controller.jumpToStep(controller.steps.lastIndex)
    var submitted: FinalizationResult.Success? = null
    showRunner(controller, onSubmitted = { submitted = it })

    onNodeWithText("Submit").performClick()

    assertNotNull(submitted)
    onNodeWithText("✓ Form finalized successfully").assertExists()
  }

  @Test
  fun repeatHub_withoutEntries_saysSo() = runComposeUiTest {
    showRunner(RunnerTestForms.branchRepeat())

    onNodeWithText("No repeat entries added yet.").assertExists()
  }

  @Test
  fun repeatHub_addEntry_opensTheNewEntrysFirstQuestion() = runComposeUiTest {
    val controller = RunnerTestForms.branchRepeat()
    showRunner(controller)

    onNodeWithText("Add Branch entry").performClick()

    onNodeWithText("Branch length (m)").assertExists()
    assertEquals(1, controller.currentStep.repeatContext?.repeatIndex)
  }

  @Test
  fun repeatHub_tappingAnEntry_opensIt() = runComposeUiTest {
    val controller = RunnerTestForms.branchRepeat()
    controller.addRepeatInstanceAndOpen("/data/branch")
    controller.openRepeatHub("/data/branch")
    showRunner(controller)

    onNodeWithText("1 entry").assertExists()
    onNodeWithText("Not started", useUnmergedTree = true).assertDoesNotExist()
    onNodeWithContentDescription("Not started", useUnmergedTree = true).assertExists()
    onNodeWithText("Add another Branch entry").assertExists()
    onNodeWithText("Branch #1").performClick()

    assertEquals(1, controller.currentStep.repeatContext?.repeatIndex)
  }

  @Test
  fun cascadingSelect_filtersOptionsByParentAndClearsStaleSelectionWhenParentChanges() =
    runComposeUiTest {
      val controller = RunnerTestForms.cascadingCountryRegion()
      showRunner(controller)

      // Country is optional: Next moves past it while it is empty (there is no Skip button), and
      // Region then prompts the collector to answer Country first.
      onNodeWithText("Skip").assertDoesNotExist()
      onNodeWithText("Next").performClick()
      onNodeWithText("Select an answer for 'Country' first").assertExists()

      // Go back, pick Kenya, and advance to Region: Nairobi + Other show, Kampala does not.
      onNodeWithText("Back").performClick()
      onNodeWithText("Kenya").performClick()
      onNodeWithText("Next").performClick()
      onNodeWithText("Nairobi").assertExists()
      onNodeWithText("Other").assertExists()
      onAllNodes(hasText("Kampala")).let { assertEquals(0, it.fetchSemanticsNodes().size) }

      // Select Nairobi, then go back and switch Country to Uganda: Nairobi is pruned and Kampala
      // replaces it on the Region screen.
      onNodeWithText("Nairobi").performClick()
      assertEquals(
        "nairobi",
        controller.formState.findFieldState("/data/region")?.value?.scalar_value?.string_value,
      )
      onNodeWithText("Back").performClick()
      onNodeWithText("Uganda").performClick()
      assertEquals(
        null,
        controller.formState.findFieldState("/data/region")?.value?.scalar_value?.string_value,
      )
      onNodeWithText("Next").performClick()
      onNodeWithText("Kampala").assertExists()
      onNodeWithText("Other").assertExists()
      onAllNodes(hasText("Nairobi")).let { assertEquals(0, it.fetchSemanticsNodes().size) }
    }

  @Test
  fun repeatHub_deletingAnEmptyEntry_needsNoConfirmation() = runComposeUiTest {
    val controller = RunnerTestForms.branchRepeat()
    controller.addRepeatInstanceAndOpen("/data/branch")
    controller.openRepeatHub("/data/branch")
    showRunner(controller)

    onNodeWithContentDescription("Delete Branch #1").performClick()

    onNodeWithText("No repeat entries added yet.").assertExists()
  }

  @Test
  fun repeatHub_deletingAnEntryWithAnswers_asksFirst() = runComposeUiTest {
    val controller = RunnerTestForms.branchRepeat()
    controller.addRepeatInstanceAndOpen("/data/branch")
    controller.updateDouble("/data/branch[1]/length_m", 2.5)
    controller.openRepeatHub("/data/branch")
    showRunner(controller)

    onNodeWithContentDescription("Delete Branch #1").performClick()
    onNodeWithText("Delete Branch #1?").assertExists()
    onNodeWithText("Its 1 answer will be deleted too. This can't be undone.").assertExists()
    onNodeWithText("Cancel").performClick()
    onNodeWithText("Branch #1").assertExists()

    onNodeWithContentDescription("Delete Branch #1").performClick()
    onNodeWithText("Delete").performClick()
    onNodeWithText("No repeat entries added yet.").assertExists()
  }

  @Test
  fun entryBar_namesTheEntryAndLeadsBackToTheList() = runComposeUiTest {
    val controller = RunnerTestForms.branchRepeat()
    controller.addRepeatInstanceAndOpen("/data/branch")
    showRunner(controller)

    onNodeWithText("Branch #1").assertExists()
    onNodeWithText("Entry #1 of 1").assertExists()
    // Adding happens from the list, not mid-entry; a single entry hides prev/next arrows.
    onNodeWithText("Add", substring = true).assertDoesNotExist()
    onNodeWithContentDescription("Previous entry").assertDoesNotExist()
    onNodeWithContentDescription("Next entry").assertDoesNotExist()
    onNodeWithText("All entries").performClick()

    assertIs<FormWizardStep.RepeatHubStep>(controller.currentStep)
  }

  @Test
  fun entryBar_withMultipleEntries_stepsBetweenEntries() = runComposeUiTest {
    val controller = RunnerTestForms.branchRepeat()
    controller.addRepeatInstanceAndOpen("/data/branch")
    controller.addRepeatInstanceAndOpen("/data/branch")
    controller.openRepeatInstance("/data/branch[1]")
    showRunner(controller)

    onNodeWithText("Branch #1").assertExists()
    onNodeWithText("Entry #1 of 2").assertExists()
    onNodeWithContentDescription("Previous entry").assertIsNotEnabled()
    onNodeWithContentDescription("Next entry").assertIsEnabled().performClick()

    onNodeWithText("Branch #2").assertExists()
    onNodeWithText("Entry #2 of 2").assertExists()
    onNodeWithContentDescription("Next entry").assertIsNotEnabled()
    onNodeWithContentDescription("Previous entry").assertIsEnabled().performClick()

    onNodeWithText("Branch #1").assertExists()
    assertEquals(1, controller.currentStep.repeatContext?.repeatIndex)
  }

  @Test
  fun entryBar_delete_returnsToTheList() = runComposeUiTest {
    val controller = RunnerTestForms.branchRepeat()
    controller.addRepeatInstanceAndOpen("/data/branch")
    controller.updateDouble("/data/branch[1]/length_m", 2.5)
    showRunner(controller)

    onNodeWithContentDescription("Delete Branch #1").performClick()
    onNodeWithText("Delete").performClick()

    assertIs<FormWizardStep.RepeatHubStep>(controller.currentStep)
    onNodeWithText("No repeat entries added yet.").assertExists()
  }

  private fun locationThenNotes(locationRequired: Boolean): FormRunnerViewModel =
    formController(
      title = "Plot Survey",
      model =
        """
        <instance><data id="plots" version="1"><plot/><notes/></data></instance>
        <bind nodeset="/data/plot" type="geopoint"${if (locationRequired) """ required="true()"""" else ""}/>
        <bind nodeset="/data/notes" type="string"/>
        """,
      body =
        """
        <input ref="/data/plot"><label>Plot location</label></input>
        <input ref="/data/notes"><label>Notes</label></input>
        """,
    )

  private fun ComposeUiTest.showRunnerWithGpsFix(controller: FormRunnerViewModel) = setContent {
    AppTheme {
      CompositionLocalProvider(LocalGeoLocationSource provides FixedGeoLocationSource(PARIS_FIX)) {
        MobileFormRunner(controller)
      }
    }
  }

  private val isInsideAScrollingArea =
    hasAnyAncestor(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))

  @Test
  fun next_onAnOptionalLocationLeftEmpty_isEnabledAndMovesOn() = runComposeUiTest {
    val controller = locationThenNotes(locationRequired = false)
    showRunnerWithGpsFix(controller)

    onNodeWithText("Skip").assertDoesNotExist()
    onNodeWithText("Next").assertIsEnabled().performClick()

    assertEquals(1, controller.currentStepIndex)
    onNodeWithText("Notes").assertExists()
  }

  @Test
  fun next_onARequiredLocationLeftEmpty_staysDisabledUntilItIsCaptured() = runComposeUiTest {
    val controller = locationThenNotes(locationRequired = true)
    showRunnerWithGpsFix(controller)

    onNodeWithText("Next").assertIsNotEnabled()
    assertEquals(0, controller.currentStepIndex)

    onNodeWithText("Capture location").performClick()
    onNodeWithText("Next").assertIsEnabled().performClick()

    assertEquals(1, controller.currentStepIndex)
  }

  @Test
  fun mapQuestion_fillsTheScreenBetweenTheBars_edgeToEdge() =
    runDesktopComposeUiTest(width = 412, height = 860) {
      showRunnerWithGpsFix(locationThenNotes(locationRequired = false))

      val root = onRoot().getUnclippedBoundsInRoot()
      val map = onNodeWithTag(GEO_MAP_FRAME_TAG).getUnclippedBoundsInRoot()
      assertEquals(root.left, map.left)
      assertEquals(root.right, map.right)
      // Far taller than the fixed-height map of a scrolling question.
      assertTrue(map.bottom - map.top > 400.dp, "map is ${map.bottom - map.top} tall")
      // The question doesn't scroll: its capture button stays right above the bottom bar.
      onNodeWithText("Plot location").assert(isInsideAScrollingArea.not())
      val capture = onNodeWithText("Capture location").getUnclippedBoundsInRoot()
      val back = onNodeWithText("Back").getUnclippedBoundsInRoot()
      assertTrue(capture.bottom <= back.top, "capture $capture, back $back")
      assertTrue(back.top - capture.bottom < 48.dp, "capture $capture, back $back")
    }

  @Test
  fun mapQuestion_onAShortScreen_scrollsWithItsFixedHeightMap() =
    runDesktopComposeUiTest(width = 412, height = 560) {
      showRunnerWithGpsFix(locationThenNotes(locationRequired = false))

      val map = onNodeWithTag(GEO_MAP_FRAME_TAG).getUnclippedBoundsInRoot()
      assertEquals(216.dp, map.bottom - map.top)
      onNodeWithText("Plot location").assert(isInsideAScrollingArea)
    }

  @Test
  fun textQuestion_usesTheFullWidthInAScrollingPage() =
    runDesktopComposeUiTest(width = 412, height = 860) {
      showRunner(RunnerTestForms.speciesAndNotes())

      // The input spans the screen but for the page margins; no card narrows it.
      val input = onNode(hasSetTextAction()).getUnclippedBoundsInRoot()
      assertEquals(16.dp, input.left)
      assertEquals(412.dp - 16.dp, input.right)
      onNode(hasSetTextAction()).assert(isInsideAScrollingArea)
    }

  @Test
  fun repeatEntryHeader_spansTheScreen_andStaysOutsideTheScrollingStep() = runComposeUiTest {
    val controller = RunnerTestForms.branchRepeat()
    controller.addRepeatInstanceAndOpen("/data/branch")
    showRunner(controller)

    val root = onRoot().getUnclippedBoundsInRoot()
    val header = onNodeWithTag(REPEAT_ENTRY_BAR_TAG).getUnclippedBoundsInRoot()
    assertEquals(root.left, header.left)
    assertEquals(root.right, header.right)
    onNodeWithText("Entry #1 of 1").assertExists()
    // The header is pinned: only the entry's question is inside the scrolling area.
    onNodeWithTag(REPEAT_ENTRY_BAR_TAG).assert(isInsideAScrollingArea.not())
    onNodeWithText("Branch length (m)").assert(isInsideAScrollingArea)
    assertTrue(header.bottom <= onNodeWithText("Branch length (m)").getUnclippedBoundsInRoot().top)
  }

  @Test
  fun review_showsEachRepeatEntryInItsOwnCard() = runComposeUiTest {
    val controller = RunnerTestForms.branchRepeat()
    controller.addRepeatInstanceAndOpen("/data/branch")
    controller.addRepeatInstanceAndOpen("/data/branch")
    controller.jumpToStep(controller.steps.lastIndex)
    showRunner(controller)

    // One titled card per entry, each listing the entry's question.
    onNodeWithText("Branch #1").assertExists()
    onNodeWithText("Branch #2").assertExists()
    assertEquals(2, onAllNodes(hasText("Branch length (m)")).fetchSemanticsNodes().size)
    val first = onNodeWithText("Branch #1").getUnclippedBoundsInRoot()
    val second = onNodeWithText("Branch #2").getUnclippedBoundsInRoot()
    assertTrue(first.bottom < second.top)

    // Editing from the second card opens the second entry.
    onAllNodesWithContentDescription("Edit")[1].performClick()

    assertEquals(2, controller.currentStep.repeatContext?.repeatIndex)
  }
}
