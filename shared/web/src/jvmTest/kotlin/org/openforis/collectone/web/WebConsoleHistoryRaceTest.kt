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
package org.openforis.collectone.web

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.web.navigation.MemoryBrowserHistory
import org.openforis.collectone.web.ui.WebAppState

/**
 * Moving through the browser's history faster than the console changes pages: Back and Forward in
 * quick succession, as a script or an impatient user produces them.
 */
@OptIn(ExperimentalTestApi::class)
class WebConsoleHistoryRaceTest {
  private fun signedInState(): WebAppState =
    WebAppState(dataHolder = sampleDataHolder()).apply {
      viewModels.onboarding.signInWithGoogle(ignoreOffline = true)
      viewModels.onboarding.acceptTermsOfService()
    }

  /** Opens the console on the surveys list, then the Live Metrics page from it. */
  private fun ComposeUiTest.openLiveMetricsFromSurveys(history: MemoryBrowserHistory) {
    setContent { WebConsoleApp(state = signedInState(), browserHistory = history) }
    waitForIdle()
    onNodeWithContentDescription("More options").performClick()
    waitForIdle()
    onNodeWithText("About").performClick()
    waitForIdle()
    onNodeWithText("Live metrics").performClick()
    waitForIdle()
    assertEquals(listOf("/surveys", "/impact"), history.paths)
  }

  /** How many copies of the Live Metrics page and of the surveys list are composed. */
  private fun ComposeUiTest.copies(): Pair<Int, Int> =
    onAllNodesWithText("Live Metrics").fetchSemanticsNodes().size to
      onAllNodesWithText("Search surveys by name, location, or organization")
        .fetchSemanticsNodes()
        .size

  private fun ComposeUiTest.settle() {
    mainClock.autoAdvance = true
    waitForIdle()
    mainClock.advanceTimeBy(2_000)
    waitForIdle()
  }

  @Test
  fun backThenForward_beforeThePageHasChanged_neverShowsAPageTwice() =
    runDesktopComposeUiTest(width = 1440, height = 900) {
      // Forward arrives 0, 1, 2, ... frames after Back, while Back is still replacing the page.
      for (framesBetween in 0..5) {
        val history = MemoryBrowserHistory("/surveys")
        openLiveMetricsFromSurveys(history)
        mainClock.autoAdvance = false
        val seen = mutableListOf<Pair<Int, Int>>()

        history.back()
        repeat(framesBetween) {
          mainClock.advanceTimeByFrame()
          seen += copies()
        }
        history.forward()
        repeat(FRAMES_TO_WATCH) {
          mainClock.advanceTimeByFrame()
          seen += copies()
        }
        val context = "Forward $framesBetween frames after Back, copies per frame: $seen"
        assertTrue(seen.all { (liveMetrics, surveys) -> liveMetrics <= 1 && surveys <= 1 }, context)
        // Within a few frames, not after the wait for the page change gave up.
        assertEquals(1 to 0, seen.last(), context)
        settle()
        assertEquals(1 to 0, copies(), context)
        assertEquals("/impact", history.path)
        assertEquals(listOf("/surveys", "/impact"), history.paths)
      }
    }

  @Test
  fun backForwardBack_inOneFrame_endsOnTheEntryTheBrowserIsOn() =
    runDesktopComposeUiTest(width = 1440, height = 900) {
      val history = MemoryBrowserHistory("/surveys")
      openLiveMetricsFromSurveys(history)

      history.back()
      history.forward()
      history.back()
      settle()

      assertEquals(0 to 1, copies())
      assertEquals("/surveys", history.path)
      // Each entry kept its own back stack, so Forward still leads to Live Metrics.
      assertEquals(listOf("/surveys", "/impact"), history.paths)
      history.forward()
      settle()
      assertEquals(1 to 0, copies())
      assertEquals("/impact", history.path)
      history.back()
      settle()
      assertEquals(0 to 1, copies())
      assertEquals(listOf("/surveys", "/impact"), history.paths)
    }

  @Test
  fun aPageOpenedAfterMovingThroughTheHistory_addsAnEntry() =
    runDesktopComposeUiTest(width = 1440, height = 900) {
      // Restoring an entry must not leave the next page change marked as replacing it.
      val history = MemoryBrowserHistory("/surveys")
      openLiveMetricsFromSurveys(history)
      history.back()
      history.forward()
      history.back()
      settle()

      onNodeWithContentDescription("More options").performClick()
      waitForIdle()
      onNodeWithText("About").performClick()
      waitForIdle()
      onNodeWithText("Live metrics").performClick()
      settle()

      assertEquals(listOf("/surveys", "/impact"), history.paths)
      assertEquals("/impact", history.path)
      history.back()
      settle()
      assertEquals("/surveys", history.path)
      assertEquals(0 to 1, copies())
    }

  private companion object {
    /** A page change takes two or three frames; watch well past that. */
    const val FRAMES_TO_WATCH = 20
  }
}
