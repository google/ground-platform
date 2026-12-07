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
package org.openforis.collectone.app.domain.validation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.exporter.xforms.EditorXFormsGenerator
import org.openforis.collectone.app.domain.importer.FormImport
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EditorValidation
import org.openforis.collectone.app.domain.model.editor.TextPattern
import org.openforis.collectone.app.domain.model.editor.withValidation
import org.openforis.collectone.app.domain.validation.rules.ValidationField
import org.openforis.collectone.app.domain.validation.rules.ValidationRules

/**
 * Which error message a question's rules show: the organizer's for custom rules (a custom pattern
 * or XPath rule), the generated one for predefined rules, and what happens to a message stored on
 * predefined rules by an imported form or an earlier version of the editor.
 */
class ValidationCustomMessageTest {
  private val text = EditorQuestionType.TEXT
  private val number = EditorQuestionType.NUMBER

  private fun question(type: EditorQuestionType, validation: EditorValidation) =
    EditorQuestion(
      key = "q1",
      name = "answer",
      type = type,
      label = "Answer",
      validation = validation,
    )

  private fun roundTrip(type: EditorQuestionType, validation: EditorValidation): EditorValidation? {
    val form =
      EditorForm(formId = "f1", title = "Form", questions = listOf(question(type, validation)))
    val imported = FormImport.fromFormDefinition(EditorXFormsGenerator.compile(form), "f1", "Form")
    return imported?.form?.questions?.single()?.validation
  }

  @Test
  fun customPattern_usesTheOrganizersMessage() {
    val rule = EditorValidation(pattern = TextPattern.CUSTOM, customPattern = "[A-Z]{2}-\\d{4}")
    assertEquals("Must match the pattern.", ValidationRules.message(text, rule))
    assertEquals(
      "Use the format AB-1234.",
      ValidationRules.message(text, rule.copy(message = " Use the format AB-1234. ")),
    )
  }

  @Test
  fun customExpression_usesTheOrganizersMessage() {
    val rule = EditorValidation(customExpression = ". mod 2 = 0", message = "Enter an even number.")
    assertEquals("Enter an even number.", ValidationRules.message(number, rule))
    assertNull(ValidationRules.predefinedMessage(number, rule))
  }

  @Test
  fun predefinedRulesKeepTheirMessageNextToACustomRule() {
    val rule =
      EditorValidation(
        min = "3",
        pattern = TextPattern.CUSTOM,
        customPattern = "[a-z]+",
        message = "Use lowercase letters only.",
      )
    assertEquals(
      "Must be at least 3 characters long.",
      ValidationRules.predefinedMessage(text, rule),
    )
    assertEquals(
      "Must be at least 3 characters long. Use lowercase letters only.",
      ValidationRules.message(text, rule),
    )
    assertEquals(
      "Must be at least 3 characters long and match the pattern.",
      ValidationRules.message(text, rule.copy(message = "")),
    )
  }

  @Test
  fun standardMessage_isTheMessageWithoutTheOrganizersText() {
    // A stored message on predefined rules: the standard one is what removing it switches to.
    val legacy = EditorValidation(min = "0", max = "120", message = "Age must be realistic.")
    assertEquals("Must be between 0 and 120.", ValidationRules.standardMessage(number, legacy))
    assertEquals(
      ValidationRules.message(number, legacy.copy(message = "")),
      ValidationRules.standardMessage(number, legacy),
    )
    // A custom rule: the standard one is shown when its message is left blank.
    val pattern = EditorValidation(pattern = TextPattern.CUSTOM, customPattern = "[A-Z]+")
    assertEquals("Must match the pattern.", ValidationRules.standardMessage(text, pattern))
    assertEquals(
      "Must match the pattern.",
      ValidationRules.standardMessage(text, pattern.copy(message = "Use capital letters.")),
    )
    val mixed = EditorValidation(min = "0", customExpression = ". > 1", message = "Too low.")
    assertEquals(
      ValidationRules.message(number, mixed.copy(message = "")),
      ValidationRules.standardMessage(number, mixed),
    )
    assertNull(ValidationRules.standardMessage(number, EditorValidation(message = "Unused.")))
  }

  @Test
  fun legacyMessageOnPredefinedRules_isKeptUntilRemoved() {
    val legacy = EditorValidation(min = "0", max = "120", message = "Age must be realistic.")
    assertTrue(ValidationRules.hasLegacyMessage(legacy))
    // Still what collectors see, so opening and saving the form doesn't change it.
    assertEquals("Age must be realistic.", ValidationRules.message(number, legacy))
    assertEquals(legacy, roundTrip(number, legacy))
    val removed = legacy.copy(message = "")
    assertFalse(ValidationRules.hasLegacyMessage(removed))
    assertEquals("Must be between 0 and 120.", ValidationRules.message(number, removed))
  }

  @Test
  fun generatedMessage_isNotReadBackAsACustomOne() {
    val range = EditorValidation(min = "0", max = "120")
    assertEquals(range, roundTrip(number, range))
    val pattern = EditorValidation(pattern = TextPattern.CUSTOM, customPattern = "[a-z]+")
    assertEquals(pattern, roundTrip(text, pattern))
  }

  @Test
  fun customMessage_roundTripsWithAndWithoutPredefinedRules() {
    val alone =
      EditorValidation(
        pattern = TextPattern.CUSTOM,
        customPattern = "[a-z]+",
        message = "Use lowercase letters only.",
      )
    assertEquals(alone, roundTrip(text, alone))
    val mixed = alone.copy(min = "3")
    assertEquals(mixed, roundTrip(text, mixed))
  }

  @Test
  fun removingTheLastCustomRule_removesItsMessage() {
    val custom =
      question(
        text,
        EditorValidation(
          min = "3",
          pattern = TextPattern.CUSTOM,
          customPattern = "[a-z]+",
          message = "Use lowercase letters only.",
        ),
      )
    val preset = custom.withValidation { it.copy(pattern = TextPattern.DIGITS, customPattern = "") }
    assertEquals("", preset.validation?.message)
    // Editing a custom rule keeps the message.
    val edited = custom.withValidation { it.copy(customPattern = "[a-z]{3,}") }
    assertEquals("Use lowercase letters only.", edited.validation?.message)
    // A message kept from an imported form is not touched by other edits.
    val legacy = question(number, EditorValidation(min = "0", message = "No negative ages."))
    assertEquals(
      "No negative ages.",
      legacy.withValidation { it.copy(max = "120") }.validation?.message,
    )
  }

  @Test
  fun changingTheQuestionType_keepsTheMessageOnlyWithItsCustomRule() {
    val xpath = EditorValidation(customExpression = ". != ''", message = "Required here.")
    assertEquals(xpath, ValidationRules.adaptToType(text, number, xpath))
    val pattern =
      EditorValidation(
        pattern = TextPattern.CUSTOM,
        customPattern = "[a-z]+",
        message = "Lowercase.",
      )
    assertNull(ValidationRules.adaptToType(text, number, pattern))
  }

  @Test
  fun fieldIssues_nameTheInputEachIssueIsAbout() {
    val missingPattern = question(text, EditorValidation(pattern = TextPattern.CUSTOM))
    assertEquals(
      setOf(ValidationField.CUSTOM_PATTERN),
      ValidationRules.fieldIssues(missingPattern).keys,
    )
    val badExpression = question(number, EditorValidation(min = "x", customExpression = "1 +"))
    assertEquals(
      setOf(ValidationField.MIN, ValidationField.CUSTOM_EXPRESSION),
      ValidationRules.fieldIssues(badExpression).keys,
    )
    val reversed = question(number, EditorValidation(min = "9", max = "1"))
    assertEquals(setOf(ValidationField.MAX), ValidationRules.fieldIssues(reversed).keys)
    assertTrue(ValidationRules.fieldIssues(question(number, EditorValidation("0", "9"))).isEmpty())
  }

  @Test
  fun everyValidationIssue_isAboutAnInput() {
    val questions =
      listOf(
        question(number, EditorValidation(min = "x", max = "y")),
        question(text, EditorValidation(min = "-1", max = "x", pattern = TextPattern.CUSTOM)),
        question(text, EditorValidation(pattern = TextPattern.CUSTOM, customPattern = "(")),
        question(EditorQuestionType.SELECT_MULTIPLE, EditorValidation(min = "5", max = "2")),
        question(EditorQuestionType.LOCATION, EditorValidation(min = "5", max = "2")),
        question(number, EditorValidation(customExpression = "1 +")),
      )
    questions.forEach { q ->
      val issues = ValidationRules.issues(q)
      assertTrue(issues.isNotEmpty(), "expected issues for ${q.validation}")
      assertEquals(issues.size, ValidationRules.fieldIssues(q).values.sumOf { it.size })
    }
  }
}
