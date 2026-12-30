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

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.ui.geo.GeoMapStaticPreview

/** Capturing, panning, zooming, and undoing on the built-in geopoint / geotrace / geoshape maps. */
@OptIn(ExperimentalTestApi::class)
class GeoQuestionUiTest {

  private fun geoForm(type: String, appearance: String = "", attributes: String = "") =
    formController(
      title = "Plot Survey",
      model =
        """
        <instance><data id="plots" version="1"><plot/></data></instance>
        <bind nodeset="/data/plot" type="$type"/>
        """,
      body =
        """<input ref="/data/plot" appearance="$appearance" $attributes><label>Plot</label></input>""",
    )

  private fun ComposeUiTest.showQuestion(controller: FormRunnerViewModel) = setContent {
    val uiState by controller.uiState.collectAsState()
    val control = (uiState.currentStep as FormWizardStep.QuestionStep).control
    AppTheme {
      CompositionLocalProvider(LocalGeoLocationSource provides FixedGeoLocationSource(PARIS_FIX)) {
        ControlWidget(control, controller)
      }
    }
  }

  private fun FormRunnerViewModel.point(): GeoPoint? =
    currentQuestion().fieldState.value?.scalar_value?.geopoint_value

  private fun FormRunnerViewModel.shapeVertexCount(): Int =
    currentQuestion().fieldState.value?.scalar_value?.geoshape_value?.points?.size ?: 0

  private fun FormRunnerViewModel.traceVertexCount(): Int =
    currentQuestion().fieldState.value?.scalar_value?.geotrace_value?.points?.size ?: 0

  private val parisPoint =
    GeoPoint(latitude = 48.858370, longitude = 2.294481, accuracy_meters = 4.0)

  @Test
  fun geopoint_captureLocation_recordsTheFix() = runComposeUiTest {
    val controller = geoForm("geopoint")
    showQuestion(controller)

    onNodeWithText("Capture location").performClick()

    assertEquals(parisPoint, controller.point())
  }

  @Test
  fun geopoint_captureIsDisabledOnceAPointIsCaptured_untilItIsUndone() = runComposeUiTest {
    val controller = geoForm("geopoint")
    showQuestion(controller)
    onNodeWithText("Capture location").assertIsEnabled()

    onNodeWithText("Capture location").performClick()
    onNodeWithText("Capture location").assertIsNotEnabled()

    onNodeWithContentDescription("Undo").performClick()
    onNodeWithText("Capture location").assertIsEnabled()
  }

  @Test
  fun pannableGeopoint_addPointIsDisabledOnceAPointIsAdded() = runComposeUiTest {
    val controller = geoForm("geopoint", appearance = "placement-map")
    showQuestion(controller)
    onRoot().performTouchInput {
      swipe(start = Offset(centerX, 120f), end = Offset(centerX - 120f, 120f))
    }

    onNodeWithText("Add point").performClick()
    val added = controller.point()

    onNodeWithText("Add point").assertIsNotEnabled()
    onRoot().performTouchInput {
      swipe(start = Offset(centerX, 120f), end = Offset(centerX - 60f, 120f))
    }
    onNodeWithText("Add point").assertIsNotEnabled()
    assertEquals(added, controller.point())
  }

  @Test
  fun lockedGeopoint_showsTheRequiredAccuracy() = runComposeUiTest {
    showQuestion(geoForm("geopoint", attributes = """accuracyThreshold="2.0""""))

    onNodeWithText("Required ≤ 2.0 m").assertExists()
    onNodeWithText("Capture location").assertIsNotEnabled()
  }

  @Test
  fun lockedGeopoint_enablesCaptureOnlyWhenAccuracyMet_andRejectsDegradedFix() = runComposeUiTest {
    val controller = geoForm("geopoint", attributes = """accuracyThreshold="5.0"""")
    val liveSource =
      object : GeoLocationSource {
        val fix =
          kotlinx.coroutines.flow.MutableStateFlow<GeoLocationFix?>(
            PARIS_FIX.copy(accuracyMeters = 12.0)
          )
        override val currentFix: kotlinx.coroutines.flow.StateFlow<GeoLocationFix?> = fix
      }
    setContent {
      val uiState by controller.uiState.collectAsState()
      val control = (uiState.currentStep as FormWizardStep.QuestionStep).control
      AppTheme {
        CompositionLocalProvider(LocalGeoLocationSource provides liveSource) {
          ControlWidget(control, controller)
        }
      }
    }

    // 12.0 m > 5.0 m threshold: button is disabled.
    onNodeWithText("Capture location").assertIsNotEnabled()

    // Improve accuracy to 3.0 m <= 5.0 m: button becomes enabled.
    liveSource.fix.value = PARIS_FIX.copy(accuracyMeters = 3.0)
    waitForIdle()
    onNodeWithText("Capture location").assertIsEnabled()

    // Degrade accuracy right before click without recomposing: click rejects the degraded value.
    liveSource.fix.value = PARIS_FIX.copy(accuracyMeters = 9.0)
    onNodeWithText("Capture location").performClick()
    assertNull(controller.point())
  }

  @Test
  fun pannableGeopoint_hasNoRequiredAccuracy() = runComposeUiTest {
    showQuestion(
      geoForm(
        "geopoint",
        appearance = "placement-map",
        attributes = """accuracyThreshold="2.0"""",
      )
    )

    onNodeWithText("Required ≤ 2.0 m").assertDoesNotExist()
  }

  @Test
  fun geopoint_undo_clearsTheCapturedPoint() = runComposeUiTest {
    val controller = geoForm("geopoint")
    showQuestion(controller)
    onNodeWithText("Capture location").performClick()

    onNodeWithContentDescription("Undo").performClick()

    assertNull(controller.point())
  }

  @Test
  fun geopoint_redo_restoresTheUndonePoint() = runComposeUiTest {
    val controller = geoForm("geopoint")
    showQuestion(controller)
    onNodeWithText("Capture location").performClick()
    onNodeWithContentDescription("Undo").performClick()

    onNodeWithContentDescription("Redo").performClick()

    assertEquals(parisPoint, controller.point())
  }

  @Test
  fun geopoint_redo_isDisabledUntilSomethingIsUndone() = runComposeUiTest {
    val controller = geoForm("geopoint")
    showQuestion(controller)
    onNodeWithText("Capture location").performClick()

    onNodeWithContentDescription("Redo").assertIsNotEnabled()
  }

  @Test
  fun geopoint_zoomIn_updatesTheZoomReadout() = runComposeUiTest {
    val controller = geoForm("geopoint")
    showQuestion(controller)
    onNodeWithText("GPS • ±4.0 m").assertExists()

    onNodeWithContentDescription("Zoom in").performClick()

    onNodeWithText("GPS • ±4.0 m").assertExists()
  }

  @Test
  fun geopoint_zoomAndUndoHistory_surviveLeavingTheQuestion() = runComposeUiTest {
    val controller = geoForm("geopoint")
    var showQuestion by mutableStateOf(true)
    setContent {
      AppTheme {
        CompositionLocalProvider(
          LocalGeoLocationSource provides FixedGeoLocationSource(PARIS_FIX)
        ) {
          if (showQuestion) ControlWidget(controller.currentQuestion(), controller)
        }
      }
    }
    onNodeWithContentDescription("Zoom in").performClick()
    onNodeWithText("Capture location").performClick()
    onNodeWithContentDescription("Undo").performClick()

    showQuestion = false
    waitForIdle()
    showQuestion = true

    onNodeWithText("GPS • ±4.0 m").assertExists()
    onNodeWithContentDescription("Redo").assertIsEnabled()
  }

  @Test
  fun pannableGeopoint_dragging_capturesTheCrosshairInsteadOfTheFix() = runComposeUiTest {
    val controller = geoForm("geopoint", appearance = "placement-map")
    showQuestion(controller)

    onRoot().performTouchInput {
      swipe(start = Offset(centerX, 120f), end = Offset(centerX - 120f, 120f))
    }
    onNodeWithText("Panned • Recenter").assertExists()
    onNodeWithText("Add point").performClick()

    assertNotEquals(PARIS_FIX.longitude, controller.point()?.longitude)
  }

  @Test
  fun pannableGeopoint_recenter_returnsToTheFix() = runComposeUiTest {
    val controller = geoForm("geopoint", appearance = "placement-map")
    showQuestion(controller)
    onRoot().performTouchInput {
      swipe(start = Offset(centerX, 120f), end = Offset(centerX - 120f, 120f))
    }

    onNodeWithContentDescription("Recenter on GPS").performClick()
    onNodeWithText("Capture location").performClick()

    assertEquals(parisPoint, controller.point())
  }

  @Test
  fun lockedGeopoint_statusChip_marksTheGpsReadoutAsLocked() = runComposeUiTest {
    showQuestion(geoForm("geopoint"))

    onNodeWithText("GPS • ±4.0 m").assertExists()
    onNodeWithContentDescription("GPS locked").assertExists()
  }

  @Test
  fun pannableGeopoint_statusChip_showsGpsOrPanned_andRecentersWhenTapped() = runComposeUiTest {
    val controller = geoForm("geopoint", appearance = "placement-map")
    showQuestion(controller)
    onNodeWithText("GPS • ±4.0 m").assertExists()
    onNodeWithText("Panned • Recenter").assertDoesNotExist()

    onRoot().performTouchInput {
      swipe(start = Offset(centerX, 120f), end = Offset(centerX - 120f, 120f))
    }
    onNodeWithText("GPS • ±4.0 m").assertDoesNotExist()
    onNodeWithText("Panned • Recenter").performClick()

    onNodeWithText("Panned • Recenter").assertDoesNotExist()
    onNodeWithText("GPS • ±4.0 m").assertExists()
    onNodeWithText("Capture location").performClick()
    assertEquals(parisPoint, controller.point())
  }

  @Test
  fun pannableGeoshape_addPoint_appendsAVertexEachTime() = runComposeUiTest {
    val controller = geoForm("geoshape", appearance = "placement-map")
    showQuestion(controller)

    repeat(3) { onNodeWithText("Capture vertex").performClick() }

    assertEquals(3, controller.shapeVertexCount())
  }

  @Test
  fun pannableGeoshape_undo_removesTheLastVertex() = runComposeUiTest {
    val controller = geoForm("geoshape", appearance = "placement-map")
    showQuestion(controller)
    repeat(3) { onNodeWithText("Capture vertex").performClick() }

    onNodeWithContentDescription("Undo").performClick()

    assertEquals(2, controller.shapeVertexCount())
  }

  @Test
  fun pannableGeoshape_redo_restoresTheRemovedVertex() = runComposeUiTest {
    val controller = geoForm("geoshape", appearance = "placement-map")
    showQuestion(controller)
    repeat(3) { onNodeWithText("Capture vertex").performClick() }
    onNodeWithContentDescription("Undo").performClick()

    onNodeWithContentDescription("Redo").performClick()

    assertEquals(3, controller.shapeVertexCount())
  }

  @Test
  fun pannableGeoshape_clear_removesEveryVertexAndCanBeUndone() = runComposeUiTest {
    val controller = geoForm("geoshape", appearance = "placement-map")
    showQuestion(controller)
    repeat(3) { onNodeWithText("Capture vertex").performClick() }

    onNodeWithContentDescription("Clear all vertices").performClick()
    assertEquals(0, controller.shapeVertexCount())
    onNodeWithContentDescription("Undo").performClick()

    assertEquals(3, controller.shapeVertexCount())
  }

  @Test
  fun gpsGeotrace_addPoint_recordsTheFixAsAVertex() = runComposeUiTest {
    val controller = geoForm("geotrace")
    showQuestion(controller)
    onNodeWithText("Start walking").assertIsEnabled()

    onNodeWithText("Add point").performClick()

    assertEquals(1, controller.traceVertexCount())
  }

  @Test
  fun geoMapStaticPreview_rendersStatusPillWithoutInteractiveActions() = runComposeUiTest {
    var panAllowed by mutableStateOf(false)
    var showStream by mutableStateOf(true)
    var darkTheme by mutableStateOf(false)
    setContent {
      AppTheme(darkTheme = darkTheme) {
        GeoMapStaticPreview(
          panAllowed = panAllowed,
          showStream = showStream,
          modifier = Modifier.size(width = 180.dp, height = 76.dp),
        )
      }
    }

    onNodeWithText("GPS • ±4m").assertExists()
    onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).assertCountEquals(0)

    panAllowed = true
    showStream = false
    darkTheme = true
    waitForIdle()

    onNodeWithText("GPS • ±4m").assertExists()
    onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).assertCountEquals(0)
  }
}
