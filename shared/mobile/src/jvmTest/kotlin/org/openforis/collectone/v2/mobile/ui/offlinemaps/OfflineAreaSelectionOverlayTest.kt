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
package org.openforis.collectone.v2.mobile.ui.offlinemaps

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.openforis.collectone.v2.app.domain.model.DataSize
import org.openforis.collectone.v2.app.domain.model.OfflineAreaEstimate
import org.openforis.collectone.v2.app.domain.model.OfflineAreaVerdict
import org.openforis.collectone.v2.app.domain.model.OfflineImageryType
import org.openforis.collectone.v2.app.domain.model.OfflineRegionMode
import org.openforis.collectone.v2.map.AppMap
import org.openforis.collectone.v2.map.CameraPosition
import org.openforis.collectone.v2.map.LatLng
import org.openforis.collectone.v2.map.LngLatBounds
import org.openforis.collectone.v2.map.MapCameraState
import org.openforis.collectone.v2.map.MapContent

/** Tests that [OfflineAreaSelectionOverlay] reports settled frame bounds even after a gesture. */
@OptIn(ExperimentalTestApi::class)
class OfflineAreaSelectionOverlayTest {

  @Test
  fun reportFrameBounds_reportsSettledBounds_afterPanGesture() = runComposeUiTest {
    val start = CameraPosition(LatLng(-0.4, 36.9), zoom = 12.0)
    val camera = MapCameraState(start)
    val settledBounds = mutableListOf<LngLatBounds>()
    val actions =
      object : OfflineAreaSelectionActions {
        override fun onFrameMoving() = Unit

        override fun onFrameSettled(bounds: LngLatBounds, zoom: Double) {
          settledBounds += bounds
        }

        override fun toggleType(type: OfflineImageryType) = Unit

        override fun save() = Unit

        override fun tryAgain() = Unit

        override fun cancelSave() = Unit
      }

    setContent {
      MaterialTheme {
        Box(modifier = Modifier.size(400.dp, 800.dp)) {
          AppMap(
            content = MapContent(),
            cameraState = camera,
            onEvent = {},
            modifier = Modifier.matchParentSize().testTag("map"),
          )
          OfflineAreaSelectionOverlay(
            uiState = OfflineAreaSelectionUiState(isActive = true),
            actions = actions,
            camera = camera,
            onClose = {},
            topInset = 0.dp,
          )
        }
      }
    }

    waitForIdle()
    assertTrue(settledBounds.isNotEmpty(), "Expected initial onFrameSettled call")
    val initialBounds = settledBounds.last()
    val countBeforePan = settledBounds.size

    onNodeWithTag("map").performTouchInput { swipeLeft() }
    waitForIdle()

    assertTrue(camera.isMovingByGesture, "Expected gesture to mark camera.isMovingByGesture")
    assertNotEquals(start.center, camera.position.center, "Expected pan gesture to move camera")
    assertTrue(
      settledBounds.size > countBeforePan,
      "Expected onFrameSettled to fire again after pan gesture",
    )
    assertNotEquals(initialBounds, settledBounds.last())
    assertEquals(12.0, camera.position.zoom)
  }

  @Test
  fun reportFrameBounds_doesNotRefire_whenCardHeightGrowsWithSimulatedNotice() = runComposeUiTest {
    val start = CameraPosition(LatLng(-0.4, 36.9), zoom = 12.0)
    val camera = MapCameraState(start)
    var settledCount = 0
    var uiState by
      mutableStateOf(
        OfflineAreaSelectionUiState(
          isActive = true,
          regionMode = OfflineRegionMode.SIMULATED,
        )
      )
    val actions =
      object : OfflineAreaSelectionActions {
        override fun onFrameMoving() = Unit

        override fun onFrameSettled(bounds: LngLatBounds, zoom: Double) {
          settledCount++
        }

        override fun toggleType(type: OfflineImageryType) = Unit

        override fun save() = Unit

        override fun tryAgain() = Unit

        override fun cancelSave() = Unit
      }

    setContent {
      MaterialTheme {
        Box(modifier = Modifier.size(400.dp, 800.dp)) {
          AppMap(
            content = MapContent(),
            cameraState = camera,
            onEvent = {},
            modifier = Modifier.matchParentSize(),
          )
          OfflineAreaSelectionOverlay(
            uiState = uiState,
            actions = actions,
            camera = camera,
            onClose = {},
            topInset = 0.dp,
          )
        }
      }
    }

    waitForIdle()
    val countBeforeEstimate = settledCount
    assertTrue(countBeforeEstimate > 0, "Expected initial onFrameSettled call")

    // SimulatedNotice appears when verdict becomes Ready, growing the card height.
    // ReportFrameBounds must not re-fire and trigger an estimate/card-height oscillation loop.
    uiState =
      uiState.copy(
        estimate =
          OfflineAreaEstimate(
            areaKm2 = 1.0,
            types = OfflineImageryType.entries.toSet(),
            verdict = OfflineAreaVerdict.Ready,
            sizes = mapOf(OfflineImageryType.SATELLITE to DataSize(1024)),
          )
      )
    waitForIdle()

    assertEquals(countBeforeEstimate, settledCount)
  }
}
