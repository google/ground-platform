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
package org.openforis.collectone.app.ui.map

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.ui.AppTheme

/** The compact imagery list of the basemap selectors and the create-survey wizard. */
@OptIn(ExperimentalTestApi::class)
class ImageryOptionListUiTest {

  @Test
  fun tappingARow_togglesItsOption_andDisabledRowsStayPut() = runComposeUiTest {
    var enabledKeys by mutableStateOf(setOf("planet"))
    setContent {
      AppTheme {
        ImageryOptionList(
          options =
            listOf(
              option("planet", "Planet NICFI", isChecked = "planet" in enabledKeys),
              option("sentinel", "Sentinel-2", isChecked = "sentinel" in enabledKeys),
              option("saved", "Saved satellite", isChecked = false, enabled = false),
            ),
          onToggle = { key ->
            enabledKeys = if (key in enabledKeys) enabledKeys - key else enabledKeys + key
          },
        )
      }
    }

    onNodeWithText("Planet NICFI").assertIsOn()
    onNodeWithText("Sentinel-2").assertIsOff().performClick()
    waitForIdle()
    assertEquals(setOf("planet", "sentinel"), enabledKeys)
    onNodeWithText("Sentinel-2").assertIsOn()

    onNodeWithText("Planet NICFI").performClick()
    waitForIdle()
    assertEquals(setOf("sentinel"), enabledKeys)

    onNodeWithText("Saved satellite").assertIsNotEnabled().performClick()
    waitForIdle()
    assertEquals(setOf("sentinel"), enabledKeys)
  }

  @Test
  fun rows_areDense_andStackWithoutGaps() = runComposeUiTest {
    setContent {
      AppTheme {
        ImageryOptionList(
          options =
            listOf(
              option("planet", "Planet NICFI", isChecked = true),
              option("sentinel", "Sentinel-2", isChecked = false),
            ),
          onToggle = {},
        )
      }
    }

    val first = onNodeWithText("Planet NICFI").getUnclippedBoundsInRoot()
    val second = onNodeWithText("Sentinel-2").getUnclippedBoundsInRoot()
    assertTrue(first.bottom - first.top <= 48.dp, "row height ${first.bottom - first.top}")
    // Only the divider separates two rows: they share one container instead of a card each.
    assertTrue(second.top - first.bottom <= 1.dp, "gap between rows ${second.top - first.bottom}")
  }

  @Test
  fun rowWithBadge_staysDense() = runComposeUiTest {
    setContent {
      AppTheme {
        ImageryOptionList(
          options =
            listOf(option("planet", "Planet NICFI", isChecked = true).copy(badge = "All users")),
          onToggle = {},
        )
      }
    }

    val row = onNodeWithText("Planet NICFI").getUnclippedBoundsInRoot()
    val height = row.bottom - row.top
    // The badge is taller than the title, but must not make the row much taller than a plain one.
    assertTrue(height >= 48.dp && height <= 50.dp, "row height $height")
  }

  private fun option(key: String, title: String, isChecked: Boolean, enabled: Boolean = true) =
    ImageryOption(
      key = key,
      title = title,
      supportingText = "XYZ tiles",
      isChecked = isChecked,
      enabled = enabled,
    )
}
