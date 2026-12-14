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
package org.openforis.collectone.app.domain.validation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.exporter.xforms.EditorXFormsGenerator
import org.openforis.collectone.app.domain.importer.FormImport
import org.openforis.collectone.app.domain.model.editor.ComparisonOperator
import org.openforis.collectone.app.domain.model.editor.EditorChoice
import org.openforis.collectone.app.domain.model.editor.EditorFieldComparison
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorIssueMessage
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EditorRelevance
import org.openforis.collectone.app.domain.model.editor.EditorValidation
import org.openforis.collectone.app.domain.model.editor.RelevanceOperator
import org.openforis.collectone.app.domain.model.messageKey
import org.openforis.collectone.app.domain.validation.rules.ValidationRules
import org.openforis.collectone.core.forms.engine.FormSession
import org.openforis.collectone.core.forms.model.ValidationErrorKind

class ExtendedValidationRulesTest {
  /** [form] compiled to its form definition and imported back into the editor. */
  private fun reimport(form: EditorForm): EditorForm =
    FormImport.fromFormDefinition(EditorXFormsGenerator.compile(form), formId = "")
      .let(::assertNotNull)
      .form

  private fun q(
    key: String,
    name: String,
    type: EditorQuestionType,
    label: String = name,
    required: Boolean = false,
    validation: EditorValidation? = null,
    choices: List<EditorChoice> = emptyList(),
  ) =
    EditorQuestion(
      key = key,
      name = name,
      type = type,
      label = label,
      required = required,
      validation = validation,
      choices = choices,
    )

  @Test
  fun strictNumberBounds_compileRoundTripAndValidate() {
    val form =
      EditorForm(
        formId = "f_strict",
        title = "Strict Bounds",
        questions =
          listOf(
            q(
              "q1",
              "slope",
              EditorQuestionType.NUMBER,
              validation =
                EditorValidation(
                  min = "0",
                  max = "90",
                  minExclusive = true,
                  maxExclusive = true,
                ),
            )
          ),
      )

    val expr =
      ValidationRules.constraintExpression(
        EditorQuestionType.NUMBER,
        form.questions[0].validation,
        form,
        "q1",
      )
    assertEquals(". > 0 and . < 90", expr)
    assertEquals(
      "Must be greater than 0 and be less than 90.",
      ValidationRules.message(EditorQuestionType.NUMBER, form.questions[0].validation, form, "q1"),
    )

    val reimported = reimport(form)
    val reValidation = reimported.questions[0].validation
    assertNotNull(reValidation)
    assertEquals("0", reValidation.min)
    assertEquals("90", reValidation.max)
    assertTrue(reValidation.minExclusive)
    assertTrue(reValidation.maxExclusive)

    // Equal min/max with exclusive flag is flagged as invalid.
    val invalidQ =
      q(
        "q2",
        "bad",
        EditorQuestionType.NUMBER,
        validation = EditorValidation(min = "5", max = "5", minExclusive = true),
      )
    assertTrue(
      ValidationRules.issues(invalidQ).any { it.messageKey == EditorIssueMessage.MIN_MORE_THAN_MAX }
    )
  }

  @Test
  fun crossFieldComparison_compilesRoundTripsAndEnforcesInEngine() {
    val startDate = q("q1", "start_date", EditorQuestionType.DATE, label = "Start date")
    val endDate =
      q(
        "q2",
        "end_date",
        EditorQuestionType.DATE,
        label = "End date",
        validation =
          EditorValidation(
            comparison =
              EditorFieldComparison(
                operator = ComparisonOperator.GREATER_THAN_OR_EQUAL,
                targetQuestionKey = "q1",
              )
          ),
      )
    val form = EditorForm(formId = "f_cmp", title = "Dates", questions = listOf(startDate, endDate))

    val expr =
      ValidationRules.constraintExpression(endDate.type, endDate.validation, form, endDate.key)
    assertEquals(". >= /data/start_date", expr)
    assertEquals(
      "Must be at least Start date.",
      ValidationRules.message(endDate.type, endDate.validation, form, endDate.key),
    )

    // Round-trip through the compiled form definition.
    val reimported = reimport(form)
    val reEnd = reimported.questions[1]
    assertEquals(ComparisonOperator.GREATER_THAN_OR_EQUAL, reEnd.validation?.comparison?.operator)
    assertEquals(reimported.questions[0].key, reEnd.validation?.comparison?.targetQuestionKey)

    // Verify in FormEngine runtime.
    val session = FormSession(EditorXFormsGenerator.compile(form).proto)
    session.updateString("start_date", "2026-05-10")
    session.updateString("end_date", "2026-05-01")
    assertFalse(session.state.isValid)
    assertTrue(
      session.state.validationErrors.any { it.kind == ValidationErrorKind.CONSTRAINT_VIOLATED }
    )
    session.updateString("end_date", "2026-05-15")
    assertTrue(session.state.isValid)
  }

  @Test
  fun distanceCheck_compilesRoundTripsAndEnforcesInEngine() {
    val plotCenter = q("q1", "plot_center", EditorQuestionType.LOCATION, label = "Plot center")
    val treeLoc =
      q(
        "q2",
        "tree_loc",
        EditorQuestionType.LOCATION,
        label = "Tree location",
        validation =
          EditorValidation(
            min = "0",
            max = "50",
            distanceReferenceQuestionKey = "q1",
          ),
      )
    val form =
      EditorForm(formId = "f_dist", title = "Distance", questions = listOf(plotCenter, treeLoc))

    val expr =
      ValidationRules.constraintExpression(treeLoc.type, treeLoc.validation, form, treeLoc.key)
    assertEquals(
      "distance(., /data/plot_center) >= 0 and distance(., /data/plot_center) <= 50",
      expr,
    )
    assertEquals(
      "Must be between 0 and 50 meters from Plot center.",
      ValidationRules.message(treeLoc.type, treeLoc.validation, form, treeLoc.key),
    )

    // Round-trip through the compiled form definition.
    val reimported = reimport(form)
    val reTree = reimported.questions[1]
    assertEquals(reimported.questions[0].key, reTree.validation?.distanceReferenceQuestionKey)
    assertEquals("0", reTree.validation?.min)
    assertEquals("50", reTree.validation?.max)

    // Verify in FormEngine runtime: ~111m away fails, ~11m away passes.
    val session = FormSession(EditorXFormsGenerator.compile(form).proto)
    session.updateGeoPoint("plot_center", 0.0, 0.0)
    session.updateGeoPoint("tree_loc", 0.001, 0.0)
    assertFalse(session.state.isValid)
    assertTrue(
      session.state.validationErrors.any { it.kind == ValidationErrorKind.CONSTRAINT_VIOLATED }
    )
    session.updateGeoPoint("tree_loc", 0.0001, 0.0)
    assertTrue(session.state.isValid)
  }

  @Test
  fun customExpressionAndConditionalValidation_compileRoundTripAndEnforceInEngine() {
    val hasCover =
      q(
        "q1",
        "has_cover",
        EditorQuestionType.SELECT_ONE,
        choices = listOf(EditorChoice("yes", "Yes"), EditorChoice("no", "No")),
      )
    val forestPct = q("q2", "forest_pct", EditorQuestionType.NUMBER)
    val cropPct =
      q(
        "q3",
        "crop_pct",
        EditorQuestionType.NUMBER,
        validation =
          EditorValidation(
            customExpression = ". + /data/forest_pct <= 100",
            condition = EditorRelevance("q1", RelevanceOperator.EQUALS, "yes"),
            message = "Percentages cannot exceed 100.",
          ),
      )
    val form =
      EditorForm(
        formId = "f_custom",
        title = "Custom & Conditional",
        questions = listOf(hasCover, forestPct, cropPct),
      )

    val expr =
      ValidationRules.constraintExpression(cropPct.type, cropPct.validation, form, cropPct.key)
    assertEquals("not(/data/has_cover = 'yes') or (. + /data/forest_pct <= 100)", expr)

    // Round-trip through the compiled form definition.
    val reimported = reimport(form)
    val reCrop = reimported.questions[2]
    assertEquals(". + /data/forest_pct <= 100", reCrop.validation?.customExpression)
    assertEquals(reimported.questions[0].key, reCrop.validation?.condition?.sourceQuestionKey)
    assertEquals("yes", reCrop.validation?.condition?.value)
    assertEquals("Percentages cannot exceed 100.", reCrop.validation?.message)

    // Verify in FormEngine runtime: when has_cover = 'no', sum > 100 is allowed; when 'yes',
    // rejected.
    val session = FormSession(EditorXFormsGenerator.compile(form).proto)
    session.updateString("has_cover", "no")
    session.updateInt("forest_pct", 70)
    session.updateInt("crop_pct", 50)
    assertTrue(session.state.isValid)
    session.updateString("has_cover", "yes")
    assertFalse(session.state.isValid)
    assertTrue(
      session.state.validationErrors.any { it.kind == ValidationErrorKind.CONSTRAINT_VIOLATED }
    )

    // Invalid XPath syntax is caught by ValidationRules.issues.
    val badQ =
      q(
        "q_bad",
        "bad",
        EditorQuestionType.SELECT_ONE,
        validation = EditorValidation(customExpression = ". + ("),
      )
    assertTrue(
      ValidationRules.issues(badQ).any {
        it.messageKey == EditorIssueMessage.CUSTOM_EXPRESSION_INVALID
      }
    )
  }

  @Test
  fun conditionalRequiredExpression_importsAsNotRequiredWithNoteAndStillRunsInEngine() {
    val disturbed =
      q(
        "q1",
        "disturbed",
        EditorQuestionType.SELECT_ONE,
        choices = listOf(EditorChoice("yes", "Yes"), EditorChoice("no", "No")),
      )
    val cause = q("q2", "cause", EditorQuestionType.TEXT, required = true)
    val form =
      EditorForm(
        formId = "f_req",
        title = "Conditional Required",
        questions = listOf(disturbed, cause),
      )
    assertEquals("true()", EditorXFormsGenerator.requiredExpression(cause))

    // A form authored elsewhere, whose `required` is a condition on an earlier answer.
    val plain = EditorXFormsGenerator.compile(form).proto
    val conditional =
      plain.copy(
        model =
          plain.model?.copy(
            bindings =
              plain.model?.bindings.orEmpty().map {
                if (it.required_expression == "true()") {
                  it.copy(required_expression = "/data/disturbed = 'yes'")
                } else {
                  it
                }
              }
          )
      )
    assertTrue(conditional != plain)

    // The editor knows only required or not required: imported as not required, with a note.
    val imported = FormImport.fromFormDef(conditional, formId = "")
    assertFalse(imported.form.questions[1].required)
    assertTrue(
      imported.notes.any {
        it ==
          "\"cause\" is required only when \"/data/disturbed = 'yes'\"; imported as not required."
      }
    )
    assertTrue(FormImport.fromFormDef(plain, formId = "").notes.none { "required only when" in it })

    // The form engine still evaluates the original expression.
    val session = FormSession(conditional)
    session.updateString("disturbed", "no")
    assertTrue(session.state.isValid)
    session.updateString("disturbed", "yes")
    assertFalse(session.state.isValid)
    assertTrue(
      session.state.validationErrors.any { it.kind == ValidationErrorKind.REQUIRED_MISSING }
    )
  }

  @Test
  fun adaptToType_preservesCustomExpressionAndConditionAcrossEditableTypes() {
    val cond = EditorRelevance("q0", RelevanceOperator.IS_ANSWERED)
    val original =
      EditorValidation(
        min = "1",
        max = "10",
        customExpression = ". != 5",
        condition = cond,
        message = "No fives",
      )
    val adapted =
      ValidationRules.adaptToType(EditorQuestionType.NUMBER, EditorQuestionType.TEXT, original)
    assertNotNull(adapted)
    assertEquals("", adapted.min)
    assertEquals("", adapted.max)
    assertEquals(". != 5", adapted.customExpression)
    assertEquals(cond, adapted.condition)
    assertEquals("No fives", adapted.message)

    assertNull(
      ValidationRules.adaptToType(EditorQuestionType.NUMBER, EditorQuestionType.NOTE, original)
    )
  }
}
