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
package org.openforis.collectone.web.ui.surveyeditor

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.ImagerySource
import org.openforis.collectone.app.domain.model.ImagerySourceType
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.app.domain.model.editor.SurveyDetails
import org.openforis.collectone.core.forms.ui.AppTheme
import org.openforis.collectone.web.ui.surveyeditor.details.SurveyImageryOptionList

/** UI tests for the per-survey imagery selector shared by Survey details and the wizard. */
@OptIn(ExperimentalTestApi::class)
class SurveyImagerySectionTest {

  private val globalSource =
    ImagerySource(
      id = "img-global",
      name = "OpenTopoMap Contours",
      urlTemplate = "https://tile.opentopomap.org/{z}/{x}/{y}.png",
      type = ImagerySourceType.XYZ_TILES,
      allowOfflineDownload = true,
    )

  private val orgSource =
    ImagerySource(
      id = "img-org",
      name = "Kenya Forest Hillshade",
      urlTemplate = "https://example.org/{z}/{x}/{y}.png",
      type = ImagerySourceType.XYZ_TILES,
      allowOfflineDownload = false,
    )

  @Test
  fun imageryOptionList_reflectsSelectionAndCallsOnToggle() = runComposeUiTest {
    val toggled = mutableListOf<String>()
    setContent {
      AppTheme {
        SurveyImageryOptionList(
          allUsersImagerySources = listOf(globalSource),
          organizationImagerySources = listOf(orgSource),
          organizationName = "Kenya Forest Service",
          selectedSourceIds = listOf(globalSource.id),
          onToggle = { toggled += it },
        )
      }
    }

    onNodeWithText("OpenTopoMap Contours", useUnmergedTree = false).assertIsOn()
    onNodeWithText("Kenya Forest Hillshade", useUnmergedTree = false).assertIsOff()

    onNodeWithText("Kenya Forest Hillshade").performClick()
    waitForIdle()

    assertEquals(listOf("img-org"), toggled)
  }

  @Test
  fun imageryOptionList_spacesItemsApart() = runComposeUiTest {
    setContent {
      AppTheme {
        SurveyImageryOptionList(
          allUsersImagerySources = listOf(globalSource),
          organizationImagerySources = listOf(orgSource),
          organizationName = "Kenya Forest Service",
          selectedSourceIds = emptyList(),
          onToggle = {},
        )
      }
    }

    val first = onNodeWithText("OpenTopoMap Contours").getUnclippedBoundsInRoot()
    val second = onNodeWithText("Kenya Forest Hillshade").getUnclippedBoundsInRoot()
    val gap = second.top - first.bottom
    assertTrue(gap >= 12.dp, "expected >= 12.dp gap between items, was $gap")
  }

  @Test
  fun detailsUiState_exposesPlatformAndOrganizationImagerySources() {
    val allUsers =
      Organization(
        id = Organization.ALL_USERS_ID,
        name = "All users",
        isSynthetic = true,
        imagerySources = listOf(globalSource),
      )
    val org =
      Organization(
        id = "org-kfs",
        name = "Kenya Forest Service",
        imagerySources = listOf(orgSource),
      )
    val state =
      SurveyDetailsUiState(
        surveyId = "s1",
        details =
          SurveyDetails(
            surveyId = "s1",
            title = "Coffee",
            description = "",
            organizationId = "org-kfs",
            imagerySourceIds = listOf(orgSource.id),
          ),
        organizations = listOf(allUsers, org),
        lifecycleState = SurveyLifecycleState.PUBLISHED,
      )

    assertEquals(listOf(globalSource), state.allUsersImagerySources)
    assertEquals(listOf(orgSource), state.organizationImagerySources)
  }
}
