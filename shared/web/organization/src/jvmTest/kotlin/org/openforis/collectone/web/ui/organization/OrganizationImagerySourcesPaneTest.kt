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
package org.openforis.collectone.web.ui.organization

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.ImagerySource
import org.openforis.collectone.app.domain.model.ImagerySourceType
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.proto.earthengine.Expression
import org.openforis.collectone.web.ui.text.OrganizationMessage

/** The Imagery tab's list of configured imagery sources. */
@OptIn(ExperimentalTestApi::class)
class OrganizationImagerySourcesPaneTest {
  private val topo =
    ImagerySource("imagery-topo", "Topo", "https://tile.opentopomap.org/{z}/{x}/{y}.png")
  private val relief =
    ImagerySource(
      "imagery-relief",
      "Relief",
      "https://tiles.example.org/relief/{z}/{x}/{y}.png",
      allowOfflineDownload = true,
    )
  private val organization =
    Organization(
      id = "org-1",
      name = "Kenya Forest Service",
      imagerySources = listOf(topo, relief),
    )

  private val isList = SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionInfo)
  private val isListItem = SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionItemInfo)

  private fun isListItem(index: Int) =
    SemanticsMatcher("is list item $index") {
      it.config.getOrNull(SemanticsProperties.CollectionItemInfo)?.rowIndex == index
    }

  @Test
  fun sources_renderAsSpacedFlatRowsOfOneList() =
    runDesktopComposeUiTest(width = 1000, height = 1400) {
      setPane(FakeImageryActions(organization))

      onAllNodes(isList).assertCountEquals(1)
      onAllNodes(isListItem).assertCountEquals(2)
      onNode(hasText("Topo") and hasAnyAncestor(isListItem(0))).assertExists()
      onNode(hasText("Relief") and hasAnyAncestor(isListItem(1))).assertExists()

      val list = onNode(isList).getUnclippedBoundsInRoot()
      val first = onNode(isListItem(0)).getUnclippedBoundsInRoot()
      val second = onNode(isListItem(1)).getUnclippedBoundsInRoot()
      // Rows span the flat list with standard touch height and 12.dp spacing, matching the other
      // imagery lists in the app.
      assertEquals(list.left, first.left, "first row left")
      assertEquals(list.right, first.right, "first row right")
      assertEquals(first.left, second.left, "second row left")
      assertEquals(first.right, second.right, "second row right")
      assertEquals(list.top, first.top, "first row top")
      assertEquals(list.bottom, second.bottom, "second row bottom")
      assertTrue(first.bottom - first.top >= 48.dp, "first row height ${first.bottom - first.top}")
      val gap = second.top - first.bottom
      assertTrue(gap >= 12.dp, "gap between rows $gap")
    }

  @Test
  fun edit_opensTheInlineFormInThatRowsPlace_andSaveUpdatesTheSource() =
    runDesktopComposeUiTest(width = 1000, height = 1400) {
      val actions = FakeImageryActions(organization)
      setPane(actions)

      onNodeWithContentDescription("Edit Relief").performClick()
      waitForIdle()

      // The form takes the second row's place, in the same container; the first row is unchanged.
      onAllNodes(isList).assertCountEquals(1)
      onAllNodes(isListItem).assertCountEquals(2)
      val nameField = hasSetTextAction() and hasText("Relief")
      onNode(nameField and hasAnyAncestor(isListItem(1))).assertExists()
      onNode(hasText("Save") and hasAnyAncestor(isListItem(1))).assertExists()
      onNodeWithContentDescription("Edit Relief").assertDoesNotExist()
      onNodeWithContentDescription("Edit Topo").assertExists()
      onAllNodes(hasSetTextAction() and hasAnyAncestor(isListItem(0))).assertCountEquals(0)

      onNode(nameField).performTextReplacement("Shaded relief")
      onNodeWithText("Save").performClick()
      waitForIdle()

      assertEquals(
        listOf("Topo", "Shaded relief"),
        actions.organization.imagerySources.map { it.name },
      )
      onAllNodes(hasSetTextAction() and hasAnyAncestor(isList)).assertCountEquals(0)
      onNodeWithContentDescription("Edit Shaded relief").assertExists()
    }

  @Test
  fun remove_removesThatSourcesRow() =
    runDesktopComposeUiTest(width = 1000, height = 1400) {
      val actions = FakeImageryActions(organization)
      setPane(actions)

      onNodeWithContentDescription("Remove Topo").performClick()
      waitForIdle()

      assertEquals(listOf(relief), actions.organization.imagerySources)
      onAllNodes(isListItem).assertCountEquals(1)
      onNode(hasText("Topo") and hasAnyAncestor(isList)).assertDoesNotExist()
      onNode(hasText("Relief") and hasAnyAncestor(isListItem(0))).assertExists()
    }

  @Test
  fun offlineSwitch_isLabelled_andTogglesTheSource() =
    runDesktopComposeUiTest(width = 1000, height = 1400) {
      val actions = FakeImageryActions(organization)
      setPane(actions)

      val offlineSwitch =
        SemanticsMatcher.expectValue(
          SemanticsProperties.ContentDescription,
          listOf("Permit offline download on mobile"),
        )
      onNode(offlineSwitch and hasAnyAncestor(isListItem(0))).performClick()
      waitForIdle()

      assertEquals(
        listOf(true, true),
        actions.organization.imagerySources.map { it.allowOfflineDownload },
      )
    }

  @Test
  fun member_seesTheRowsWithoutManagementActions() =
    runDesktopComposeUiTest(width = 1000, height = 1400) {
      setPane(FakeImageryActions(organization), isManager = false)

      onAllNodes(isListItem).assertCountEquals(2)
      onNodeWithContentDescription("Edit Topo").assertDoesNotExist()
      onNodeWithContentDescription("Remove Topo").assertDoesNotExist()
      onNode(hasText("Not permitted") and hasAnyAncestor(isListItem(0))).assertExists()
      onNode(hasText("Permitted") and hasAnyAncestor(isListItem(1))).assertExists()
      // The "add source" card is for managers only.
      onAllNodes(hasSetTextAction()).assertCountEquals(0)
    }

  @Test
  fun noSources_showsTheEmptyStateInsteadOfAContainer() =
    runDesktopComposeUiTest(width = 1000, height = 1400) {
      setPane(
        FakeImageryActions(organization.copy(imagerySources = emptyList())),
        isManager = false,
      )

      onAllNodes(isList).assertCountEquals(0)
      onNodeWithText("No imagery sources configured for Kenya Forest Service.").assertExists()
    }

  private fun ComposeUiTest.setPane(actions: FakeImageryActions, isManager: Boolean = true) {
    setContent {
      MaterialTheme {
        Box(Modifier.width(900.dp).padding(16.dp)) {
          ImagerySourcesPane(
            actions = actions,
            organization = actions.organization,
            isManager = isManager,
          )
        }
      }
    }
    waitForIdle()
  }

  /** Applies the pane's actions to an in-memory [organization], as the ViewModel would. */
  private class FakeImageryActions(initial: Organization) : OrganizationImageryActions {
    var organization by mutableStateOf(initial)
      private set

    override fun addImagerySource(
      organizationId: String,
      name: String,
      urlTemplate: String,
      type: ImagerySourceType,
      allowOfflineDownload: Boolean,
      expression: Expression?,
    ): OrganizationMessage? {
      val source =
        ImagerySource("imagery-$name", name, urlTemplate, type, allowOfflineDownload, expression)
      organization = organization.copy(imagerySources = organization.imagerySources + source)
      return null
    }

    override fun updateImagerySource(
      organizationId: String,
      sourceId: String,
      name: String,
      urlTemplate: String,
      allowOfflineDownload: Boolean,
    ): OrganizationMessage? {
      update(sourceId) {
        it.copy(name = name, urlTemplate = urlTemplate, allowOfflineDownload = allowOfflineDownload)
      }
      return null
    }

    override fun setImagerySourceOfflineAllowed(
      organizationId: String,
      sourceId: String,
      allowOfflineDownload: Boolean,
    ) = update(sourceId) { it.copy(allowOfflineDownload = allowOfflineDownload) }

    override fun removeImagerySource(organizationId: String, sourceId: String) {
      organization =
        organization.copy(imagerySources = organization.imagerySources.filter { it.id != sourceId })
    }

    private fun update(sourceId: String, change: (ImagerySource) -> ImagerySource) {
      organization =
        organization.copy(
          imagerySources =
            organization.imagerySources.map { if (it.id == sourceId) change(it) else it }
        )
    }
  }
}
