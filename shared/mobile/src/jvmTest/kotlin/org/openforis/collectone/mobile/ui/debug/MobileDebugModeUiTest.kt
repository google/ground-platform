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
package org.openforis.collectone.mobile.ui.debug

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.app.ui.common.ABOUT_VERSION_TAG
import org.openforis.collectone.mobile.ui.MobileAppState
import org.openforis.collectone.mobile.ui.drawer.NAVIGATION_DRAWER_TAG
import org.openforis.collectone.mobile.ui.navigation.MobileRoute
import org.openforis.collectone.mobile.ui.navigation.runMobileNavigationTest

/**
 * The hidden debug mode from the user's side: ten taps on the About screen's version turn it on, a
 * Settings switch that only shows meanwhile turns it off, and while it is on Uploads links to the
 * local database inspector. Also the navigation drawer, which closes by swiping instead of with a
 * Close button.
 */
@OptIn(ExperimentalTestApi::class)
class MobileDebugModeUiTest {
  private val debugModeOn = "Debug mode is on. Turn it off in Settings."

  @Test
  fun tappingTheVersionTenTimes_turnsDebugModeOn() = runMobileNavigationTest {
    val state = show()
    it.runOnIdle { state.drawerOpenAbout() }
    it.waitForIdle()

    repeat(DEBUG_MODE_VERSION_TAPS - 1) { _ -> it.onNodeWithTag(ABOUT_VERSION_TAG).performClick() }
    it.waitForIdle()
    it.onNodeWithText(debugModeOn).assertDoesNotExist()

    it.onNodeWithTag(ABOUT_VERSION_TAG).performClick()
    it.waitForIdle()

    it.onNodeWithText(debugModeOn).assertIsDisplayed()
  }

  @Test
  fun settings_showsTheDebugModeSwitchOnlyWhileItIsOn_andTurnsItOff() = runMobileNavigationTest {
    val state = show()
    it.runOnIdle { state.drawerOpenSettings() }
    it.waitForIdle()
    it.onNodeWithText("Debug mode").assertDoesNotExist()

    turnDebugModeOn(state, it)
    it.runOnIdle { state.drawerOpenSettings() }
    it.waitForIdle()
    it.onNodeWithText("Debug mode").assertIsDisplayed()

    it.onNodeWithText("Debug mode").performClick()
    it.waitForIdle()

    it.onNodeWithText("Debug mode").assertDoesNotExist()
  }

  @Test
  fun uploads_linksToTheLocalDatabaseOnlyInDebugMode_andBackReturnsToUploads() =
    runMobileNavigationTest {
      val state = show()
      it.runOnIdle { state.drawerOpenUploads() }
      it.waitForIdle()
      it.onNodeWithContentDescription("Inspect local database").assertDoesNotExist()

      turnDebugModeOn(state, it)
      it.runOnIdle { state.drawerOpenUploads() }
      it.waitForIdle()
      it.onNodeWithContentDescription("Inspect local database").performClick()
      it.waitForIdle()

      assertEquals(MobileRoute.LocalDatabase, state.navigator.currentRoute)
      // The sample data of tests lives in memory, without a local database.
      it.onNodeWithText("This device keeps no local database.").assertIsDisplayed()

      pressBack()

      assertEquals(MobileRoute.Uploads, state.navigator.currentRoute)
    }

  @Test
  fun drawer_hasNoCloseButton_andSwipingItLeftClosesIt() = runMobileNavigationTest {
    val state = show()
    it.runOnIdle { state.updateDrawerOpen(true) }
    it.waitForIdle()
    it.onNodeWithContentDescription("Close Drawer").assertDoesNotExist()

    it.onNodeWithTag(NAVIGATION_DRAWER_TAG).performTouchInput { swipeLeft() }
    it.waitForIdle()

    assertFalse(state.isDrawerOpen)
    it.onNodeWithTag(NAVIGATION_DRAWER_TAG).assertDoesNotExist()
  }

  @Test
  fun drawer_staysOpenAfterAShortSlowSwipe() = runMobileNavigationTest {
    val state = show()
    it.runOnIdle { state.updateDrawerOpen(true) }
    it.waitForIdle()

    it.onNodeWithTag(NAVIGATION_DRAWER_TAG).performTouchInput {
      swipe(start = center, end = center - Offset(40f, 0f), durationMillis = 2_000)
    }
    it.waitForIdle()

    assertTrue(state.isDrawerOpen)
  }

  /** Turns debug mode on the way the user does: ten taps on the About screen's version. */
  private fun turnDebugModeOn(state: MobileAppState, test: ComposeUiTest) {
    test.runOnIdle { state.drawerOpenAbout() }
    test.waitForIdle()
    repeat(DEBUG_MODE_VERSION_TAPS) { test.onNodeWithTag(ABOUT_VERSION_TAG).performClick() }
    test.waitForIdle()
  }
}
