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
package org.openforis.collectone.web.ui.formeditor

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.seed.FormEditorSamples
import org.openforis.collectone.app.domain.model.editor.EditorValidation
import org.openforis.collectone.app.domain.model.editor.TextPattern
import org.openforis.collectone.app.domain.model.editor.ctaLabelIn
import org.openforis.collectone.app.domain.model.editor.titleIn
import org.openforis.collectone.web.ui.formeditor.properties.AdvancedDisclosure
import org.openforis.collectone.web.ui.surveyeditor.formEditorViewModel
import org.openforis.collectone.web.ui.surveyeditor.ui

/**
 * The properties panel of the Form editor: inline error states of validation inputs, which rules
 * offer a custom error message, the language of Form settings, the shared "Advanced" section, and
 * the divider used to resize the panel.
 */
@OptIn(ExperimentalTestApi::class)
class FormEditorPropertiesPanelTest {

  private fun withEditor(
    library: FormLibraryContext = FormLibraryContext(),
    block: ComposeUiTest.(FormEditorViewModels) -> Unit,
  ) =
    runDesktopComposeUiTest(width = 1600, height = 1000) {
      val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit(), library = library)
      setContent { MaterialTheme { FormEditorPage(viewModels = state, isDarkTheme = false) } }
      block(state)
    }

  /** Selects question [key] with its Advanced section open and its validation set to [rule]. */
  private fun ComposeUiTest.editValidation(
    state: FormEditorViewModels,
    key: String,
    rule: EditorValidation,
  ) {
    runOnIdle {
      state.editor.select(key)
      state.editor.setAdvancedExpanded(true)
      state.questions.updateValidation(key) { rule }
    }
    waitForIdle()
  }

  @Test
  fun missingCustomPatternIsShownOnThePatternField() = withEditor { state ->
    editValidation(state, "q7", EditorValidation(pattern = TextPattern.CUSTOM))
    // Once on the field itself; the list at the top of the panel prefixes it with a bullet.
    onAllNodesWithText("Enter a custom pattern.").assertCountEquals(1)
    onAllNodesWithText("• Enter a custom pattern.").assertCountEquals(1)

    runOnIdle { state.questions.updateValidation("q7") { it.copy(customPattern = "[a-z]+") } }
    waitForIdle()
    onAllNodesWithText("Enter a custom pattern.").assertCountEquals(0)
  }

  @Test
  fun invalidBoundAndCustomRuleAreShownOnTheirFields() = withEditor { state ->
    editValidation(state, "q4", EditorValidation(min = "x", customExpression = "1 +"))
    onAllNodesWithText("Minimum must be a number.").assertCountEquals(1)
    onAllNodesWithText("• Minimum must be a number.").assertCountEquals(1)
    // The custom XPath rule has an inline error too, next to the bulleted one.
    val bulleted = state.ui.issuesFor("q4").size
    assertEquals(2, bulleted)
  }

  @Test
  fun customMessageIsOfferedOnlyForCustomRules() = withEditor { state ->
    editValidation(state, "q4", EditorValidation(min = "0", max = "120"))
    onNodeWithText("Error message for this pattern").assertDoesNotExist()
    onNodeWithText("Error message for this custom rule").assertDoesNotExist()
    // Predefined rules show their standard message, read-only.
    onNodeWithText("Error message collectors see").assertExists()
    onNodeWithText("Standard message for the rules above. It cannot be changed.").assertExists()

    runOnIdle { state.questions.updateValidation("q4") { it.copy(customExpression = ". > 1") } }
    waitForIdle()
    onNodeWithText("Error message for this custom rule").assertExists()

    editValidation(
      state,
      "q7",
      EditorValidation(pattern = TextPattern.CUSTOM, customPattern = "a+"),
    )
    onNodeWithText("Error message for this pattern").assertExists()
    runOnIdle { state.questions.updateValidation("q7") { it.copy(customExpression = ". != ''") } }
    waitForIdle()
    // One message for both custom rules, with the last of them.
    onNodeWithText("Error message for this pattern").assertDoesNotExist()
    onNodeWithText("Error message for the pattern and the custom rule").assertExists()
  }

  @Test
  fun savedMessageOnPredefinedRulesStaysUntilRemoved() = withEditor { state ->
    editValidation(state, "q4", EditorValidation(min = "0", message = "No negative counts."))
    onNodeWithText(
        "This message was saved with the form. Remove it to show the standard message for the " +
          "rules above."
      )
      .assertExists()
    assertEquals("No negative counts.", state.ui.form.find("q4")?.validation?.message)

    onNodeWithText("Use standard message").performScrollTo().performClick()
    waitForIdle()
    assertEquals("", state.ui.form.find("q4")?.validation?.message)
    onNodeWithText("Standard message for the rules above. It cannot be changed.").assertExists()
  }

  @Test
  fun formSettingsFollowTheSelectedLanguage() =
    withEditor(FormLibraryContext(language = "en", supportedLanguages = listOf("en", "fr"))) { state
      ->
      onNodeWithText("Form settings").performClick()
      waitForIdle()
      onNodeWithText("Form title").assertExists()
      onNodeWithText("Button label").assertExists()

      runOnIdle { state.editor.selectLanguage("fr") }
      waitForIdle()
      onNodeWithText("Form title (French)").assertExists()
      onNodeWithText("Button label (French)").assertExists()
      onNodeWithText("Form title").assertDoesNotExist()

      runOnIdle {
        state.editor.updateTitle("Visite de ferme")
        state.editor.updateCtaLabel("Enregistrer une visite")
      }
      waitForIdle()
      val translated = state.ui.form
      assertEquals("Shade Tree Farm Visit", translated.title)
      assertEquals("Visite de ferme", translated.titleIn("fr", "en"))
      assertEquals("Enregistrer une visite", translated.ctaLabelIn("fr", "en"))
      onNodeWithText("Visite de ferme").assertExists()

      runOnIdle {
        state.editor.selectLanguage("en")
        state.editor.updateTitle("Farm visit")
      }
      waitForIdle()
      assertEquals("Farm visit", state.ui.form.title)
      assertEquals("Visite de ferme", state.ui.form.titleIn("fr", "en"))
    }

  @Test
  fun advancedSectionIsTheSameOnFormSettingsAndQuestions() = withEditor { state ->
    runOnIdle { AdvancedDisclosure.expanded = false }
    onNodeWithText("Form settings").performClick()
    waitForIdle()
    onNodeWithContentDescription("Expand advanced").performScrollTo().performClick()
    waitForIdle()
    assertTrue(AdvancedDisclosure.isExpanded(autoExpand = false))
    onNodeWithContentDescription("Collapse advanced").assertExists()

    runOnIdle { state.editor.select("q3") }
    waitForIdle()
    onNodeWithContentDescription("Expand advanced").performScrollTo().performClick()
    waitForIdle()
    assertTrue(state.ui.isAdvancedExpanded)
    runOnIdle { AdvancedDisclosure.expanded = null }
  }

  @Test
  fun panelDividerShowsAGripAndResizesThePanel() = withEditor { state ->
    onNodeWithTag(FORM_EDITOR_PANEL_SEPARATOR_GRIP_TAG).assertExists()
    val before = state.ui.sidePanelWidthDp
    onNodeWithContentDescription("Resize side panel").performMouseInput {
      moveTo(center)
      press()
      moveBy(Offset(-40f, 0f))
      moveBy(Offset(-40f, 0f))
      release()
    }
    waitForIdle()
    assertTrue(state.ui.sidePanelWidthDp > before, "panel should be wider than $before dp")
  }
}
