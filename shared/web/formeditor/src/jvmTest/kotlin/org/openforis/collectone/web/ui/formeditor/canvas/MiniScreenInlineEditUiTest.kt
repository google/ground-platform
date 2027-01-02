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
package org.openforis.collectone.web.ui.formeditor.canvas

import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.dragAndDrop
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.FormAvailability
import org.openforis.collectone.app.domain.model.editor.EditorChoice
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.ui.AppTheme
import org.openforis.collectone.web.ui.formeditor.FormEditorPage
import org.openforis.collectone.web.ui.formeditor.withEditor
import org.openforis.collectone.web.ui.surveyeditor.formEditorViewModel
import org.openforis.collectone.web.ui.surveyeditor.ui

/** Verifies in-place editing interactions on flow-canvas preview screens. */
@OptIn(ExperimentalTestApi::class)
class MiniScreenInlineEditUiTest {

  private fun sampleChoiceForm(): EditorForm =
    EditorForm(
      formId = "cascades",
      title = "Cascades",
      questions =
        listOf(
          EditorQuestion(
            key = "q1",
            name = "primary_color",
            type = EditorQuestionType.SELECT_ONE,
            label = "Red or yellow?",
            choices =
              listOf(
                EditorChoice("red", "Red"),
                EditorChoice("yellow", "Yellow"),
                EditorChoice("orange", "Orange"),
              ),
          ),
          EditorQuestion(
            key = "q2",
            name = "notes",
            type = EditorQuestionType.TEXT,
            label = "Field notes",
            hint = "Optional comment",
          ),
        ),
    )

  @Test
  fun headerTypeDropdown_changesTypeAndRespectsAvailability() =
    runDesktopComposeUiTest(width = 1400, height = 900) {
      val state =
        formEditorViewModel(
          sampleChoiceForm().copy(availability = FormAvailability.BOTH, openInGoogleEarth = true)
        )
      setContent {
        AppTheme {
          FormEditorPage(viewModels = state, isDarkTheme = false)
        }
      }

      onAllNodesWithText("Select one", useUnmergedTree = true).onFirst().performClick()
      waitForIdle()

      // Location is unsupported in Google Earth forms, so it must be disabled in the header menu.
      onNodeWithText("Point").assertIsNotEnabled()
      onAllNodesWithText("Select multiple", useUnmergedTree = true).onLast().performClick()
      waitForIdle()

      assertEquals("q1", state.ui.selectedKey)
      assertEquals(EditorQuestionType.SELECT_MULTIPLE, state.ui.form.find("q1")?.type)
    }

  @Test
  fun questionLabelAndHint_editInPlaceAndRevealAddHintOnHover() =
    withEditor(form = sampleChoiceForm()) { state ->
      // Blank hint is hidden until the card is hovered.
      onAllNodesWithText("Add hint…", useUnmergedTree = true).assertCountEquals(0)

      // Click question label on q1 to edit in place, then press Enter to commit.
      onAllNodesWithText("Red or yellow?", useUnmergedTree = true).onFirst().performClick()
      waitForIdle()
      val focusedField = hasSetTextAction() and isFocused()
      onNode(focusedField, useUnmergedTree = true).performTextReplacement("Pick a warm color")
      onNode(focusedField, useUnmergedTree = true).performKeyInput { pressKey(Key.Enter) }
      waitForIdle()
      assertEquals("Pick a warm color", state.ui.form.find("q1")?.label)

      // Hovering the q1 card reveals "Add hint…"; clicking it opens the inline hint editor.
      onAllNodesWithText("Pick a warm color", useUnmergedTree = true).onFirst().performMouseInput {
        enter(center)
      }
      waitForIdle()
      onNodeWithText("Add hint…", useUnmergedTree = true).assertExists().performClick()
      waitForIdle()
      onNode(focusedField, useUnmergedTree = true).performTextInput("Choose the brightest tone")
      onNode(focusedField, useUnmergedTree = true).performKeyInput { pressKey(Key.Enter) }
      waitForIdle()
      assertEquals("Choose the brightest tone", state.ui.form.find("q1")?.hint)

      // Existing hint on q2 is also editable in place.
      onAllNodesWithText("Optional comment", useUnmergedTree = true).onFirst().performClick()
      waitForIdle()
      onNode(focusedField, useUnmergedTree = true).performTextReplacement("Add field details")
      onNode(focusedField, useUnmergedTree = true).performKeyInput { pressKey(Key.Enter) }
      waitForIdle()
      assertEquals("Add field details", state.ui.form.find("q2")?.hint)
    }

  @Test
  fun multipleChoiceOptions_editAddDeleteAndReorderInPlace() =
    withEditor(form = sampleChoiceForm()) { state ->
      val focusedField = hasSetTextAction() and isFocused()
      // "Add option" stays hidden until hovered, and canvas choice rows show no drag/remove
      // affordances at rest (only the 2 card header drag handles and properties-panel remove
      // buttons exist initially).
      onAllNodesWithText("Add option", useUnmergedTree = true).assertCountEquals(0)
      val initialDragHandles =
        onAllNodesWithContentDescription("Drag to reorder", useUnmergedTree = true)
          .fetchSemanticsNodes()
          .size
      val initialRemoveButtons =
        onAllNodesWithContentDescription("Remove choice", useUnmergedTree = true)
          .fetchSemanticsNodes()
          .size

      // Click a choice label to edit in place.
      onAllNodesWithText("Red", useUnmergedTree = true).onFirst().performClick()
      waitForIdle()
      onNode(focusedField, useUnmergedTree = true).performTextReplacement("Crimson")
      onNode(focusedField, useUnmergedTree = true).performKeyInput { pressKey(Key.Enter) }
      waitForIdle()
      assertEquals("Crimson", state.ui.form.find("q1")?.choices?.get(0)?.label)

      // Hovering a choice row reveals drag-to-reorder and remove affordances; removing drops it.
      onAllNodesWithText("Yellow", useUnmergedTree = true).onFirst().performMouseInput {
        enter(center)
      }
      waitForIdle()
      onAllNodesWithContentDescription("Drag to reorder", useUnmergedTree = true)
        .assertCountEquals(initialDragHandles + 1)
      onAllNodesWithContentDescription("Remove choice", useUnmergedTree = true)
        .assertCountEquals(initialRemoveButtons + 1)
      onAllNodesWithContentDescription("Remove choice", useUnmergedTree = true)
        .onFirst()
        .performClick()
      waitForIdle()
      assertEquals(listOf("Crimson", "Orange"), state.ui.form.find("q1")?.choices?.map { it.label })

      // Hovering the question screen reveals "Add option"; clicking appends and focuses it.
      onAllNodesWithText("Red or yellow?", useUnmergedTree = true).onFirst().performMouseInput {
        moveTo(center)
      }
      waitForIdle()
      onNodeWithText("Add option", useUnmergedTree = true).performClick()
      waitForIdle()
      assertEquals(3, state.ui.form.find("q1")?.choices?.size)
      onNode(focusedField, useUnmergedTree = true).performTextInput("Amber")
      onNode(focusedField, useUnmergedTree = true).performKeyInput { pressKey(Key.Enter) }
      waitForIdle()
      assertEquals(
        listOf("Crimson", "Orange", "Amber"),
        state.ui.form.find("q1")?.choices?.map { it.label },
      )

      // Dragging the first choice vertically reorders choices without moving the screen cards.
      onAllNodesWithText("Crimson", useUnmergedTree = true).onFirst().performMouseInput {
        dragAndDrop(center, center + Offset(0f, 110f))
      }
      waitForIdle()
      assertEquals(
        listOf("Orange", "Amber", "Crimson"),
        state.ui.form.find("q1")?.choices?.map { it.label },
      )
      assertEquals(listOf("q1", "q2"), state.ui.form.questions.map { it.key })
    }

  @Test
  fun readOnlyCard_hidesInlineEditingAffordances() =
    runDesktopComposeUiTest(width = 360, height = 520) {
      val form = sampleChoiceForm()
      setContent {
        AppTheme {
          ScreenPreviewCard(
            index = 0,
            question = form.questions.first(),
            form = form,
            datasets = emptyList(),
            isSelected = true,
            hasIssues = false,
            isDragged = false,
            onClick = {},
            inlineEdit = null,
          )
        }
      }

      onNodeWithText("Red", useUnmergedTree = true).performMouseInput { enter(center) }
      waitForIdle()

      onAllNodesWithText("Add hint…", useUnmergedTree = true).assertCountEquals(0)
      onAllNodesWithText("Add option", useUnmergedTree = true).assertCountEquals(0)
      onAllNodesWithContentDescription("Remove choice", useUnmergedTree = true).assertCountEquals(0)

      onNodeWithText("Select one", useUnmergedTree = true).performClick()
      waitForIdle()
      onAllNodesWithText("Short text", useUnmergedTree = true).assertCountEquals(0)
      assertFalse(onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty())
    }

  @Test
  fun headerCard_verticallyCentersDragHandleAndLeftAlignsTypeAndCondition() =
    runDesktopComposeUiTest(width = 360, height = 520) {
      val form = sampleChoiceForm()
      setContent {
        AppTheme {
          ScreenPreviewCard(
            index = 0,
            question = form.questions.first(),
            form = form,
            datasets = emptyList(),
            isSelected = true,
            hasIssues = false,
            isDragged = false,
            onClick = {},
            inlineEdit =
              ScreenInlineEditActions(
                onChangeType = {},
                onUpdateLabel = {},
                onUpdateHint = {},
                onUpdateChoiceLabel = { _, _ -> },
                onAddChoice = {},
                onRemoveChoice = {},
                onMoveChoice = { _, _ -> },
              ),
          )
        }
      }

      val dragBounds =
        onNodeWithContentDescription("Drag to reorder", useUnmergedTree = true)
          .fetchSemanticsNode()
          .boundsInRoot
      val typeRowBounds =
        onNodeWithText("Select one", useUnmergedTree = true)
          .fetchSemanticsNode()
          .parent!!
          .boundsInRoot
      val conditionBounds =
        onNodeWithText("Always shown", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

      // Drag handle sits vertically centered between the type row and condition row.
      val expectedCenterY = (typeRowBounds.top + conditionBounds.bottom) / 2f
      assertTrue(
        abs(dragBounds.center.y - expectedCenterY) <= 3f,
        "Drag handle centerY=${dragBounds.center.y} should be near $expectedCenterY",
      )
      // Condition label is left-aligned with the start of the question type trigger (past the
      // drag handle), not sitting under the drag handle.
      assertTrue(
        conditionBounds.left > dragBounds.right,
        "Condition left=${conditionBounds.left} should be right of drag handle right=${dragBounds.right}",
      )
      assertTrue(
        abs(conditionBounds.left - (typeRowBounds.left + 3f)) <= 2f,
        "Condition left=${conditionBounds.left} should align with type content start=${typeRowBounds.left + 3f}",
      )
    }

  @Test
  fun focusSyncsBetweenCanvasFieldsAndPropertiesPanel() =
    withEditor(form = sampleChoiceForm()) { _ ->
      val focusedField = hasSetTextAction() and isFocused()

      // Opening the header type dropdown highlights Question type in the properties panel.
      onAllNodesWithText("Select one", useUnmergedTree = true).onFirst().performClick()
      waitForIdle()
      onNodeWithTag("synced-property-field-type", useUnmergedTree = true).assertExists()
      onAllNodesWithText("Select one", useUnmergedTree = true).onLast().performClick()
      waitForIdle()
      onNodeWithTag("synced-property-field-type", useUnmergedTree = true).assertDoesNotExist()

      // Clicking the question label on the canvas syncs focus to Label in the properties panel.
      onAllNodesWithText("Red or yellow?", useUnmergedTree = true).onFirst().performClick()
      waitForIdle()
      onNodeWithTag("synced-property-field-label", useUnmergedTree = true).assertExists()
      onNode(focusedField, useUnmergedTree = true).performKeyInput { pressKey(Key.Enter) }
      waitForIdle()
      onNodeWithTag("synced-property-field-label", useUnmergedTree = true).assertDoesNotExist()

      // Clicking hint on q2 syncs focus to Hint in the properties panel.
      onAllNodesWithText("Optional comment", useUnmergedTree = true).onFirst().performClick()
      waitForIdle()
      onNodeWithTag("synced-property-field-hint", useUnmergedTree = true).assertExists()
      onNode(focusedField, useUnmergedTree = true).performKeyInput { pressKey(Key.Enter) }
      waitForIdle()
      onNodeWithTag("synced-property-field-hint", useUnmergedTree = true).assertDoesNotExist()

      // Clicking a choice option on q1 syncs focus & scrolls to that choice in the panel.
      onAllNodesWithText("Orange", useUnmergedTree = true).onFirst().performClick()
      waitForIdle()
      onNodeWithTag("synced-property-field-choice-2", useUnmergedTree = true).assertExists()
      onNode(focusedField, useUnmergedTree = true).performKeyInput { pressKey(Key.Enter) }
      waitForIdle()
      onNodeWithTag("synced-property-field-choice-2", useUnmergedTree = true).assertDoesNotExist()

      // Focusing Hint in the right-hand panel highlights the hint slot on the canvas card.
      onNodeWithText("Hint (optional)").performScrollTo().performClick()
      waitForIdle()
      onNodeWithTag("synced-canvas-field-hint", useUnmergedTree = true).assertExists()

      // Focusing Choice 1 ("Yellow") in the right-hand panel highlights Choice 1 on the canvas.
      onAllNodesWithText("Yellow", useUnmergedTree = true).onLast().performScrollTo().performClick()
      waitForIdle()
      onNodeWithTag("synced-canvas-field-choice-1", useUnmergedTree = true).assertExists()
    }

  @Test
  fun hoverCard_changesBorderWithoutDimmingScreenContents() =
    runDesktopComposeUiTest(width = 300, height = 420) {
      val form = sampleChoiceForm()
      setContent {
        AppTheme(darkTheme = false) {
          ScreenPreviewCard(
            index = 0,
            question = form.questions[1],
            form = form,
            datasets = emptyList(),
            isSelected = false,
            hasIssues = false,
            isDragged = false,
            onClick = {},
            inlineEdit = null,
          )
        }
      }
      waitForIdle()
      val idleImage = onRoot().captureToImage().toAwtImage()

      onNodeWithText("Field notes", useUnmergedTree = true).performMouseInput { enter(center) }
      waitForIdle()
      val hoveredImage = onRoot().captureToImage().toAwtImage()

      // Card body background inside the phone screen remains completely undimmed on hover.
      val bodyX = (CardWidth.value * 0.5f).toInt()
      val bodyY = (CardHeight.value * 0.72f).toInt()
      assertEquals(idleImage.getRGB(bodyX, bodyY), hoveredImage.getRGB(bodyX, bodyY))

      // Outer border changes to indicate hover state.
      assertNotEquals(idleImage.getRGB(1, bodyY), hoveredImage.getRGB(1, bodyY))
    }

  @Test
  fun exportHoverPreviewScreenshotsWhenRequested() {
    val exportDir = System.getenv("MINI_SCREEN_INLINE_PREVIEW_DIR")?.let(::File) ?: return
    exportDir.mkdirs()
    val form = sampleChoiceForm()
    for (dark in listOf(false, true)) {
      runDesktopComposeUiTest(width = 1280, height = 820) {
        val state = formEditorViewModel(form)
        setContent {
          AppTheme(darkTheme = dark) { FormEditorPage(viewModels = state, isDarkTheme = dark) }
        }
        waitForIdle()
        val suffix = if (dark) "dark" else "light"
        onAllNodesWithText("Field notes", useUnmergedTree = true).onFirst().performMouseInput {
          enter(center)
        }
        waitForIdle()
        ImageIO.write(
          onRoot().captureToImage().toAwtImage(),
          "png",
          File(exportDir, "mini_inline_hover_unselected_$suffix.png"),
        )
        onAllNodesWithText("Orange", useUnmergedTree = true).onFirst().performClick()
        waitForIdle()
        ImageIO.write(
          onRoot().captureToImage().toAwtImage(),
          "png",
          File(exportDir, "mini_inline_sync_$suffix.png"),
        )
      }
    }
  }
}
