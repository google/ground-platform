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
package org.openforis.collectone.web.ui.formeditor

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.seed.FormEditorSamples
import org.openforis.collectone.app.domain.model.FormAvailability
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorDatasetProperty
import org.openforis.collectone.app.domain.model.editor.EditorFieldMapping
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorPropertyKind
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EditorSaveTo
import org.openforis.collectone.app.domain.model.editor.EntityIdSource
import org.openforis.collectone.app.domain.model.editor.SaveToMode
import org.openforis.collectone.web.ui.surveyeditor.formEditorViewModel
import org.openforis.collectone.web.ui.surveyeditor.ui

/**
 * Platform variant (Web / Google Earth) and compatibility click interactions in the Form editor.
 */
@OptIn(ExperimentalTestApi::class)
class FormEditorVariantsClickTest {
  private fun samplePlotsLayer() =
    EditorDataset(
      id = "sample_plots",
      displayName = "Sample plots",
      isMapLayer = true,
      keyProperty = "id",
      labelProperty = "id",
      properties =
        listOf(
          EditorDatasetProperty("id", "ID", EditorPropertyKind.TEXT),
          EditorDatasetProperty("visit_date", "Visit date", EditorPropertyKind.DATE),
        ),
    )

  private fun shadeTreeVisitUpdating(datasetId: String = "sample_plots") =
    FormEditorSamples.shadeTreeVisit()
      .copy(
        saveTo =
          EditorSaveTo(
            mode = SaveToMode.UPDATE,
            targetDatasetId = datasetId,
            mappings = listOf(EditorFieldMapping("q1", "visit_date")),
          )
      )

  @Test
  fun enablingOpenInGoogleEarthShowsConfirmationDialogAndDisplaysErrorsOnUnsupportedQuestions() =
    withEditor(
      form = shadeTreeVisitUpdating(),
      datasets = listOf(samplePlotsLayer()),
    ) { state ->
      runOnIdle {
        state.editor.updateAvailability(FormAvailability.BOTH)
        state.editor.selectForm()
      }
      waitForIdle()
      assertFalse(state.ui.form.openInGoogleEarth)

      // Click "Enable Open in Google Earth" -> confirmation dialog should appear without enabling
      // yet.
      onNodeWithText("Enable Open in Google Earth").performScrollTo().performClick()
      waitForIdle()
      assertFalse(state.ui.form.openInGoogleEarth)
      onNodeWithText("Enable Open in Google Earth?").assertExists()
      onNodeWithText(
          "Some question types aren't supported in Google Earth and will not be available."
        )
        .assertExists()

      // Clicking "Cancel" dismisses the dialog and keeps openInGoogleEarth disabled.
      onNodeWithText("Cancel").performClick()
      waitForIdle()
      onNodeWithText("Enable Open in Google Earth?").assertDoesNotExist()
      assertFalse(state.ui.form.openInGoogleEarth)

      // Click "Enable Open in Google Earth" again and confirm with "Enable".
      onNodeWithText("Enable Open in Google Earth").performScrollTo().performClick()
      waitForIdle()
      onNodeWithText("Enable").performClick()
      waitForIdle()
      onNodeWithText("Enable Open in Google Earth?").assertDoesNotExist()
      assertTrue(state.ui.form.openInGoogleEarth)

      // The default sample form has 2 unsupported questions in Google Earth: q2 (Location) and q5
      // (Photo).
      onNodeWithText("2 questions use field types that aren't supported in Google Earth.")
        .assertExists()
      assertEquals(listOf("q2", "q5"), state.ui.googleEarthIncompatibleQuestions.map { it.key })

      // Select Photo question (q5) and verify the Google Earth error is displayed in
      // QuestionPropertiesPanel.
      runOnIdle { state.editor.select("q5") }
      waitForIdle()
      onNodeWithText(
          "• \"Canopy photo\" (Photo) isn't supported in Google Earth. Remove it, change its question type, or turn off Enable Open in Google Earth."
        )
        .assertExists()

      // Select Location question (q2) and verify the Google Earth error is displayed alongside the
      // GPS-only web error.
      runOnIdle { state.editor.select("q2") }
      waitForIdle()
      onNodeWithText(
          "• \"Farm location\" (Point) isn't supported in Google Earth. Remove it, change its question type, or turn off Enable Open in Google Earth."
        )
        .assertExists()

      // Deselect and turn off "Enable Open in Google Earth" -> disables immediately without
      // confirmation dialog.
      runOnIdle { state.editor.selectForm() }
      waitForIdle()
      onNodeWithText("Enable Open in Google Earth").performScrollTo().performClick()
      waitForIdle()
      onNodeWithText("Enable Open in Google Earth?").assertDoesNotExist()
      assertFalse(state.ui.form.openInGoogleEarth)
      onNodeWithText("2 questions use field types that aren't supported in Google Earth.")
        .assertDoesNotExist()
    }

  @Test
  fun deleteQuestionButtonShowsConfirmationWarningAndFlagsQuestionAsDeleted() =
    runDesktopComposeUiTest(width = 1600, height = 1000) {
      val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
      setContent {
        MaterialTheme {
          val uiState by state.editor.uiState.collectAsState()
          FormEditorPage(
            viewModels = state,
            isDarkTheme = false,
          )
        }
      }

      val initialCount = state.ui.form.questions.size
      assertEquals("q1", state.ui.selectedKey)

      // Click the "Delete question" button in the question editor and verify the confirmation
      // dialog.
      onNodeWithText("Delete question").performScrollTo().performClick()
      waitForIdle()
      onNodeWithText("Delete question?").assertExists()
      onNodeWithText(
          "This question will be flagged as deleted. Users will no longer see it once their devices sync, and any data already collected will be preserved."
        )
        .assertExists()

      // Cancel keeps the question active and unflagged.
      onNodeWithText("Cancel").performClick()
      waitForIdle()
      onNodeWithText("Delete question?").assertDoesNotExist()
      assertEquals(initialCount, state.ui.form.questions.size)
      assertTrue(state.ui.form.deletedQuestions.isEmpty())

      // Click the "Delete question" button again and confirm deletion.
      onNodeWithText("Delete question").performScrollTo().performClick()
      waitForIdle()
      onNodeWithText("Delete question?").assertExists()
      onNodeWithText("Delete").performClick()
      waitForIdle()

      assertEquals(initialCount - 1, state.ui.form.questions.size)
      assertNull(state.ui.form.find("q1"))
      val deleted = state.ui.form.deletedQuestions.single()
      assertEquals("q1", deleted.key)
      assertEquals("visit_date", deleted.name)
      assertTrue(deleted.isDeleted)
    }

  @Test
  fun openInGoogleEarthToggleAppearsInFormSettingsOnlyAndNotInWebLayoutPane() =
    withEditor(
      form = shadeTreeVisitUpdating().copy(availability = FormAvailability.BOTH),
      datasets = listOf(samplePlotsLayer()),
    ) { state ->
      // Select a question and switch to Web layout so Form Settings is closed while Web layout is
      // visible: the Google Earth toggle must not be pinned above the Web layout canvas.
      runOnIdle { state.editor.select("q1") }
      waitForIdle()
      onNodeWithText("Web").performClick()
      waitForIdle()
      onAllNodesWithText("Enable Open in Google Earth").assertCountEquals(0)

      // Opening Form settings shows the single Google Earth toggle inside Availability, and
      // clicking it and confirming toggles openInGoogleEarth.
      onNodeWithText("Form settings").performClick()
      waitForIdle()
      onAllNodesWithText("Enable Open in Google Earth").assertCountEquals(1)
      assertFalse(state.ui.form.openInGoogleEarth)

      onNodeWithText("Enable Open in Google Earth").performScrollTo().performClick()
      waitForIdle()
      onNodeWithText("Enable").performClick()
      waitForIdle()
      assertTrue(state.ui.form.openInGoogleEarth)
    }

  @Test
  fun openInGoogleEarthToggleIsGatedOnUpdatingSelectedMapFeature() =
    withEditor(
      form = FormEditorSamples.shadeTreeVisit(),
      datasets = listOf(samplePlotsLayer()),
    ) { state ->
      // Stage 1: Hidden while Available on web is off.
      runOnIdle { state.editor.selectForm() }
      waitForIdle()
      onAllNodesWithText("Enable Open in Google Earth").assertCountEquals(0)

      // Stage 2: Turning on Available on web while in SaveToMode.CREATE reveals the row disabled
      // with a concise explanation.
      runOnIdle { state.editor.updateAvailability(FormAvailability.BOTH) }
      waitForIdle()
      onNodeWithText("Enable Open in Google Earth").performScrollTo().assertIsNotEnabled()
      onNodeWithText(
          "To turn this on, open Advanced under Submissions and set \"When the form is " +
            "submitted\" to update the features of a map layer."
        )
        .assertExists()
      onNodeWithText("Enable Open in Google Earth").performClick()
      waitForIdle()
      onNodeWithText("Enable Open in Google Earth?").assertDoesNotExist()
      assertFalse(state.ui.form.openInGoogleEarth)

      // Updating a Map layer via Question answer explains that "Selected on map" is required.
      runOnIdle {
        state.saveTo.setSaveToMode(SaveToMode.UPDATE)
        state.saveTo.setIdSource(EntityIdSource.QUESTION)
      }
      waitForIdle()
      onNodeWithText("Enable Open in Google Earth").performScrollTo().assertIsNotEnabled()
      onNodeWithText(
          "To turn this on, open Advanced under Submissions and set \"Find the map feature " +
            "by\" to \"Selected on map\"."
        )
        .assertExists()

      // Switching back to Selected on map enables the toggle, and turning off Update mode
      // auto-clears and disables it again.
      runOnIdle { state.saveTo.setIdSource(EntityIdSource.SELECTED_FEATURE) }
      waitForIdle()
      onNodeWithText("Enable Open in Google Earth").performScrollTo().assertIsEnabled()
      onNodeWithText(
          "Turn on to let collectors fill in this form in Google Earth, in the balloon of a map " +
            "feature."
        )
        .assertExists()
      onNodeWithText("Enable Open in Google Earth").performClick()
      waitForIdle()
      onNodeWithText("Enable").performClick()
      waitForIdle()
      assertTrue(state.ui.form.openInGoogleEarth)

      runOnIdle { state.saveTo.setSaveToMode(SaveToMode.CREATE) }
      waitForIdle()
      assertFalse(state.ui.form.openInGoogleEarth)
      onNodeWithText("Enable Open in Google Earth").performScrollTo().assertIsNotEnabled()
      onNodeWithText(
          "To turn this on, open Advanced under Submissions and set \"When the form is " +
            "submitted\" to update the features of a map layer."
        )
        .assertExists()
    }

  @Test
  fun addQuestionMenu_enablesGeometryForWebAndDisablesForGoogleEarth() =
    withEditor(
      form = shadeTreeVisitUpdating(),
      datasets = listOf(samplePlotsLayer()),
    ) { state ->
      runOnIdle {
        state.editor.updateAvailability(FormAvailability.WEB)
        state.editor.selectForm()
      }
      waitForIdle()
      assertFalse(state.ui.isGoogleEarthEnabled)

      // On a web form, Point, Line, and Polygon are enabled in the Add Question menu.
      onNodeWithText("Add question").performClick()
      waitForIdle()
      onAllNodesWithText("Point").onLast().assertIsEnabled()
      onAllNodesWithText("Line").onLast().assertIsEnabled()
      onAllNodesWithText("Polygon").onLast().assertIsEnabled()
      onAllNodesWithText("Short text").onLast().performClick()
      waitForIdle()

      // Enable Open in Google Earth -> Point, Line, Polygon, and media types are disabled.
      runOnIdle {
        state.editor.selectForm()
        state.editor.updateOpenInGoogleEarth(true)
      }
      waitForIdle()
      assertTrue(state.ui.isGoogleEarthEnabled)

      onNodeWithText("Add question").performClick()
      waitForIdle()
      onAllNodesWithText("Short text").onLast().assertIsEnabled()
      onAllNodesWithText("Point").onLast().assertIsNotEnabled()
      onAllNodesWithText("Line").onLast().assertIsNotEnabled()
      onAllNodesWithText("Polygon").onLast().assertIsNotEnabled()
      onAllNodesWithText("Photo").onLast().assertIsNotEnabled()
      onAllNodesWithText("Video").onLast().assertIsNotEnabled()
      onAllNodesWithText("Audio").onLast().assertIsNotEnabled()
    }

  @Test
  fun enablingWebVariantShowsConfirmationDialogFromToggleAndBanner() = withEditor { state ->
    runOnIdle { state.editor.selectForm() }
    waitForIdle()
    assertEquals(FormAvailability.MOBILE, state.ui.form.availability)

    // Toggling "Available on web" on shows confirmation dialog before enabling.
    onNodeWithText("Available on web").performScrollTo().performClick()
    waitForIdle()
    assertEquals(FormAvailability.MOBILE, state.ui.form.availability)
    onNodeWithText("Enable on web?").assertExists()
    onNodeWithText("Some question types aren't supported on web and will not be available.")
      .assertExists()

    // Cancel keeps web availability off.
    onNodeWithText("Cancel").performClick()
    waitForIdle()
    onNodeWithText("Enable on web?").assertDoesNotExist()
    assertEquals(FormAvailability.MOBILE, state.ui.form.availability)

    // Confirming enables web availability; turning it off disables immediately without a dialog.
    onNodeWithText("Available on web").performScrollTo().performClick()
    waitForIdle()
    onNodeWithText("Enable").performClick()
    waitForIdle()
    assertEquals(FormAvailability.BOTH, state.ui.form.availability)

    onNodeWithText("Available on web").performScrollTo().performClick()
    waitForIdle()
    onNodeWithText("Enable on web?").assertDoesNotExist()
    assertEquals(FormAvailability.MOBILE, state.ui.form.availability)

    // Clicking "Enable" on the Web canvas disabled banner shows the same confirmation dialog.
    onNodeWithText("Web").performClick()
    waitForIdle()
    onNodeWithText("Not available on web").assertExists()
    onNodeWithText("Enable").performClick()
    waitForIdle()
    onNodeWithText("Enable on web?").assertExists()
    onAllNodesWithText("Enable").onLast().performClick()
    waitForIdle()
    assertEquals(FormAvailability.BOTH, state.ui.form.availability)
  }

  @Test
  fun addQuestionDropdownDisablesIncompatibleQuestionTypesForEnabledVariants() =
    withEditor(
      form =
        EditorForm(
          formId = "variant_menu_test",
          title = "Variant Menu Test",
          availability = FormAvailability.MOBILE,
          saveTo =
            EditorSaveTo(
              mode = SaveToMode.UPDATE,
              targetDatasetId = "sample_plots",
              idSource = EntityIdSource.SELECTED_FEATURE,
            ),
          questions = listOf(EditorQuestion("q1", "first", EditorQuestionType.TEXT, "First step")),
        ),
      datasets = listOf(samplePlotsLayer()),
    ) { state ->
      onNodeWithText("Add question").performClick()
      waitForIdle()
      onAllNodesWithText("Point").onLast().assertIsEnabled()
      onAllNodesWithText("Line").onLast().assertIsEnabled()
      onAllNodesWithText("Polygon").onLast().assertIsEnabled()
      onAllNodesWithText("Photo").onLast().assertIsEnabled()
      onAllNodesWithText("Date").onLast().assertIsEnabled()

      // Enabling web keeps geometry, media, and basic types enabled.
      runOnIdle { state.editor.updateAvailability(FormAvailability.BOTH) }
      waitForIdle()
      onAllNodesWithText("Point").onLast().assertIsEnabled()
      onAllNodesWithText("Line").onLast().assertIsEnabled()
      onAllNodesWithText("Polygon").onLast().assertIsEnabled()
      onAllNodesWithText("Photo").onLast().assertIsEnabled()
      onAllNodesWithText("Video").onLast().assertIsEnabled()
      onAllNodesWithText("Audio").onLast().assertIsEnabled()
      onAllNodesWithText("Date").onLast().assertIsEnabled()

      // Enabling Google Earth disables geometry and media types.
      runOnIdle { state.editor.updateOpenInGoogleEarth(true) }
      waitForIdle()
      onAllNodesWithText("Point").onLast().assertIsNotEnabled()
      onAllNodesWithText("Photo").onLast().assertIsNotEnabled()
      onAllNodesWithText("Video").onLast().assertIsNotEnabled()
      onAllNodesWithText("Audio").onLast().assertIsNotEnabled()
      onAllNodesWithText("Date").onLast().assertIsEnabled()

      // Clicking a disabled question type does not add it.
      onAllNodesWithText("Point").onLast().performClick()
      waitForIdle()
      assertEquals(1, state.ui.form.questions.size)

      // Clicking an enabled question type adds it and closes the menu.
      onAllNodesWithText("Date").onLast().performClick()
      waitForIdle()
      assertEquals(2, state.ui.form.questions.size)
      assertEquals(EditorQuestionType.DATE, state.ui.form.questions.last().type)
    }
}
