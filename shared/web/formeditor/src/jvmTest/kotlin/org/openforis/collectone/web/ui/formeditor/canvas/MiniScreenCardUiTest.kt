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
package org.openforis.collectone.web.ui.formeditor.canvas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import org.openforis.collectone.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.app.domain.model.editor.EditorChoice
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorDatasetRow
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EditorSection
import org.openforis.collectone.app.domain.model.editor.EditorValidation
import org.openforis.collectone.app.domain.model.editor.GeometryCapture
import org.openforis.collectone.app.domain.model.editor.MediaSource
import org.openforis.collectone.ui.AppTheme
import org.openforis.collectone.ui.controls.Surface

/**
 * Verifies that flow-canvas [ScreenPreviewCard] / [MiniScreen] cards mirror the mobile
 * `MobileFormRunner` chrome and question widget visuals across all question types.
 */
@OptIn(ExperimentalTestApi::class)
class MiniScreenCardUiTest {

  private fun sampleDataset() =
    EditorDataset(
      id = "tree_species",
      displayName = "Tree species",
      isMapLayer = false,
      keyProperty = "code",
      labelProperty = "common_name",
      properties = emptyList(),
      rows =
        listOf(
          EditorDatasetRow("grevillea", "Silky oak"),
          EditorDatasetRow("albizia", "Albizia"),
          EditorDatasetRow("cordia", "East African cordia"),
        ),
    )

  @Test
  fun textAndLongTextShowMobileFieldAndCharacterCounter() =
    runDesktopComposeUiTest(width = 760, height = 500) {
      val shortDefault =
        EditorQuestion("q1", "farmer", EditorQuestionType.TEXT, "Farmer name", required = true)
      val shortCustom =
        EditorQuestion(
          "q2",
          "code",
          EditorQuestionType.TEXT,
          "Plot code",
          validation = EditorValidation(max = "80"),
        )
      val paragraph = EditorQuestion("q3", "notes", EditorQuestionType.LONG_TEXT, "Field notes")
      val form = EditorForm("f1", "Forest Audit", listOf(shortDefault, shortCustom, paragraph))

      setContent {
        AppTheme {
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            form.questions.forEachIndexed { idx, q ->
              ScreenPreviewCard(idx, q, form, emptyList(), idx == 0, false, false, {})
            }
          }
        }
      }

      onAllNodesWithText("Enter response...", useUnmergedTree = true).assertCountEquals(3)
      onAllNodesWithText("09:41", useUnmergedTree = true).assertCountEquals(3)
      onAllNodesWithText("Q1", useUnmergedTree = true).assertCountEquals(0)
      onAllNodesWithText("Short text", useUnmergedTree = true).assertCountEquals(2)
      onAllNodesWithText("Short text • Required", useUnmergedTree = true).assertCountEquals(0)
      onNodeWithText("0 / 255", useUnmergedTree = true).assertExists()
      onNodeWithText("0 / 80", useUnmergedTree = true).assertExists()
      onNodeWithText("0 / 2000", useUnmergedTree = true).assertExists()
      onNodeWithText("Farmer name *", useUnmergedTree = true).assertExists()
      onNodeWithText("Step 1 of 4", useUnmergedTree = true).assertExists()
      onNodeWithText("1 / 4", useUnmergedTree = true).assertExists()
      onNodeWithText("Step 3 of 4", useUnmergedTree = true).assertExists()
      onNodeWithText("3 / 4", useUnmergedTree = true).assertExists()
      onNodeWithText("Review", useUnmergedTree = true).assertExists()
    }

  @Test
  fun numberAndDateShowMobileFieldHints() =
    runDesktopComposeUiTest(width = 760, height = 500) {
      val integerQ =
        EditorQuestion("q1", "trees", EditorQuestionType.NUMBER, "Tree count", decimalPlaces = 0)
      val decimalQ =
        EditorQuestion(
          "q2",
          "height",
          EditorQuestionType.NUMBER,
          "Canopy height",
          decimalPlaces = 2,
        )
      val dateQ = EditorQuestion("q3", "visited", EditorQuestionType.DATE, "Visit date")
      val form = EditorForm("f1", "Forest Audit", listOf(integerQ, decimalQ, dateQ))

      setContent {
        AppTheme {
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            form.questions.forEachIndexed { idx, q ->
              ScreenPreviewCard(idx, q, form, emptyList(), false, false, false, {})
            }
          }
        }
      }

      onNodeWithText("0", useUnmergedTree = true).assertExists()
      onNodeWithText("0.0", useUnmergedTree = true).assertExists()
      onNodeWithText("YYYY-MM-DD", useUnmergedTree = true).assertExists()
    }

  @Test
  fun selectChoicesShowMobileCardRowsColorsTruncationAndAddNew() =
    runDesktopComposeUiTest(width = 520, height = 500) {
      val colored =
        EditorQuestion(
          key = "q1",
          name = "condition",
          type = EditorQuestionType.SELECT_ONE,
          label = "Plot condition",
          choices =
            listOf(
              EditorChoice("good", "Healthy", colorHex = "#2E7D32"),
              EditorChoice("fair", "Fair", colorHex = "#F9A825"),
              EditorChoice("poor", "Degraded", colorHex = "#C62828"),
              EditorChoice("unknown", "Unknown"),
            ),
        )
      val datasetBacked =
        EditorQuestion(
          key = "q2",
          name = "species",
          type = EditorQuestionType.SELECT_MULTIPLE,
          label = "Shade species",
          choiceSource = ChoiceSource.DATA_TABLE,
          choiceDatasetId = "tree_species",
          allowAddEntity = true,
        )
      val datasets = listOf(sampleDataset())
      val form = EditorForm("f1", "Forest Audit", listOf(colored, datasetBacked))

      setContent {
        AppTheme {
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ScreenPreviewCard(0, colored, form, datasets, false, false, false, {})
            ScreenPreviewCard(1, datasetBacked, form, datasets, false, false, false, {})
          }
        }
      }

      onNodeWithTag("preview-choice-color-card-good", useUnmergedTree = true).assertExists()
      onNodeWithTag("preview-choice-color-card-poor", useUnmergedTree = true).assertExists()
      onAllNodesWithText("+1 more", useUnmergedTree = true).assertCountEquals(2)
      onNodeWithText("Tree species", useUnmergedTree = true).assertExists()
      onNodeWithText("Silky oak", useUnmergedTree = true).assertExists()
      onNodeWithText("Add new", useUnmergedTree = true).assertExists()
    }

  @Test
  fun geometryCardsShowStaticMapVertexBadgeAndMobileCaptureAction() =
    runDesktopComposeUiTest(width = 760, height = 500) {
      val point =
        EditorQuestion(
          "q1",
          "loc",
          EditorQuestionType.LOCATION,
          "Plot center",
          capture = GeometryCapture.GPS_ONLY,
        )
      val line =
        EditorQuestion(
          "q2",
          "transect",
          EditorQuestionType.LINE,
          "Transect line",
          capture = GeometryCapture.GPS_ONLY,
        )
      val polygon =
        EditorQuestion(
          "q3",
          "boundary",
          EditorQuestionType.POLYGON,
          "Parcel boundary",
          capture = GeometryCapture.GPS_OR_MAP,
        )
      val form = EditorForm("f1", "Forest Audit", listOf(point, line, polygon))

      setContent {
        AppTheme {
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            form.questions.forEachIndexed { idx, q ->
              ScreenPreviewCard(idx, q, form, emptyList(), false, false, false, {})
            }
          }
        }
      }

      onAllNodesWithText("GPS • ±4m", useUnmergedTree = true).assertCountEquals(3)
      onAllNodesWithText("0 vertices", useUnmergedTree = true).assertCountEquals(2)
      onNodeWithText("Capture location", useUnmergedTree = true).assertExists()
      onNodeWithText("Start walking", useUnmergedTree = true).assertExists()
      onNodeWithText("Capture vertex", useUnmergedTree = true).assertExists()
    }

  @Test
  fun mediaAndNoteCardsMatchMobileChrome() =
    runDesktopComposeUiTest(width = 980, height = 500) {
      val photoLocked =
        EditorQuestion(
          "q1",
          "photo",
          EditorQuestionType.PHOTO,
          "Canopy photo",
          mediaSource = MediaSource.CAPTURE_ONLY,
        )
      val videoUpload =
        EditorQuestion(
          "q2",
          "video",
          EditorQuestionType.VIDEO,
          "Plot walkthrough",
          mediaSource = MediaSource.CAPTURE_OR_UPLOAD,
        )
      val audio =
        EditorQuestion(
          "q3",
          "audio",
          EditorQuestionType.AUDIO,
          "Interview clip",
          mediaSource = MediaSource.CAPTURE_ONLY,
        )
      val note =
        EditorQuestion(
          "q4",
          "intro",
          EditorQuestionType.NOTE,
          "Review safety checklist",
          required = true,
        )
      val form = EditorForm("f1", "Forest Audit", listOf(photoLocked, videoUpload, audio, note))

      setContent {
        AppTheme {
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            form.questions.forEachIndexed { idx, q ->
              ScreenPreviewCard(idx, q, form, emptyList(), false, false, false, {})
            }
          }
        }
      }

      onNodeWithText("Take photo", useUnmergedTree = true).assertExists()
      onNodeWithText("Record video", useUnmergedTree = true).assertExists()
      onNodeWithText("Record audio", useUnmergedTree = true).assertExists()
      onAllNodesWithText("Capture only", useUnmergedTree = true).assertCountEquals(2)
      onAllNodesWithText("Choose from device", useUnmergedTree = true).assertCountEquals(1)
      onNodeWithText("Read-only", useUnmergedTree = true).assertExists()
      onNodeWithText("Read-only note", useUnmergedTree = true).assertExists()
      onNodeWithText("Review safety checklist", useUnmergedTree = true).assertExists()
    }

  @Test
  fun sectionAndRepeatableSectionChromeMatchMobileLayout() =
    runDesktopComposeUiTest(width = 520, height = 500) {
      val plainSection = EditorSection("sec_plot", "Plot details", repeatable = false)
      val repeatSection = EditorSection("sec_trees", "Individual trees", repeatable = true)
      val q1 =
        EditorQuestion(
          "q1",
          "slope",
          EditorQuestionType.TEXT,
          "Slope class",
          sectionId = plainSection.id,
        )
      val q2 =
        EditorQuestion(
          "q2",
          "dbh",
          EditorQuestionType.NUMBER,
          "Diameter at breast height",
          sectionId = repeatSection.id,
        )
      val form =
        EditorForm(
          formId = "f1",
          title = "Forest Audit",
          questions = listOf(q1, q2),
          sections = listOf(plainSection, repeatSection),
        )

      setContent {
        AppTheme {
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ScreenPreviewCard(0, q1, form, emptyList(), false, false, false, {})
            ScreenPreviewCard(1, q2, form, emptyList(), false, false, false, {})
          }
        }
      }

      onNodeWithText("Plot details", useUnmergedTree = true).assertExists()
      onNodeWithText("Individual trees", useUnmergedTree = true).assertExists()
      onNodeWithText("#1", useUnmergedTree = true).assertExists()
    }

  @Test
  fun allQuestionTypesRenderCleanlyInLightAndDarkThemes() {
    val exportDir = System.getenv("MINI_SCREEN_CONTACT_SHEET_DIR")?.let(::File)
    exportDir?.mkdirs()
    val form = contactSheetForm()
    val datasets = listOf(sampleDataset())

    for (dark in listOf(false, true)) {
      runDesktopComposeUiTest(width = 1220, height = 1420) {
        setContent { ContactSheetContent(form = form, datasets = datasets, darkTheme = dark) }
        waitForIdle()
        onAllNodesWithText("Take photo", useUnmergedTree = true).assertCountEquals(2)
        onNodeWithText("Capture location", useUnmergedTree = true).assertExists()
        onNodeWithText("Review", useUnmergedTree = true).assertExists()
        if (exportDir != null) {
          val suffix = if (dark) "dark" else "light"
          val image = onRoot().captureToImage().toAwtImage()
          ImageIO.write(image, "png", File(exportDir, "mini_screens_all_types_$suffix.png"))
        }
      }
    }
  }

  @Composable
  private fun ContactSheetContent(
    form: EditorForm,
    datasets: List<EditorDataset>,
    darkTheme: Boolean,
  ) {
    AppTheme(darkTheme = darkTheme) {
      Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          form.questions.chunked(5).forEachIndexed { rowIdx, rowQuestions ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              rowQuestions.forEachIndexed { colIdx, question ->
                val index = rowIdx * 5 + colIdx
                ScreenPreviewCard(
                  index = index,
                  question = question,
                  form = form,
                  datasets = datasets,
                  isSelected = index == 0,
                  hasIssues = false,
                  isDragged = false,
                  onClick = {},
                )
              }
            }
          }
        }
      }
    }
  }

  private fun contactSheetForm(): EditorForm {
    val plainSection = EditorSection("sec_site", "Site overview", repeatable = false)
    val repeatSection = EditorSection("sec_trees", "Shade trees", repeatable = true)
    return EditorForm(
      formId = "all_types",
      title = "Shade Tree Monitoring Audit",
      sections = listOf(plainSection, repeatSection),
      questions =
        basicAndChoiceContactSheetQuestions(plainSection.id, repeatSection.id) +
          geoAndMediaContactSheetQuestions(),
    )
  }

  private fun basicAndChoiceContactSheetQuestions(
    plainSectionId: String,
    repeatSectionId: String,
  ): List<EditorQuestion> =
    listOf(
      EditorQuestion(
        "q1",
        "farmer",
        EditorQuestionType.TEXT,
        "Farmer full name",
        hint = "Enter the registered plot owner",
        required = true,
        sectionId = plainSectionId,
      ),
      EditorQuestion(
        "q2",
        "notes",
        EditorQuestionType.LONG_TEXT,
        "Field observations",
        hint = "Describe canopy gaps or pruning",
      ),
      EditorQuestion(
        "q3",
        "dbh",
        EditorQuestionType.NUMBER,
        "Average DBH (cm)",
        decimalPlaces = 1,
        sectionId = repeatSectionId,
      ),
      EditorQuestion("q4", "date", EditorQuestionType.DATE, "Visit date", required = true),
      EditorQuestion(
        "q5",
        "health",
        EditorQuestionType.SELECT_ONE,
        "Canopy condition",
        choices =
          listOf(
            EditorChoice("good", "Healthy", colorHex = "#2E7D32"),
            EditorChoice("fair", "Moderate", colorHex = "#F9A825"),
            EditorChoice("poor", "Stressed", colorHex = "#C62828"),
            EditorChoice("dead", "Dead"),
          ),
      ),
      EditorQuestion(
        "q6",
        "species",
        EditorQuestionType.SELECT_MULTIPLE,
        "Observed shade species",
        choiceSource = ChoiceSource.DATA_TABLE,
        choiceDatasetId = "tree_species",
        allowAddEntity = true,
      ),
    )

  private fun geoAndMediaContactSheetQuestions(): List<EditorQuestion> =
    listOf(
      EditorQuestion(
        "q7",
        "point",
        EditorQuestionType.LOCATION,
        "Observation Point Location",
        hint = "Pan map crosshair to adjust position, or capture via GPS.",
        required = true,
        capture = GeometryCapture.GPS_OR_MAP,
      ),
      EditorQuestion(
        "q8",
        "line",
        EditorQuestionType.LINE,
        "Riparian buffer line",
        capture = GeometryCapture.GPS_ONLY,
      ),
      EditorQuestion(
        "q9",
        "poly",
        EditorQuestionType.POLYGON,
        "Farm parcel boundary",
        capture = GeometryCapture.GPS_OR_MAP,
      ),
      EditorQuestion(
        "q10",
        "photo_cap",
        EditorQuestionType.PHOTO,
        "Canopy photo (camera only)",
        mediaSource = MediaSource.CAPTURE_ONLY,
      ),
      EditorQuestion(
        "q11",
        "photo_up",
        EditorQuestionType.PHOTO,
        "Reference photo",
        mediaSource = MediaSource.CAPTURE_OR_UPLOAD,
      ),
      EditorQuestion(
        "q12",
        "video",
        EditorQuestionType.VIDEO,
        "Site walkthrough video",
        mediaSource = MediaSource.CAPTURE_OR_UPLOAD,
      ),
      EditorQuestion(
        "q13",
        "audio",
        EditorQuestionType.AUDIO,
        "Farmer interview audio",
        mediaSource = MediaSource.CAPTURE_ONLY,
      ),
      EditorQuestion(
        "q14",
        "note",
        EditorQuestionType.NOTE,
        "Confirm consent before finishing",
      ),
    )
}
