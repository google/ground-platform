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
package org.openforis.collectone.web.ui.formeditor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.seed.FormEditorSamples
import org.openforis.collectone.app.domain.model.FormAvailability
import org.openforis.collectone.app.domain.model.editor.DateRule
import org.openforis.collectone.app.domain.model.editor.EditorIssueMessage
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EditorValidation
import org.openforis.collectone.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.app.domain.model.editor.TextPattern
import org.openforis.collectone.app.domain.model.editor.friendlyDate
import org.openforis.collectone.app.domain.model.editor.isoDateToUtcMillis
import org.openforis.collectone.app.domain.model.editor.utcMillisToIsoDate
import org.openforis.collectone.app.domain.model.message
import org.openforis.collectone.app.domain.model.messageKey
import org.openforis.collectone.app.domain.validation.FormEditorValidator
import org.openforis.collectone.app.domain.validation.rules.ValidationRules
import org.openforis.collectone.core.forms.ui.compact.CompactFormItem
import org.openforis.collectone.core.forms.ui.compact.buildCompactFormItems
import org.openforis.collectone.web.ui.surveyeditor.formEditorViewModel
import org.openforis.collectone.web.ui.surveyeditor.ui

class FormEditorValidationAndPreviewTest {

  @Test
  fun validation_compilesEachRuleKindToXPathAndSummary() {
    val num = EditorQuestionType.NUMBER
    val range = EditorValidation(min = "0", max = "120")
    assertEquals(". >= 0 and . <= 120", ValidationRules.constraintExpression(num, range))
    assertEquals("Must be between 0 and 120.", ValidationRules.message(num, range))
    assertEquals(
      ". <= 5.5",
      ValidationRules.constraintExpression(
        EditorQuestionType.NUMBER,
        EditorValidation(max = "5.5"),
      ),
    )

    val text = EditorValidation(min = "3", max = "40", pattern = TextPattern.DIGITS)
    assertEquals(
      "string-length(.) >= 3 and string-length(.) <= 40 and regex(., '^[0-9]+$')",
      ValidationRules.constraintExpression(EditorQuestionType.TEXT, text),
    )
    assertEquals(
      "Must be 3–40 characters long and contain only digits.",
      ValidationRules.message(EditorQuestionType.TEXT, text),
    )

    val date = EditorQuestionType.DATE
    assertEquals(
      ". <= today()",
      ValidationRules.constraintExpression(
        date,
        EditorValidation(dateRule = DateRule.NOT_IN_FUTURE),
      ),
    )
    assertEquals(
      ". >= date('2026-01-01') and . <= date('2026-12-31')",
      ValidationRules.constraintExpression(
        date,
        EditorValidation(dateRule = DateRule.BETWEEN, min = "2026-01-01", max = "2026-12-31"),
      ),
    )

    val multi = EditorQuestionType.SELECT_MULTIPLE
    val count = EditorValidation(min = "1")
    assertEquals("count-selected(.) >= 1", ValidationRules.constraintExpression(multi, count))
    assertEquals("Select at least 1 option.", ValidationRules.message(multi, count))

    // Types without rules and empty rules produce nothing.
    assertNull(ValidationRules.constraintExpression(EditorQuestionType.PHOTO, range))
    assertNull(ValidationRules.constraintExpression(num, EditorValidation()))
    // A custom message replaces the generated one.
    assertEquals(
      "Too many trees",
      ValidationRules.message(num, range.copy(message = " Too many trees ")),
    )
    assertEquals("Must be between 0 and 120.", ValidationRules.message(num, range))
  }

  @Test
  fun validation_badInputsAreValidatorIssues() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    fun issues(key: String) =
      FormEditorValidator.validate(state.ui.form)
        .filter { it.questionKey == key }
        .map { it.message.messageKey }

    state.questions.updateValidation("q4") { it.copy(min = "10", max = "2") }
    assertTrue(EditorIssueMessage.MIN_MORE_THAN_MAX in issues("q4"))
    state.questions.updateValidation("q4") { it.copy(min = "ten", max = "1e3") }
    assertTrue(EditorIssueMessage.MIN_NOT_NUMBER in issues("q4"))
    assertTrue(EditorIssueMessage.MAX_NOT_NUMBER in issues("q4"))
    assertNull(
      ValidationRules.constraintExpression(
        EditorQuestionType.NUMBER,
        state.ui.form.find("q4")!!.validation,
      )
    )

    state.questions.updateValidation("q7") {
      it.copy(pattern = TextPattern.CUSTOM, customPattern = "[a-")
    }
    assertTrue(EditorIssueMessage.CUSTOM_PATTERN_INVALID in issues("q7"))

    state.questions.updateValidation("q1") { it.copy(dateRule = DateRule.BETWEEN) }
    assertTrue(EditorIssueMessage.DATE_RANGE_MISSING in issues("q1"))
    state.questions.updateValidation("q1") { it.copy(min = "2026-12-31", max = "2026-01-01") }
    assertTrue(EditorIssueMessage.DATE_RANGE_REVERSED in issues("q1"))

    state.questions.updateValidation("q6") { it.copy(min = "5") }
    assertTrue(EditorIssueMessage.MIN_SELECTIONS_MORE_THAN_CHOICES in issues("q6"))

    // Clearing every setting removes the rule entirely.
    state.questions.updateValidation("q6") { EditorValidation() }
    assertNull(state.ui.form.find("q6")!!.validation)
  }

  @Test
  fun validation_changeTypeDropsRulesThatNoLongerApply() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    state.questions.updateValidation("q4") { it.copy(min = "0", max = "120") }
    state.questions.updateDecimalPlaces("q4", 2)
    assertEquals(EditorValidation(min = "0", max = "120"), state.ui.form.find("q4")!!.validation)
    assertEquals(2, state.ui.form.find("q4")!!.decimalPlaces)
    state.questions.changeType("q4", EditorQuestionType.TEXT)
    assertNull(state.ui.form.find("q4")!!.validation)
    assertEquals(0, state.ui.form.find("q4")!!.decimalPlaces)
  }

  @Test
  fun numberQuestion_decimalPlacesSwitchesBetweenIntAndDecimalInXForms() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    // 0 decimal places -> integer (type="int")
    assertEquals(0, state.ui.form.find("q4")!!.decimalPlaces)
    val intBind =
      state.ui.xformsXml.lines().first { "/data/shade_tree_count\"" in it && "<bind" in it }
    assertTrue("""type="int"""" in intBind, intBind)

    // > 0 decimal places -> decimal (type="decimal")
    state.questions.updateDecimalPlaces("q4", 3)
    assertEquals(3, state.ui.form.find("q4")!!.decimalPlaces)
    val decBind =
      state.ui.xformsXml.lines().first { "/data/shade_tree_count\"" in it && "<bind" in it }
    assertTrue("""type="decimal"""" in decBind, decBind)

    // Newly added NUMBER question defaults to MAX_DECIMAL_PLACES (9).
    state.questions.addQuestion(EditorQuestionType.NUMBER)
    val added = assertNotNull(state.ui.selectedQuestion)
    assertEquals(EditorQuestion.MAX_DECIMAL_PLACES, added.decimalPlaces)
  }

  @Test
  fun xforms_exportsEscapedConstraintAndMessage() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    state.questions.updateValidation("q4") {
      it.copy(min = "0", max = "120", message = "Count <= 120 & \"real\"")
    }
    val bind =
      state.ui.xformsXml.lines().first { "/data/shade_tree_count\"" in it && "<bind" in it }
    assertTrue("""constraint=". &gt;= 0 and . &lt;= 120"""" in bind, bind)
    assertTrue("""jr:constraintMsg="Count &lt;= 120 &amp; &quot;real&quot;"""" in bind, bind)

    // Without a custom message, the generated summary is exported.
    state.questions.updateValidation("q4") { it.copy(message = "") }
    assertTrue("""jr:constraintMsg="Must be between 0 and 120."""" in state.ui.xformsXml)
    // Questions without rules export no constraint.
    assertEquals(1, Regex("constraint=").findAll(state.ui.xformsXml).count())
  }

  @Test
  fun preview_enforcesNumberRangeConstraint() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    state.questions.updateValidation("q4") { it.copy(min = "0", max = "120") }
    state.preview.startPreview()
    assertNull(state.preview.uiState.value.previewError)
    val controller = assertNotNull(state.preview.previewController.value)
    val path = "/data/shade_tree_count"
    controller.updateString("/data/has_shade_trees", "yes")
    controller.jumpToField(path)

    controller.updateInt(path, 500)
    val error = controller.currentStepErrors.single()
    assertEquals(path, error.fieldPath)
    assertEquals("Must be between 0 and 120.", error.message)
    assertFalse(controller.nextStep())

    controller.updateInt(path, 50)
    assertTrue(controller.currentStepErrors.isEmpty())
    assertTrue(controller.nextStep())
  }

  @Test
  fun preview_enforcesDateTextAndSelectionConstraints() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    state.questions.updateValidation("q1") { it.copy(dateRule = DateRule.NOT_IN_FUTURE) }
    state.questions.updateValidation("q6") { it.copy(max = "2", message = "Pick up to two") }
    state.questions.updateValidation("q7") { it.copy(min = "5") }
    state.preview.startPreview()
    assertNull(state.preview.uiState.value.previewError)
    val controller = assertNotNull(state.preview.previewController.value)

    controller.jumpToField("/data/visit_date")
    controller.updateDate("/data/visit_date", 2999, 1, 1)
    assertEquals("Must not be in the future.", controller.currentStepErrors.single().message)
    controller.updateDate("/data/visit_date", 2000, 1, 1)
    assertTrue(controller.currentStepErrors.isEmpty())

    controller.jumpToField("/data/observed_issues")
    controller.updateMultiSelect("/data/observed_issues", listOf("pests", "disease", "erosion"))
    assertEquals("Pick up to two", controller.currentStepErrors.single().message)
    controller.updateMultiSelect("/data/observed_issues", listOf("pests"))
    assertTrue(controller.currentStepErrors.isEmpty())

    controller.jumpToField("/data/pest_notes")
    controller.updateString("/data/pest_notes", "ants")
    assertEquals(
      "Must be at least 5 characters long.",
      controller.currentStepErrors.single().message,
    )
    controller.updateString("/data/pest_notes", "aphids")
    assertTrue(controller.currentStepErrors.isEmpty())
  }

  @Test
  fun dates_convertBetweenIsoAndDatePickerUtcMillis() {
    assertEquals(0L, isoDateToUtcMillis("1970-01-01"))
    assertEquals(1_772_668_800_000L, isoDateToUtcMillis("2026-03-05"))
    assertEquals("2026-03-05", utcMillisToIsoDate(1_772_668_800_000L))
    // Any instant within the UTC day maps back to that day (no time-zone off-by-one).
    assertEquals("2026-03-05", utcMillisToIsoDate(1_772_668_800_000L + 86_399_999L))
    assertEquals("1969-12-31", utcMillisToIsoDate(-1L))
    assertEquals("2024-02-29", utcMillisToIsoDate(isoDateToUtcMillis("2024-02-29")!!))
    assertNull(isoDateToUtcMillis("2026-02-29"))
    assertNull(isoDateToUtcMillis("2026-13-01"))
    assertEquals("Mar 5, 2026", friendlyDate("2026-03-05"))
    assertEquals(
      "Must be on or after Jan 1, 2026.",
      ValidationRules.message(
        EditorQuestionType.DATE,
        EditorValidation(dateRule = DateRule.BETWEEN, min = "2026-01-01"),
      ),
    )
  }

  @Test
  fun availability_defaultsToMobileOnlyAndTogglesIndependently() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    assertEquals(FormAvailability.MOBILE, state.ui.form.availability)
    assertTrue(state.ui.isEnabledOnPreviewTarget)
    state.editor.selectPreviewTarget(FormPreviewTarget.WEB)
    assertFalse(state.ui.isEnabledOnPreviewTarget)
    state.editor.selectPreviewTarget(FormPreviewTarget.MOBILE)

    // Turning web on makes the form available on both platforms.
    state.editor.updateAvailability(state.ui.form.availability.withWeb(true))
    assertEquals(FormAvailability.BOTH, state.ui.form.availability)

    // Switching mobile off leaves web on; the mobile canvas now shows the banner.
    state.editor.updateAvailability(state.ui.form.availability.withMobile(false))
    assertEquals(FormAvailability.WEB, state.ui.form.availability)
    assertFalse(state.ui.isEnabledOnPreviewTarget)
    state.editor.selectPreviewTarget(FormPreviewTarget.WEB)
    assertTrue(state.ui.isEnabledOnPreviewTarget)

    // Both off is allowed (hidden everywhere); the banner's Enable restores the previewed one.
    state.editor.updateAvailability(state.ui.form.availability.withWeb(false))
    assertEquals(FormAvailability.NONE, state.ui.form.availability)
    assertFalse(state.ui.isEnabledOnPreviewTarget)
    state.editor.enableOnPreviewTarget()
    assertEquals(FormAvailability.WEB, state.ui.form.availability)

    assertEquals(FormAvailability.BOTH, FormAvailability.of(mobile = true, web = true))
    assertEquals(FormAvailability.MOBILE, FormAvailability.NONE.withMobile(true))
  }

  @Test
  fun previewTarget_defaultsToMobileAndToggles() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    assertEquals(FormPreviewTarget.MOBILE, state.ui.previewTarget)
    state.editor.selectPreviewTarget(FormPreviewTarget.WEB)
    assertEquals(FormPreviewTarget.WEB, state.ui.previewTarget)
    // The Preview overlay is driven by the same session regardless of target.
    state.preview.startPreview()
    assertNotNull(state.preview.previewController.value)
    state.preview.closePreview()
    assertEquals(FormPreviewTarget.WEB, state.ui.previewTarget)
  }

  @Test
  fun webCanvas_parsesCurrentFormAndMapsCardsToQuestions() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    state.preview.startPreview()
    val controller = assertNotNull(state.preview.previewController.value)
    val cardPaths =
      buildCompactFormItems(controller.steps).filterIsInstance<CompactFormItem.Question>().map {
        it.step.stepKey
      }

    // Every relevant editor question has a card, and each card maps back to its question.
    val firstKey = state.ui.form.questions.first().key
    val firstPath = assertNotNull(state.ui.pathOf(firstKey))
    assertTrue(firstPath in cardPaths)
    assertEquals(firstKey, state.ui.keyForPath(firstPath))
    assertNull(state.ui.keyForPath("/data/not_a_question"))

    // Edits are reflected after restarting the preview.
    state.editor.select(firstKey)
    state.questions.updateQuestion(firstKey) { it.copy(label = "Renamed question") }
    state.preview.restartPreview()
    val renamed = assertNotNull(state.preview.previewController.value)
    val card =
      buildCompactFormItems(renamed.steps).filterIsInstance<CompactFormItem.Question>().first {
        it.step.stepKey == firstPath
      }
    assertEquals("Renamed question", card.step.questionLabel)
  }
}
