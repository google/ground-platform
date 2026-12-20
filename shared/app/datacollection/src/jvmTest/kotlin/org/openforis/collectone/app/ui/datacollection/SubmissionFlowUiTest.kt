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
package org.openforis.collectone.app.ui.datacollection

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.FormSubmissionsGroup
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.SubmissionFieldEntry
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.app.domain.model.SubmissionViewer
import org.openforis.collectone.app.domain.model.SyncStatus
import org.openforis.collectone.app.ui.datacollection.entity.DETAILS_TABLE_TAG
import org.openforis.collectone.app.ui.datacollection.entity.EntityPropertiesPane
import org.openforis.collectone.app.ui.datacollection.entity.EntitySubmissionsPane
import org.openforis.collectone.app.ui.datacollection.entity.FIELD_SYNC_STATUS_ICON_TAG
import org.openforis.collectone.app.ui.datacollection.form.SubmissionSuccessScreen
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.EntityDeclaration
import org.openforis.collectone.proto.forms.EntityPropertyMapping
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.LabelDef
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.forms.ViewComponent
import org.openforis.collectone.proto.forms.ViewDef
import org.openforis.collectone.ui.AppTheme

/** The success screen after a submission, and the upload status icons on the saved feature. */
@OptIn(ExperimentalTestApi::class)
class SubmissionFlowUiTest {

  private val noOpEntityActions =
    object : EntityDetailsActions {
      override fun selectEntity(entityId: String?) = Unit

      override fun showDatasetInTable(datasetId: String) = Unit

      override fun toggleNavigationToEntity(entityId: String) = Unit

      override fun openUploadsForEntity(entityId: String) = Unit

      override fun showEntityProperties() = Unit

      override fun showEntitySubmissions() = Unit

      override fun selectSubmissionDetail(submissionId: String?) = Unit

      override fun launchFormForEntity(entityId: String, formId: String) = Unit

      override fun cycleSubmissionSyncStatus(submissionId: String) = Unit

      override fun openEntityQrCode(entityId: String) = Unit

      override fun shareEntityPdf(entityId: String) = Unit

      override fun shareSubmissionPdf(submissionId: String) = Unit

      override fun viewSubmissionPdf(submissionId: String) = Unit
    }

  /** A feature whose `crop` was written by a submission still waiting to upload. */
  private val entity =
    GeospatialEntityItem(
      id = "plot-1",
      label = "Plot 1",
      datasetId = "sample_plots",
      datasetName = "Sample Plots",
      layerId = "sample_plots",
      geoId = "",
      geometry = null,
      areaHectares = 0.0,
      perimeterMeters = 0,
      colorArgb = 0xFF2E7D32L,
      properties = mapOf("crop" to "Coffee", "owner" to "Imported owner"),
      submissions =
        listOf(
          SubmissionPreviewItem(
            id = "sub-1",
            entityId = "plot-1",
            formId = "form-1",
            formTitle = "Plot visit",
            formVersion = "1",
            collectorName = "Dr. Amina Osei",
            collectorEmail = "amina@example.org",
            fields =
              listOf(
                SubmissionFieldEntry(
                  questionName = "crop",
                  questionLabel = "Crop",
                  answerValue = "Coffee",
                )
              ),
            syncStatus = SyncStatus.UPLOADING,
          )
        ),
    )

  private val details =
    EntityDetailsUiState(
      entity = entity,
      viewer = SubmissionViewer(email = "amina@example.org", isOrganizer = true),
    )

  @Test
  fun successScreen_confirmsTheDataWasSaved_andContinues() = runComposeUiTest {
    var continued = 0
    setContent { AppTheme { SubmissionSuccessScreen(onContinue = { continued++ }) } }

    onNodeWithText("Data collection complete").assertExists()
    onNodeWithText("saved on your device", substring = true).assertExists()
    onNodeWithText("Continue").performClick()

    assertEquals(1, continued)
  }

  @Test
  fun mobileProperties_showTheUploadStatusOfFieldsASubmissionWrote() = runComposeUiTest {
    setContent {
      AppTheme {
        EntityPropertiesPane(uiState = details, actions = noOpEntityActions, isWeb = false)
      }
    }

    // Only `crop` was written by a submission; `owner` is an imported value.
    onNodeWithContentDescription("Uploading", useUnmergedTree = true).assertExists()
    assertEquals(
      1,
      onAllNodesWithTag(FIELD_SYNC_STATUS_ICON_TAG, useUnmergedTree = true)
        .fetchSemanticsNodes()
        .size,
    )
  }

  @Test
  fun properties_showBasicInfoThenSurveyDataThenOtherPropertiesTable() = runComposeUiTest {
    setContent {
      AppTheme {
        EntityPropertiesPane(uiState = details, actions = noOpEntityActions, isWeb = false)
      }
    }

    fun top(text: String) = onNodeWithText(text).getUnclippedBoundsInRoot().top
    val table = onNodeWithTag(DETAILS_TABLE_TAG).getUnclippedBoundsInRoot()

    // `crop` was written by a submission; `owner` is an imported value.
    assertTrue(top("Basic info") < top("Survey data"), "Basic info precedes Survey data")
    assertTrue(top("Survey data") < top("crop"), "crop is under Survey data")
    assertTrue(top("crop") < top("Other properties"), "Other properties follows Survey data")
    assertTrue(top("Other properties") < table.top, "the table sits under Other properties")
    assertTrue(top("owner") >= table.top && top("owner") < table.bottom, "owner is in the table")
  }

  @Test
  fun otherProperties_collapsesLongListAndExpandsOnClick() = runComposeUiTest {
    val manyStatic = (1..10).associate { i -> "attr_$i" to "val_$i" }
    val state =
      details.copy(entity = entity.copy(properties = manyStatic, submissions = emptyList()))

    setContent {
      AppTheme {
        EntityPropertiesPane(uiState = state, actions = noOpEntityActions, isWeb = false)
      }
    }

    onNodeWithText("attr_1").assertExists()
    onNodeWithText("attr_8").assertExists()
    onNodeWithText("attr_9").assertDoesNotExist()
    onNodeWithText("Show all (10)").assertExists().performClick()

    onNodeWithText("attr_9").assertExists()
    onNodeWithText("attr_10").assertExists()
    onNodeWithText("Show less").assertExists()
  }

  @Test
  fun webProperties_showNoFieldUploadStatus() = runComposeUiTest {
    setContent {
      AppTheme {
        EntityPropertiesPane(uiState = details, actions = noOpEntityActions, isWeb = true)
      }
    }

    assertEquals(
      0,
      onAllNodesWithTag(FIELD_SYNC_STATUS_ICON_TAG, useUnmergedTree = true)
        .fetchSemanticsNodes()
        .size,
    )
  }

  private fun submissionGroups(): List<FormSubmissionsGroup> =
    listOf(
      FormSubmissionsGroup(
        form =
          FormPreviewItem(
            id = "form-1",
            title = "Plot visit",
            description = "",
            version = "1",
            targetDatasetId = "sample_plots",
            targetDatasetName = "Sample Plots",
            questionCount = 1,
            collectDataButtonLabel = "Record visit",
          ),
        submissions = entity.submissions,
      )
    )

  @Test
  fun webSubmissions_showOverflowMenuInExpandableCardHeader_andDownloadPdfWithoutToggling() =
    runComposeUiTest {
      var viewedPdfId: String? = null
      var toggledSubmissionId: String? = null
      val actions =
        object : EntityDetailsActions by noOpEntityActions {
          override fun selectSubmissionDetail(submissionId: String?) {
            toggledSubmissionId = submissionId
          }

          override fun viewSubmissionPdf(submissionId: String) {
            viewedPdfId = submissionId
          }
        }
      val submission = entity.submissions.first()
      val state =
        details.copy(
          submissionGroups = submissionGroups(),
          openSubmission =
            SubmissionDetailsUiState(submission = submission, viewer = details.viewer),
        )

      setContent {
        AppTheme { EntitySubmissionsPane(uiState = state, actions = actions, isWeb = true) }
      }

      assertEquals(
        1,
        onAllNodesWithContentDescription("More submission actions").fetchSemanticsNodes().size,
      )
      val menuBounds =
        onNodeWithContentDescription("More submission actions").getUnclippedBoundsInRoot()
      val expandBounds =
        onNodeWithContentDescription("Submission details").getUnclippedBoundsInRoot()
      val answerBounds = onNodeWithText("Coffee", useUnmergedTree = true).getUnclippedBoundsInRoot()

      assertEquals(
        expandBounds.top,
        menuBounds.top,
        "Overflow menu shares the header row with the expand button",
      )
      assertTrue(
        menuBounds.right <= expandBounds.left,
        "Overflow menu sits to the left of the expand button ($menuBounds vs $expandBounds)",
      )
      assertTrue(
        menuBounds.bottom < answerBounds.top,
        "Overflow menu stays in the header above the expanded answers ($menuBounds vs $answerBounds)",
      )

      onNodeWithContentDescription("More submission actions").performClick()
      onNodeWithText("Download PDF").performClick()

      assertEquals("sub-1", viewedPdfId)
      assertNull(toggledSubmissionId)
    }

  @Test
  fun mobileSubmissions_omitOverflowMenuFromHeader_andShowViewPdfChipWhenExpanded() =
    runComposeUiTest {
      val submission = entity.submissions.first()
      val state =
        details.copy(
          submissionGroups = submissionGroups(),
          openSubmission =
            SubmissionDetailsUiState(submission = submission, viewer = details.viewer),
        )

      setContent {
        AppTheme {
          EntitySubmissionsPane(uiState = state, actions = noOpEntityActions, isWeb = false)
        }
      }

      onNodeWithContentDescription("More submission actions").assertDoesNotExist()
      onNodeWithText("View PDF").assertExists()
    }

  @Test
  fun mobileProperties_showsStatusFieldAboveLayer_belowActions() = runComposeUiTest {
    val statusDetails = detailsWithStatusAndLauncher()
    setContent {
      AppTheme {
        EntityPropertiesPane(uiState = statusDetails, actions = noOpEntityActions, isWeb = false)
      }
    }

    val launcherBounds = onNodeWithText("Collect plot data").getUnclippedBoundsInRoot()
    val statusLabelBounds = onNodeWithText("Status").getUnclippedBoundsInRoot()
    val symbolBounds = onNodeWithText("✓").getUnclippedBoundsInRoot()
    val statusValueBounds = onNodeWithText("Completed").getUnclippedBoundsInRoot()
    val layerLabelBounds = onNodeWithText("Layer").getUnclippedBoundsInRoot()

    assertTrue(
      launcherBounds.bottom <= statusLabelBounds.top,
      "Status sits below the action button ($launcherBounds vs $statusLabelBounds)",
    )
    assertTrue(
      statusLabelBounds.bottom <= statusValueBounds.top,
      "Status value sits under the Status label ($statusLabelBounds vs $statusValueBounds)",
    )
    assertTrue(
      symbolBounds.right <= statusValueBounds.left,
      "Status icon sits to the left of the status label ($symbolBounds vs $statusValueBounds)",
    )
    assertTrue(
      statusValueBounds.bottom <= layerLabelBounds.top,
      "Status sits above Layer ($statusValueBounds vs $layerLabelBounds)",
    )
  }

  @Test
  fun webProperties_showsStatusFieldAboveLayer_belowLaunchers() = runComposeUiTest {
    val statusDetails = detailsWithStatusAndLauncher()
    setContent {
      AppTheme {
        EntityPropertiesPane(uiState = statusDetails, actions = noOpEntityActions, isWeb = true)
      }
    }

    val launcherBounds = onNodeWithText("Collect plot data").getUnclippedBoundsInRoot()
    val statusLabelBounds = onNodeWithText("Status").getUnclippedBoundsInRoot()
    val symbolBounds = onNodeWithText("✓").getUnclippedBoundsInRoot()
    val statusValueBounds = onNodeWithText("Completed").getUnclippedBoundsInRoot()
    val layerLabelBounds = onNodeWithText("Layer").getUnclippedBoundsInRoot()

    assertTrue(
      launcherBounds.bottom <= statusLabelBounds.top,
      "Status sits below the launcher button ($launcherBounds vs $statusLabelBounds)",
    )
    assertTrue(
      statusLabelBounds.bottom <= statusValueBounds.top,
      "Status value sits under the Status label ($statusLabelBounds vs $statusValueBounds)",
    )
    assertTrue(
      symbolBounds.right <= statusValueBounds.left,
      "Status icon sits to the left of the status label ($symbolBounds vs $statusValueBounds)",
    )
    assertTrue(
      statusValueBounds.bottom <= layerLabelBounds.top,
      "Status sits above Layer ($statusValueBounds vs $layerLabelBounds)",
    )
  }

  @Test
  fun properties_omitStatusFieldWhenEntityHasNoWorkflowStatus() = runComposeUiTest {
    setContent {
      AppTheme {
        EntityPropertiesPane(uiState = details, actions = noOpEntityActions, isWeb = false)
      }
    }

    onNodeWithText("Status").assertDoesNotExist()
  }

  private fun detailsWithStatusAndLauncher(): EntityDetailsUiState =
    details.copy(
      entity =
        entity.copy(
          properties =
            entity.properties +
              mapOf("status" to "Completed", "marker-symbol" to "✓", "marker-color" to "#1E8E3E")
        ),
      formLaunchers =
        listOf(
          FormLauncher(
            form =
              FormPreviewItem(
                id = "form-1",
                title = "Plot visit",
                description = "",
                version = "1",
                targetDatasetId = "sample_plots",
                targetDatasetName = "Sample Plots",
                questionCount = 1,
                collectDataButtonLabel = "Collect plot data",
              ),
            isEnabled = true,
          )
        ),
    )

  @Test
  fun properties_excludeFormMappedFieldsAndShowThemUnderSurveyData() = runComposeUiTest {
    val formDef =
      FormDef(
        model =
          ModelDef(
            entities =
              listOf(
                EntityDeclaration(
                  dataset = "sample_plots",
                  property_mappings =
                    listOf(
                      EntityPropertyMapping(
                        entity_property = "crop_prop",
                        source_field_path = "/data/crop_q",
                      )
                    ),
                )
              )
          ),
        view =
          ViewDef(
            components =
              listOf(
                ViewComponent(
                  control =
                    ControlDef(
                      field_ref = "/data/crop_q",
                      type = ControlType.CONTROL_TYPE_INPUT,
                      label = LabelDef(text = "Primary Crop"),
                    )
                )
              )
          ),
      )
    val state =
      details.copy(
        entity =
          entity.copy(
            properties = mapOf("owner_col" to "Imported owner", "crop_prop" to "Coffee"),
            submissions = emptyList(),
          ),
        formDefs = listOf(formDef),
      )

    setContent {
      AppTheme {
        EntityPropertiesPane(uiState = state, actions = noOpEntityActions, isWeb = false)
      }
    }

    fun top(text: String) = onNodeWithText(text).getUnclippedBoundsInRoot().top
    val table = onNodeWithTag(DETAILS_TABLE_TAG).getUnclippedBoundsInRoot()

    assertTrue(top("Basic info") < top("Survey data"))
    assertTrue(top("Survey data") < top("Primary Crop"))
    assertTrue(top("Primary Crop") < top("Other properties"))
    assertTrue(top("Other properties") < table.top)
    assertTrue(top("owner_col") >= table.top && top("owner_col") < table.bottom)
  }
}
