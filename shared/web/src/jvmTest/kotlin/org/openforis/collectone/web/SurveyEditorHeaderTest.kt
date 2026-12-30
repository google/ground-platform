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
package org.openforis.collectone.web

import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.app.data.seed.SampleSurveysData
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.web.navigation.MemoryBrowserHistory
import org.openforis.collectone.web.ui.WebAppState
import org.openforis.collectone.web.ui.surveyEditor

/**
 * End-to-end tests for the consolidated Survey editor header bar across survey-level sections,
 * forms, map layers, data tables, dirty states, long titles, and narrow desktop viewports.
 */
@OptIn(ExperimentalTestApi::class)
class SurveyEditorHeaderTest {
  private val exportDir: File? = System.getenv("HEADER_EDGE_SCREENSHOT_DIR")?.let(::File)

  private fun signedInState(): WebAppState =
    WebAppState(dataHolder = sampleDataHolder()).apply {
      viewModels.onboarding.signInWithGoogle(ignoreOffline = true)
      viewModels.onboarding.acceptTermsOfService()
    }

  private fun ComposeUiTest.showConsole(state: WebAppState, path: String) {
    setContent { WebConsoleApp(state = state, browserHistory = MemoryBrowserHistory(path)) }
    waitForIdle()
  }

  private fun ComposeUiTest.maybeExport(name: String) {
    val dir = exportDir ?: return
    dir.mkdirs()
    val bitmap = onAllNodes(isRoot()).onFirst().captureToImage().asSkiaBitmap()
    val png = Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)!!
    File(dir, "$name.png").writeBytes(png.bytes)
  }

  @Test
  fun surveyDetails_keepsSurveyEditorAndOrgName_andHidesAppOverflowMenu() =
    runDesktopComposeUiTest(width = 1440, height = 900) {
      val state = signedInState()
      val surveyId = state.viewModels.dashboardSurveys.uiState.value.activeSurveyId
      showConsole(state, "/surveys/$surveyId/editor")

      onNodeWithText("Survey editor").assertIsDisplayed()
      onAllNodesWithText("Kenya Forest Service").onFirst().assertIsDisplayed()
      onNodeWithText("All changes published").assertIsDisplayed()
      onAllNodesWithContentDescription("More options").assertCountEquals(0)
    }

  @Test
  fun formEditor_consolidatesHeader_hidesRedundantMetadata_andShowsFormOnlyOverflow() =
    runDesktopComposeUiTest(width = 1440, height = 900) {
      val state = signedInState()
      val surveyId = state.viewModels.dashboardSurveys.uiState.value.activeSurveyId
      val firstForm = state.surveyEditor.uiState.value.forms.first()
      showConsole(state, "/surveys/$surveyId/editor/forms/${firstForm.key}")

      // Redundant survey-level header text and filler subtitle are hidden.
      onAllNodesWithText("Survey editor").assertCountEquals(0)
      onAllNodesWithText("Kenya Forest Service").assertCountEquals(0)
      onAllNodesWithText("Design questions, display logic, and flows.").assertCountEquals(0)

      // Stacked titles and floating publish status appear in the top bar.
      onAllNodesWithText(state.surveyEditor.uiState.value.details.title)
        .onFirst()
        .assertIsDisplayed()
      onAllNodesWithText(firstForm.form.title).onFirst().assertIsDisplayed()
      onNodeWithText("All changes published").assertIsDisplayed()

      // Form toolbar controls work from the single top bar.
      onNodeWithText("Web").performClick()
      waitForIdle()
      assertEquals(
        FormPreviewTarget.WEB,
        state.surveyEditor.formEditor(firstForm.key).editor.uiState.value.previewTarget,
      )
      onNodeWithText("Mobile").performClick()
      waitForIdle()
      assertEquals(
        FormPreviewTarget.MOBILE,
        state.surveyEditor.formEditor(firstForm.key).editor.uiState.value.previewTarget,
      )

      onNodeWithText("Form settings").performClick()
      waitForIdle()
      assertTrue(
        state.surveyEditor.formEditor(firstForm.key).editor.uiState.value.isFormSettingsSelected
      )

      // Overflow menu shows form actions only (no app-level items).
      onNodeWithContentDescription("More options").performClick()
      waitForIdle()
      onNodeWithText("Download XForms XML").assertIsDisplayed()
      onNodeWithText("Save as template…").assertIsDisplayed()
      onNodeWithText("Delete form").assertIsDisplayed()
      onAllNodesWithText("Manage organizations").assertCountEquals(0)
      onAllNodesWithText("About").assertCountEquals(0)
    }

  @Test
  fun formEditor_dirtyAndLongTitlesOnNarrowDesktop_preservesTitlesAndMovesSettingsToOverflow() =
    runDesktopComposeUiTest(width = 1200, height = 900) {
      val state = signedInState()
      val surveyId = state.viewModels.dashboardSurveys.uiState.value.activeSurveyId
      val firstForm = state.surveyEditor.uiState.value.forms.first()
      showConsole(state, "/surveys/$surveyId/editor/forms/${firstForm.key}")

      val longSurveyTitle = "Extremely Long Regional Forestry & Biodiversity Monitoring Survey 2026"
      val longFormTitle = "Detailed Field Observation & Plot Verification Form (Extended)"
      val formEditor = state.surveyEditor.formEditor(firstForm.key)
      runOnIdle {
        state.surveyEditor.updateDetails { it.copy(title = longSurveyTitle) }
        formEditor.editor.updateTitle(longFormTitle)
        formEditor.questions.addQuestion(EditorQuestionType.TEXT)
      }
      waitForIdle()
      maybeExport("edge_form_narrow_1200_dirty_long_titles")

      // Both stacked titles remain visible and dirty lifecycle controls stay accessible.
      onAllNodesWithText(longSurveyTitle).onFirst().assertIsDisplayed()
      onAllNodesWithText(longFormTitle).onFirst().assertIsDisplayed()
      onNodeWithText("Discard changes").assertIsDisplayed()
      onNodeWithText("Republish").assertIsDisplayed()

      // Undo works from the consolidated header.
      onNodeWithContentDescription("Undo").performClick()
      waitForIdle()
      onNodeWithContentDescription("Redo").assertIsDisplayed()

      // On narrow dirty widths, Form settings moves into the overflow menu and remains usable.
      onAllNodesWithText("Form settings").assertCountEquals(0)
      onNodeWithContentDescription("More options").performClick()
      waitForIdle()
      onNodeWithText("Form settings").assertIsDisplayed().performClick()
      waitForIdle()
      assertTrue(formEditor.editor.uiState.value.isFormSettingsSelected)
    }

  @Test
  fun formEditor_dirtyStateAtStandardDesktopWidth_rendersCleanly() =
    runDesktopComposeUiTest(width = 1440, height = 900) {
      val state = signedInState()
      val surveyId = state.viewModels.dashboardSurveys.uiState.value.activeSurveyId
      val firstForm = state.surveyEditor.uiState.value.forms.first()
      showConsole(state, "/surveys/$surveyId/editor/forms/${firstForm.key}")

      runOnIdle {
        state.surveyEditor.formEditor(firstForm.key).questions.addQuestion(EditorQuestionType.TEXT)
      }
      waitForIdle()
      maybeExport("edge_form_1440_dirty")

      onNodeWithText("Unpublished changes").assertIsDisplayed()
      onNodeWithText("Discard changes").assertIsDisplayed()
      onNodeWithText("Republish").assertIsDisplayed()
    }

  @Test
  fun mapLayerAndDataTable_consolidateHeader_hideAppOverflow_andExposeDatasetOverflow() =
    runDesktopComposeUiTest(width = 1440, height = 900) {
      val state = signedInState()
      val surveyId = state.viewModels.dashboardSurveys.uiState.value.activeSurveyId
      val mapLayer = state.surveyEditor.uiState.value.mapLayers.first()

      showConsole(state, "/surveys/$surveyId/editor/datasets/${mapLayer.key}")

      onAllNodesWithText("Survey editor").assertCountEquals(0)
      onAllNodesWithText("Kenya Forest Service").assertCountEquals(0)
      onAllNodesWithText(mapLayer.displayName).onFirst().assertIsDisplayed()
      onNodeWithText("All changes published").assertIsDisplayed()
      onNodeWithContentDescription("Undo").assertIsDisplayed()
      onNodeWithContentDescription("Redo").assertIsDisplayed()

      // Overflow menu shows only the map layer delete action (no app-level items).
      onNodeWithContentDescription("More options for ${mapLayer.displayName}").performClick()
      waitForIdle()
      onNodeWithText("Delete map layer…").assertIsDisplayed()
      onAllNodesWithText("Manage organizations").assertCountEquals(0)
      onAllNodesWithText("About").assertCountEquals(0)

      // Add a data table and verify the same consolidated header & overflow behavior.
      runOnIdle { state.surveyEditor.addDataset(DatasetKind.DATA_TABLE) }
      waitForIdle()
      val dataTable = state.surveyEditor.uiState.value.dataTables.last()
      maybeExport("edge_data_table_1440")

      onAllNodesWithText("Survey editor").assertCountEquals(0)
      onNodeWithText("Unpublished changes").assertIsDisplayed()
      onNodeWithContentDescription("More options for ${dataTable.displayName}").performClick()
      waitForIdle()
      onNodeWithText("Delete data table…").assertIsDisplayed()
      onAllNodesWithText("About").assertCountEquals(0)
    }

  @Test
  fun closedSurveyDataset_hidesOverflowMenuWhenReadOnly() =
    runDesktopComposeUiTest(width = 1440, height = 900) {
      val state = signedInState()
      state.openSurveyOnWeb(SampleSurveysData.CLOSED_SURVEY_ID)
      val dataset = state.surveyEditor.uiState.value.datasets.first()
      showConsole(
        state,
        "/surveys/${SampleSurveysData.CLOSED_SURVEY_ID}/editor/datasets/${dataset.key}",
      )

      onAllNodesWithContentDescription("More options for ${dataset.displayName}")
        .assertCountEquals(0)
      onAllNodesWithContentDescription("More options").assertCountEquals(0)
    }
}
