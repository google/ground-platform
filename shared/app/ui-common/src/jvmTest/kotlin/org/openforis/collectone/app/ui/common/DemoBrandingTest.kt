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
package org.openforis.collectone.app.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.AppBuildConfig
import org.openforis.collectone.app.domain.model.AppEnvironment

@OptIn(ExperimentalTestApi::class)
class DemoBrandingTest {
  @Test
  fun formatAppVersionWithBuildAppendsBuildNumberWhenPresent() {
    assertEquals("2.0.0 (42)", formatAppVersionWithBuild("2.0.0", "42"))
    assertEquals("2.0.0 (42)", formatAppVersionWithBuild("  2.0.0  ", "  42  "))
    assertEquals("2.0.0", formatAppVersionWithBuild("2.0.0", ""))
    assertEquals("2.0.0", formatAppVersionWithBuild("2.0.0", "   "))
    assertEquals("", formatAppVersionWithBuild("", "42"))
    assertEquals("", formatAppVersionWithBuild("   ", "42"))
  }

  @Test
  fun formatAppVersionBadgeAddsSinglePrefixAndTrimsBlank() {
    assertEquals("v2.0.0-SNAPSHOT", formatAppVersionBadge("2.0.0-SNAPSHOT"))
    assertEquals("v2.0.0-SNAPSHOT", formatAppVersionBadge("  2.0.0-SNAPSHOT  "))
    assertEquals("v2.0.0-SNAPSHOT (42)", formatAppVersionBadge("2.0.0-SNAPSHOT", "42"))
    assertEquals("v2.1.0 (42)", formatAppVersionBadge("v2.1.0", " 42 "))
    assertEquals("v2.1.0", formatAppVersionBadge("v2.1.0"))
    assertEquals("V2.1.0", formatAppVersionBadge("V2.1.0"))
    assertEquals("", formatAppVersionBadge(""))
    assertEquals("", formatAppVersionBadge("   ", "42"))
  }

  @Test
  fun demoBadgeAndDevToolsFooterRenderInStaging() = runDesktopComposeUiTest {
    assertEquals("DEMO", DEMO_BADGE_TEXT)
    assertEquals("Admin only", ADMIN_ONLY_BADGE_TEXT)
    assertEquals(2026, DEMO_ATTRIBUTION_COPYRIGHT_YEAR)
    assertEquals("The Open Foris Ground Contributors", DEMO_ATTRIBUTION_CONTRIBUTORS_LABEL)
    assertEquals(
      "https://github.com/google/ground-platform/graphs/contributors?all=1",
      DEMO_ATTRIBUTION_CONTRIBUTORS_URL,
    )
    assertEquals("© 2026 The Open Foris Ground Contributors", DEMO_ATTRIBUTION_FOOTER_TEXT)
    assertEquals("Debugging tools", DEV_TOOLS_FOOTER_LABEL)
    assertTrue(AppBuildConfig.APP_VERSION.isNotBlank())

    var devToolsClicks = 0
    setContent {
      MaterialTheme {
        Column {
          DemoBadge()
          AdminOnlyBadge()
          DevToolsFooterBar(
            onOpenDevTools = { devToolsClicks++ },
            environment = AppEnvironment.STAGING,
          )
        }
      }
    }

    onNodeWithText("DEMO").assertExists()
    onNodeWithContentDescription("Admin only").assertExists()
    onNodeWithText("Dev tools").assertDoesNotExist()
    onNodeWithText(DEV_TOOLS_FOOTER_LABEL).assertDoesNotExist()
    onNodeWithText(
        formatAppVersionBadge(AppBuildConfig.APP_VERSION, AppBuildConfig.APP_BUILD_NUMBER)
      )
      .assertExists()
    onNodeWithTag(DEV_TOOLS_FOOTER_BUTTON_TAG).assertExists().performClick()
    assertEquals(1, devToolsClicks)
  }

  /** The debug footer shows the client version badge next to the bug icon, not the attribution. */
  @Test
  fun devToolsFooterShowsVersionAndNoAttribution() = runDesktopComposeUiTest {
    val version = formatAppVersionBadge(AppBuildConfig.APP_VERSION, AppBuildConfig.APP_BUILD_NUMBER)
    setContent {
      MaterialTheme { DevToolsFooterBar(onOpenDevTools = {}, environment = AppEnvironment.DEV) }
    }

    onNodeWithTag(DEV_TOOLS_FOOTER_BUTTON_TAG).assertExists()
    onNodeWithText(version).assertExists()
    onNodeWithText(DEV_TOOLS_FOOTER_LABEL).assertDoesNotExist()
    onNodeWithText(DEMO_ATTRIBUTION_FOOTER_TEXT).assertDoesNotExist()
  }

  @Test
  fun devToolsFooterIsHiddenInProdEnvironment() = runDesktopComposeUiTest {
    val version = formatAppVersionBadge(AppBuildConfig.APP_VERSION, AppBuildConfig.APP_BUILD_NUMBER)
    setContent {
      CompositionLocalProvider(LocalAppEnvironment provides AppEnvironment.PROD) {
        MaterialTheme {
          Column {
            DevToolsFooterBar(onOpenDevTools = {})
          }
        }
      }
    }

    onNodeWithTag(DEV_TOOLS_FOOTER_BUTTON_TAG).assertDoesNotExist()
    onNodeWithText(version).assertDoesNotExist()
  }

  @Test
  fun contributorsAttributionTextShowsTheAttributionLine() = runDesktopComposeUiTest {
    setContent { MaterialTheme { ContributorsAttributionText() } }

    onNodeWithText("© 2026 The Open Foris Ground Contributors").assertExists()
  }
}
