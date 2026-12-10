/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.mobile.ui.navigation

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.ui.datacollection.form.ENTITY_REF_MAP_PICKER_TAG
import org.openforis.collectone.app.ui.navigation.MainSurveyViewMode
import org.openforis.collectone.mobile.ui.MobileAppState

/**
 * Layout of a form's map feature selection step (the form was started without a map feature): the
 * map of "Select on map" fills the screen down to the bottom bar, and "Select from list" lists the
 * candidates instead.
 */
@OptIn(ExperimentalTestApi::class)
class EntityRefStepLayoutTest {

  private fun MobileNavigationTestHost.showEntityRefStep(test: ComposeUiTest): MobileAppState {
    val state = show()
    test.runOnIdle { state.viewModels.dataCollection.launchFormFromFab("form-eudr-baseline") }
    test.waitForIdle()
    assertTrue(state.viewModels.dataCollection.uiState.value.isCurrentFormStepEntityRef)
    return state
  }

  @Test
  fun selectOnMap_fillsTheScreenFromEdgeToEdge_downToTheBottomBar() =
    runMobileNavigationTest { test ->
      showEntityRefStep(test)

      val root = test.onRoot().getUnclippedBoundsInRoot()
      val map = test.onNodeWithTag(ENTITY_REF_MAP_PICKER_TAG).getUnclippedBoundsInRoot()
      assertEquals(root.left, map.left)
      assertEquals(root.right, map.right)
      // The map ends where the bottom bar (Cancel) starts: nothing is listed under it.
      val cancel = test.onNodeWithText("Cancel").getUnclippedBoundsInRoot()
      assertTrue(map.bottom <= cancel.top, "map $map, cancel $cancel")
      assertTrue(cancel.top - map.bottom < 24.dp, "map $map, cancel $cancel")
      test.onNodeWithText("Select on map").assertExists()
    }

  @Test
  fun selectFromList_replacesTheMapWithTheCandidates() = runMobileNavigationTest { test ->
    val state = showEntityRefStep(test)
    val dataCollection = state.viewModels.dataCollection

    test.onNodeWithText("Select from list", substring = true).performClick()
    test.waitForIdle()

    assertEquals(
      MainSurveyViewMode.LIST,
      dataCollection.uiState.value.openForm.entityRefSelectorViewMode,
    )
    test.onNodeWithTag(ENTITY_REF_MAP_PICKER_TAG).assertDoesNotExist()
    val candidate = dataCollection.uiState.value.eligibleEntitiesForActiveForm.first()
    test.onNodeWithText(candidate.label, substring = true).assertExists()

    test.onNodeWithText(candidate.label, substring = true).performClick()
    test.waitForIdle()

    assertEquals(candidate.id, dataCollection.uiState.value.activeDataCollectionEntity?.id)
    test.onNodeWithText("Selected:", substring = true).assertDoesNotExist()
    test.onNodeWithText("Next").assertExists()
  }
}
