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
package org.openforis.collectone.v2.web.ui.formeditor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.v2.app.data.seed.FormEditorSamples
import org.openforis.collectone.v2.app.domain.exporter.xforms.EditorXFormsGenerator
import org.openforis.collectone.v2.app.domain.importer.FormImport
import org.openforis.collectone.v2.app.domain.model.DomainMessage
import org.openforis.collectone.v2.app.domain.model.FormAvailability
import org.openforis.collectone.v2.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.v2.app.domain.model.editor.DateRule
import org.openforis.collectone.v2.app.domain.model.editor.DisplayLogicMessage
import org.openforis.collectone.v2.app.domain.model.editor.EditorChoiceImage
import org.openforis.collectone.v2.app.domain.model.editor.EditorDataset
import org.openforis.collectone.v2.app.domain.model.editor.EditorDatasetProperty
import org.openforis.collectone.v2.app.domain.model.editor.EditorDatasetRow
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorIssueMessage
import org.openforis.collectone.v2.app.domain.model.editor.EditorPropertyKind
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.editor.EditorRelevance
import org.openforis.collectone.v2.app.domain.model.editor.EditorSaveTo
import org.openforis.collectone.v2.app.domain.model.editor.EditorValidation
import org.openforis.collectone.v2.app.domain.model.editor.EntityIdSource
import org.openforis.collectone.v2.app.domain.model.editor.FlowEdge
import org.openforis.collectone.v2.app.domain.model.editor.FlowEdgeKind
import org.openforis.collectone.v2.app.domain.model.editor.FormFlowGraph
import org.openforis.collectone.v2.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.v2.app.domain.model.editor.GeometryCapture
import org.openforis.collectone.v2.app.domain.model.editor.MediaSource
import org.openforis.collectone.v2.app.domain.model.editor.RelevanceOperator
import org.openforis.collectone.v2.app.domain.model.editor.SaveToMode
import org.openforis.collectone.v2.app.domain.model.editor.TextPattern
import org.openforis.collectone.v2.app.domain.model.editor.friendlyDate
import org.openforis.collectone.v2.app.domain.model.editor.isoDateToUtcMillis
import org.openforis.collectone.v2.app.domain.model.editor.slugify
import org.openforis.collectone.v2.app.domain.model.editor.utcMillisToIsoDate
import org.openforis.collectone.v2.app.domain.model.hasGeometry
import org.openforis.collectone.v2.app.domain.model.message
import org.openforis.collectone.v2.app.domain.model.messageKey
import org.openforis.collectone.v2.app.domain.validation.FormEditorValidator
import org.openforis.collectone.v2.app.domain.validation.rules.ValidationRules
import org.openforis.collectone.v2.core.forms.serialization.XFormsXmlSerializer
import org.openforis.collectone.v2.core.forms.ui.FormRunnerViewModel
import org.openforis.collectone.v2.core.forms.ui.FormUiText
import org.openforis.collectone.v2.core.forms.ui.FormWizardStep
import org.openforis.collectone.v2.core.forms.ui.compact.CompactFormItem
import org.openforis.collectone.v2.core.forms.ui.compact.buildCompactFormItems
import org.openforis.collectone.v2.web.ui.surveyeditor.formEditorViewModel
import org.openforis.collectone.v2.web.ui.surveyeditor.ui

class FormEditorTest {

  private fun q(key: String, conditional: Boolean = false) =
    EditorQuestion(
      key = key,
      name = key,
      type = EditorQuestionType.TEXT,
      label = key,
      relevance = if (conditional) EditorRelevance("a", RelevanceOperator.IS_ANSWERED) else null,
    )

  @Test
  fun flowGraph_linearFormHasOnlyNextEdges() {
    val form = EditorForm("f", "F", listOf(q("a"), q("b"), q("c")))
    val edges = FormFlowGraph.edges(form)
    assertEquals(4, edges.size)
    assertTrue(edges.all { it.kind == FlowEdgeKind.NEXT && it.span == 1 })
    assertEquals(1L, FormFlowGraph.countPaths(form))
  }

  @Test
  fun flowGraph_conditionalQuestionsAddSkipEdgesAndPaths() {
    // a → (b?) → (c?) → d
    val form = EditorForm("f", "F", listOf(q("a"), q("b", true), q("c", true), q("d")))
    val edges = FormFlowGraph.edges(form).toSet()
    // From slot 1 (a): may show b, may show c, or skip both to d.
    assertTrue(FlowEdge(1, 2, FlowEdgeKind.CONDITIONAL) in edges)
    assertTrue(FlowEdge(1, 3, FlowEdgeKind.CONDITIONAL) in edges)
    assertTrue(FlowEdge(1, 4, FlowEdgeKind.SKIP) in edges)
    // From b: show c or skip to d.
    assertTrue(FlowEdge(2, 3, FlowEdgeKind.CONDITIONAL) in edges)
    assertTrue(FlowEdge(2, 4, FlowEdgeKind.SKIP) in edges)
    assertTrue(FlowEdge(3, 4, FlowEdgeKind.NEXT) in edges)
    assertEquals(4L, FormFlowGraph.countPaths(form))
  }

  @Test
  fun flowGraph_trailingConditionalCanSkipToEnd() {
    val form = EditorForm("f", "F", listOf(q("a"), q("b", true)))
    val edges = FormFlowGraph.edges(form).toSet()
    assertTrue(FlowEdge(1, 3, FlowEdgeKind.SKIP) in edges)
    assertEquals(2L, FormFlowGraph.countPaths(form))
  }

  @Test
  fun validator_flagsDuplicateNamesAndForwardDependencies() {
    val form =
      EditorForm(
        "f",
        "F",
        listOf(
          q("a").copy(relevance = EditorRelevance("b", RelevanceOperator.IS_ANSWERED)),
          q("b"),
          q("c").copy(name = "b"),
        ),
      )
    val issues = FormEditorValidator.validate(form)
    assertTrue(
      issues.any {
        it.questionKey == "a" &&
          it.message.messageKey == EditorIssueMessage.DISPLAY_LOGIC_SOURCE_LATER
      }
    )
    assertTrue(
      issues.any {
        it.questionKey == "c" && it.message == EditorIssueMessage.NAME_DUPLICATE.message("b")
      }
    )
  }

  @Test
  fun sampleForm_isValidAndParsesWithFormEngine() {
    val form = FormEditorSamples.shadeTreeVisit()
    assertEquals(emptyList(), FormEditorValidator.validate(form))
    val formDef = XFormsXmlSerializer.deserializeFormDef(EditorXFormsGenerator.toXml(form))
    assertEquals("Shade Tree Farm Visit", formDef.title)
  }

  @Test
  fun generatedXForms_relevanceDrivesPreviewSteps() {
    val form = FormEditorSamples.shadeTreeVisit()
    val controller =
      FormRunnerViewModel(
        formDef = XFormsXmlSerializer.deserializeFormDef(EditorXFormsGenerator.toXml(form))
      )
    fun stepKeys() =
      controller.steps.filterIsInstance<FormWizardStep.QuestionStep>().map {
        it.control.canonicalPath.substringAfterLast('/')
      }
    assertFalse("shade_tree_count" in stepKeys())
    controller.updateString("/data/has_shade_trees", "yes")
    assertTrue("shade_tree_count" in stepKeys())
    assertTrue("canopy_photo" in stepKeys())
    controller.updateString("/data/has_shade_trees", "no")
    assertFalse("shade_tree_count" in stepKeys())
  }

  @Test
  fun relevantExpression_escapesAndQuotesValues() {
    val form = FormEditorSamples.shadeTreeVisit()
    val pestNotes = form.questions.first { it.name == "pest_notes" }
    assertEquals(
      "selected(/data/observed_issues, 'pests')",
      EditorXFormsGenerator.relevantExpression(form, pestNotes),
    )
    val count = form.questions.first { it.name == "shade_tree_count" }
    assertEquals(
      "/data/has_shade_trees = 'yes'",
      EditorXFormsGenerator.relevantExpression(form, count),
    )
    assertNull(EditorXFormsGenerator.relevantExpression(form, form.questions.first()))
  }

  @Test
  fun state_addDeleteAndReorderQuestions() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    val initialSize = state.ui.form.questions.size
    state.editor.select("q3")
    state.questions.addQuestion(EditorQuestionType.SELECT_ONE)
    val added = assertNotNull(state.ui.selectedQuestion)
    assertEquals(3, state.ui.selectedIndex)
    assertEquals(initialSize + 1, state.ui.form.questions.size)
    assertEquals(2, added.choices.size)

    state.questions.moveQuestion(added.key, -1)
    assertEquals(2, state.ui.form.indexOf(added.key))

    state.questions.deleteQuestion(added.key)
    assertEquals(initialSize, state.ui.form.questions.size)
    assertEquals(-1, state.ui.form.indexOf(added.key))
  }

  @Test
  fun state_deletingSourceClearsDependentDisplayLogic() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    state.questions.deleteQuestion("q3") // has_shade_trees drives q4 and q5
    assertNull(state.ui.form.find("q4")?.relevance)
    assertNull(state.ui.form.find("q5")?.relevance)
    assertEquals(emptyList(), state.ui.issues)
  }

  @Test
  fun state_renamingChoiceValueUpdatesDependents() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    state.choices.updateChoiceLabel("q3", 0, "Yes, many")
    assertEquals("yes_many", state.ui.form.find("q3")!!.choices[0].value)
    assertEquals("yes_many", state.ui.form.find("q4")!!.relevance!!.value)
  }

  @Test
  fun state_previewStartsForValidForm() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    state.preview.startPreview()
    assertNotNull(state.preview.previewController.value)
    assertNull(state.preview.uiState.value.previewError)
    state.preview.closePreview()
    assertNull(state.preview.previewController.value)
  }

  @Test
  fun state_formSettingsSelectionClearsQuestionSelection() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    state.editor.select("q3")
    assertFalse(state.ui.isFormSettingsSelected)
    state.editor.selectFormSettings()
    assertTrue(state.ui.isFormSettingsSelected)
    assertNull(state.ui.selectedQuestion)
    state.editor.updateTitle("Renamed")
    assertEquals("Renamed", state.ui.form.title)
  }

  @Test
  fun state_setChoiceColorValidatesAndClears() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    state.choices.setChoiceColor("q3", 0, "#1a73e8")
    assertEquals("#1A73E8", state.ui.form.find("q3")!!.choices[0].colorHex)
    state.choices.setChoiceColor("q3", 0, "blue")
    assertEquals("#1A73E8", state.ui.form.find("q3")!!.choices[0].colorHex)
    state.choices.setChoiceColor("q3", 0, null)
    assertNull(state.ui.form.find("q3")!!.choices[0].colorHex)
  }

  @Test
  fun state_setChoiceImageEnforcesSizeLimit() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    val small = EditorChoiceImage("image/png", "iVBORw0KGgo=")
    assertTrue(state.choices.setChoiceImage("q3", 1, small))
    assertEquals(small, state.ui.form.find("q3")!!.choices[1].image)

    val tooBigBase64 = "A".repeat(EditorChoiceImage.MAX_BYTES / 3 * 4 + 8)
    val tooBig = EditorChoiceImage("image/png", tooBigBase64)
    assertFalse(state.choices.setChoiceImage("q3", 1, tooBig))
    assertFalse(state.choices.setChoiceImage("q3", 1, EditorChoiceImage("text/plain", "AAAA")))
    assertFalse(state.choices.setChoiceImage("q3", 9, small))
    assertEquals(small, state.ui.form.find("q3")!!.choices[1].image)

    assertTrue(state.choices.setChoiceImage("q3", 1, null))
    assertNull(state.ui.form.find("q3")!!.choices[1].image)
  }

  @Test
  fun state_labelEditsKeepChoiceImageAndColor() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    state.choices.setChoiceColor("q3", 0, "#1E8E3E")
    state.choices.setChoiceImage("q3", 0, EditorChoiceImage("image/png", "iVBORw0KGgo="))
    state.choices.updateChoiceLabel("q3", 0, "Yes, many")
    val choice = state.ui.form.find("q3")!!.choices[0]
    assertEquals("#1E8E3E", choice.colorHex)
    assertNotNull(choice.image)
  }

  private fun shadeTreeStep(controller: FormRunnerViewModel) =
    controller.steps.filterIsInstance<FormWizardStep.QuestionStep>().first {
      it.control.canonicalPath.endsWith("/has_shade_trees")
    }

  @Test
  fun xforms_choiceColorIsExportedAsSecondaryInstanceColumn() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    state.choices.setChoiceColor("q3", 0, "#1E8E3E")
    val xml = state.ui.xformsXml

    // pyxform shape: <instance id="list"><root><item><name/><label/><extra/></item></root>.
    assertTrue("""<instance id="has_shade_trees">""" in xml)
    assertTrue("<name>yes</name>" in xml)
    assertTrue("<label>Yes</label>" in xml)
    assertTrue("<color>#1E8E3E</color>" in xml)
    assertTrue("""<itemset nodeset="instance('has_shade_trees')/root/item">""" in xml)
    assertTrue("""<value ref="name"/>""" in xml)
    assertTrue("""<label ref="label"/>""" in xml)
    assertFalse("<itext>" in xml)
    // No Collect One-only attributes or namespaces: color exists only as instance data.
    assertFalse("color=" in xml)
    assertEquals(6, Regex("xmlns").findAll(xml).count())

    val formDef = XFormsXmlSerializer.deserializeFormDef(xml)
    assertTrue(formDef.model!!.secondary_instances.any { it.id == "has_shade_trees" })
    state.preview.startPreview()
    assertNull(state.preview.uiState.value.previewError)
    val options =
      shadeTreeStep(assertNotNull(state.preview.previewController.value)).control.options
    assertEquals(listOf("yes", "no"), options.map { it.value })
    assertEquals(listOf("Yes", "No"), options.map { it.label.text })
    assertEquals("#1E8E3E", options[0].properties["color"])
    assertNull(options[1].properties["color"])
  }

  @Test
  fun xforms_choiceImagesUseItextIdLikePyxform() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    state.choices.setChoiceImage("q3", 0, EditorChoiceImage("image/jpeg", "/9j/4AAQ"))
    val xml = state.ui.xformsXml

    assertTrue("<itextId>has_shade_trees-0</itextId>" in xml)
    assertTrue("<itextId>has_shade_trees-1</itextId>" in xml)
    assertTrue("""<text id="has_shade_trees-0">""" in xml)
    assertTrue("""<value form="image">jr://images/has_shade_trees-yes.jpg</value>""" in xml)
    assertTrue("""<label ref="jr:itext(itextId)"/>""" in xml)
    assertFalse("<label>Yes</label>" in xml)

    state.preview.startPreview()
    assertNull(state.preview.uiState.value.previewError)
    val options =
      shadeTreeStep(assertNotNull(state.preview.previewController.value)).control.options
    assertEquals(listOf("Yes", "No"), options.map { it.label.text })
    assertEquals("jr://images/has_shade_trees-yes.jpg", options[0].label.media?.image_uri)
    assertNull(options[1].label.media?.image_uri?.takeIf { it.isNotEmpty() })
  }

  @Test
  fun xforms_listsWithoutColorOrImageKeepInlineItems() {
    val form = FormEditorSamples.shadeTreeVisit()
    val before = EditorXFormsGenerator.toXml(form)
    assertFalse("<itemset" in before)
    assertFalse("<instance id=" in before)
    assertTrue("<item>" in before)

    // Coloring one list leaves every other list's inline items byte-for-byte unchanged.
    val state = formEditorViewModel(form)
    state.choices.setChoiceColor("q3", 0, "#1E8E3E")
    val after = state.ui.xformsXml
    fun bodyAfterQ3(xml: String) =
      xml.substringAfter("""<select1 ref="/data/has_shade_trees">""").substringAfter("</select1>")
    assertEquals(bodyAfterQ3(before), bodyAfterQ3(after))
  }

  @Test
  fun slugify_producesValidNames() {
    assertEquals("yes_many", slugify("Yes, many!"))
    assertEquals("_2nd_visit", slugify("2nd visit"))
    assertEquals("item", slugify("***"))
    assertTrue(FormEditorValidator.isValidName(slugify("Árbol grande")))
  }

  // Validation rules (Advanced section): XForms bind `constraint` + `jr:constraintMsg`.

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
  fun displayLogic_plainLanguageSummaryUsesLabels() {
    val form = FormEditorSamples.shadeTreeVisit()
    val q3 = form.find("q3")!!
    assertEquals(
      DisplayLogicMessage.SHOWN_IF.message(
        q3.label,
        DomainMessage.Label(RelevanceOperator.EQUALS),
        "Yes",
      ),
      form.relevanceSummary(form.find("q4")!!),
    )
    assertNull(form.relevanceSummary(q3))
  }

  @Test
  fun state_advancedExpansionPersistsAcrossSelection() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    assertFalse(state.ui.isAdvancedExpanded)
    state.editor.setAdvancedExpanded(true)
    state.editor.select("q5")
    assertTrue(state.ui.isAdvancedExpanded)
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

  private fun geometryQuestion(
    key: String,
    type: EditorQuestionType,
    capture: GeometryCapture = GeometryCapture.GPS_ONLY,
  ) = EditorQuestion(key = key, name = key, type = type, label = "Where is it?", capture = capture)

  @Test
  fun geometry_lineAndPolygonBindToGeotraceAndGeoshape() {
    val form =
      EditorForm(
        "f",
        "F",
        listOf(
          geometryQuestion("pt", EditorQuestionType.LOCATION),
          geometryQuestion("ln", EditorQuestionType.LINE),
          geometryQuestion("pg", EditorQuestionType.POLYGON),
        ),
      )
    val xml = EditorXFormsGenerator.toXml(form)
    assertTrue("""nodeset="/data/pt" type="geopoint"""" in xml)
    assertTrue("""nodeset="/data/ln" type="geotrace"""" in xml)
    assertTrue("""nodeset="/data/pg" type="geoshape"""" in xml)
    // GPS only is the default and adds no appearance, so existing output is unchanged.
    assertFalse("placement-map" in xml)
    assertTrue(
      EditorQuestionType.entries.filter { it.isGeometry }.all { it.bindType.startsWith("geo") }
    )
    assertTrue(form.hasGeometry)
    assertEquals("pt", form.primaryGeometryQuestion?.key)
    // The generated XForms load in the form engine.
    XFormsXmlSerializer.deserializeFormDef(xml)
  }

  @Test
  fun geometry_isGeometryDrivesHasGeometryAndRelevanceOperators() {
    val lineOnly =
      EditorForm("f", "F", listOf(q("a"), geometryQuestion("ln", EditorQuestionType.LINE)))
    assertTrue(lineOnly.hasGeometry)
    assertEquals("ln", lineOnly.primaryGeometryQuestion?.key)
    assertFalse(EditorForm("f", "F", listOf(q("a"))).hasGeometry)
    EditorQuestionType.entries
      .filter { it.isGeometry }
      .forEach {
        assertEquals(listOf(RelevanceOperator.IS_ANSWERED), RelevanceOperator.availableFor(it))
      }
  }

  @Test
  fun geometry_gpsOrMapCaptureEmitsPlacementMapAppearance() {
    val form =
      EditorForm(
        "f",
        "F",
        listOf(
          geometryQuestion("pt", EditorQuestionType.LOCATION, GeometryCapture.GPS_OR_MAP),
          geometryQuestion("pg", EditorQuestionType.POLYGON, GeometryCapture.GPS_OR_MAP),
        ),
      )
    val xml = EditorXFormsGenerator.toXml(form)
    assertTrue("""<input ref="/data/pt" appearance="placement-map">""" in xml)
    assertTrue("""<input ref="/data/pg" appearance="placement-map">""" in xml)
    XFormsXmlSerializer.deserializeFormDef(xml)
    // Capture is ignored for non-geometry types.
    val text = q("a").copy(capture = GeometryCapture.GPS_OR_MAP)
    assertFalse("placement-map" in EditorXFormsGenerator.toXml(EditorForm("f", "F", listOf(text))))
    assertNull(EditorXFormsGenerator.bodyAppearance(text))
  }

  @Test
  fun geometry_withoutGpsLockIsValidWhenAvailableOnWeb() {
    val mobileOnly =
      EditorForm(
        "f",
        "F",
        listOf(
          q("a"),
          geometryQuestion("pt", EditorQuestionType.LOCATION),
          geometryQuestion("ln", EditorQuestionType.LINE),
          geometryQuestion("pg", EditorQuestionType.POLYGON),
        ),
      )
    assertTrue(FormEditorValidator.validate(mobileOnly).isEmpty())

    val onWeb = mobileOnly.copy(availability = FormAvailability.BOTH)
    assertTrue(FormEditorValidator.validate(onWeb).isEmpty())

    val webOnly = mobileOnly.copy(availability = FormAvailability.WEB)
    assertTrue(FormEditorValidator.validate(webOnly).isEmpty())
  }

  @Test
  fun state_captureToggleRoundTripsWithoutWebError() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    val geometryKey = assertNotNull(state.ui.form.primaryGeometryQuestion).key
    assertTrue(state.ui.issues.isEmpty())

    state.editor.updateAvailability(state.ui.form.availability.withWeb(true))
    assertTrue(state.ui.issues.isEmpty())

    state.questions.updateCapture(geometryKey, GeometryCapture.GPS_OR_MAP)
    assertTrue(state.ui.issues.isEmpty())
    assertEquals(GeometryCapture.GPS_OR_MAP, state.ui.form.find(geometryKey)?.capture)
    assertTrue("placement-map" in state.ui.xformsXml)

    state.questions.updateCapture(geometryKey, GeometryCapture.GPS_ONLY)
    assertTrue(state.ui.issues.isEmpty())
  }

  @Test
  fun state_changeTypeBetweenGeometryTypesKeepsGeometryMapping() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    val key = assertNotNull(state.ui.form.primaryGeometryQuestion).key
    state.questions.changeType(key, EditorQuestionType.POLYGON)
    assertEquals(EditorQuestionType.POLYGON, state.ui.form.find(key)?.type)
    assertEquals(key, state.ui.form.primaryGeometryQuestion?.key)
    assertTrue("geoshape" in state.ui.xformsXml)
  }

  private fun mediaQuestion(
    key: String,
    type: EditorQuestionType,
    source: MediaSource = MediaSource.CAPTURE_OR_UPLOAD,
  ) = EditorQuestion(key = key, name = key, type = type, label = "Show it", mediaSource = source)

  @Test
  fun media_photoVideoAndAudioBindToBinaryUploads() {
    val form =
      EditorForm(
        "f",
        "F",
        listOf(
          mediaQuestion("ph", EditorQuestionType.PHOTO),
          mediaQuestion("vd", EditorQuestionType.VIDEO),
          mediaQuestion("au", EditorQuestionType.AUDIO),
        ),
      )
    val xml = EditorXFormsGenerator.toXml(form)
    assertTrue("""nodeset="/data/ph" type="binary"""" in xml)
    assertTrue("""nodeset="/data/vd" type="binary"""" in xml)
    assertTrue("""nodeset="/data/au" type="binary"""" in xml)
    assertTrue("""<upload ref="/data/ph" mediatype="image/*">""" in xml)
    assertTrue("""<upload ref="/data/vd" mediatype="video/*">""" in xml)
    assertTrue("""<upload ref="/data/au" mediatype="audio/*">""" in xml)
    // Capture or upload is the ODK default and adds no appearance, so existing output is unchanged.
    assertFalse("appearance" in xml)
    assertEquals(
      setOf(EditorQuestionType.PHOTO, EditorQuestionType.VIDEO, EditorQuestionType.AUDIO),
      EditorQuestionType.entries.filter { it.isMedia }.toSet(),
    )
    assertTrue(EditorQuestionType.entries.filter { it.isMedia }.all { it.bindType == "binary" })
    XFormsXmlSerializer.deserializeFormDef(xml)
  }

  @Test
  fun media_captureOnlyEmitsNewAppearance() {
    val form =
      EditorForm(
        "f",
        "F",
        listOf(
          mediaQuestion("ph", EditorQuestionType.PHOTO, MediaSource.CAPTURE_ONLY),
          mediaQuestion("vd", EditorQuestionType.VIDEO, MediaSource.CAPTURE_ONLY),
          mediaQuestion("au", EditorQuestionType.AUDIO),
        ),
      )
    val xml = EditorXFormsGenerator.toXml(form)
    assertTrue("""<upload ref="/data/ph" appearance="new" mediatype="image/*">""" in xml)
    assertTrue("""<upload ref="/data/vd" appearance="new" mediatype="video/*">""" in xml)
    assertTrue("""<upload ref="/data/au" mediatype="audio/*">""" in xml)
    XFormsXmlSerializer.deserializeFormDef(xml)
    // Media source is ignored for non-media types.
    val text = q("a").copy(mediaSource = MediaSource.CAPTURE_ONLY)
    assertNull(EditorXFormsGenerator.bodyAppearance(text))
    assertFalse("appearance" in EditorXFormsGenerator.toXml(EditorForm("f", "F", listOf(text))))
  }

  @Test
  fun media_captureOnlyVideoRendersInPreview() {
    val state =
      formEditorViewModel(
        EditorForm(
          "f",
          "F",
          listOf(q("a"), mediaQuestion("vd", EditorQuestionType.VIDEO, MediaSource.CAPTURE_ONLY)),
        )
      )
    assertTrue(state.ui.issues.isEmpty())
    state.preview.startPreview()
    val controller = assertNotNull(state.preview.previewController.value)
    val path = assertNotNull(state.ui.pathOf("vd"))
    assertTrue(
      buildCompactFormItems(controller.steps).filterIsInstance<CompactFormItem.Question>().any {
        it.step.stepKey == path
      }
    )
  }

  @Test
  fun state_changeTypeKeepsMediaSourceOnlyBetweenMediaTypes() {
    val state =
      formEditorViewModel(
        EditorForm("f", "F", listOf(mediaQuestion("m", EditorQuestionType.PHOTO)))
      )
    state.questions.updateMediaSource("m", MediaSource.CAPTURE_ONLY)
    assertTrue("""appearance="new"""" in state.ui.xformsXml)

    state.questions.changeType("m", EditorQuestionType.VIDEO)
    assertEquals(MediaSource.CAPTURE_ONLY, state.ui.form.find("m")?.mediaSource)
    assertTrue("""mediatype="video/*"""" in state.ui.xformsXml)
    assertTrue("""appearance="new"""" in state.ui.xformsXml)

    state.questions.changeType("m", EditorQuestionType.TEXT)
    assertEquals(MediaSource.CAPTURE_OR_UPLOAD, state.ui.form.find("m")?.mediaSource)
    assertFalse("appearance" in state.ui.xformsXml)
  }

  @Test
  fun choiceSource_switchesBetweenManualAndDatasetAndExportsItemset() {
    val plotsDataset =
      EditorDataset(
        id = "sample_plots",
        displayName = "Sample plots",
        isMapLayer = true,
        keyProperty = "plot_id",
        labelProperty = "plot_name",
        properties =
          listOf(
            EditorDatasetProperty("plot_id", "Plot ID", EditorPropertyKind.TEXT),
            EditorDatasetProperty("plot_name", "Plot name", EditorPropertyKind.TEXT),
          ),
        rows =
          listOf(
            EditorDatasetRow("P-01", "Plot 01 — Ridge"),
            EditorDatasetRow("P-02", "Plot 02 — Valley"),
          ),
      )
    val speciesDataset =
      EditorDataset(
        id = "tree_species",
        displayName = "Tree species",
        isMapLayer = false,
        keyProperty = "code",
        labelProperty = "common_name",
        properties =
          listOf(
            EditorDatasetProperty("code", "Code", EditorPropertyKind.TEXT),
            EditorDatasetProperty("common_name", "Common name", EditorPropertyKind.TEXT),
          ),
        rows =
          listOf(
            EditorDatasetRow("grevillea", "Silky oak"),
            EditorDatasetRow("cordia", "Cordia"),
          ),
      )
    val state =
      formEditorViewModel(
        form = FormEditorSamples.shadeTreeVisit(),
        datasets = listOf(plotsDataset, speciesDataset),
      )

    // Switch q3 (SELECT_ONE) to Map layer and q6 (SELECT_MULTIPLE) to Data table.
    state.choices.setChoiceSource("q3", ChoiceSource.MAP_LAYER)
    assertEquals(ChoiceSource.MAP_LAYER, state.ui.form.find("q3")?.choiceSource)
    assertEquals("sample_plots", state.ui.form.find("q3")?.choiceDatasetId)
    assertEquals(listOf(plotsDataset), state.ui.choiceDatasetsFor(ChoiceSource.MAP_LAYER))

    state.choices.setChoiceSource("q6", ChoiceSource.DATA_TABLE)
    assertEquals(ChoiceSource.DATA_TABLE, state.ui.form.find("q6")?.choiceSource)
    assertEquals("tree_species", state.ui.form.find("q6")?.choiceDatasetId)
    assertEquals(listOf(speciesDataset), state.ui.choiceDatasetsFor(ChoiceSource.DATA_TABLE))

    // Exported XML has external secondary instances and itemset controls.
    val xml = state.ui.xformsXml
    assertTrue("""<instance id="sample_plots" src="jr://file-csv/sample_plots.csv"/>""" in xml, xml)
    assertTrue("""<instance id="tree_species" src="jr://file-csv/tree_species.csv"/>""" in xml, xml)
    assertTrue("""<itemset nodeset="instance('sample_plots')/root/item">""" in xml, xml)
    assertTrue("""<itemset nodeset="instance('tree_species')/root/item">""" in xml, xml)

    // Preview XML embeds dataset rows so the form engine can evaluate itemset options.
    state.preview.startPreview()
    assertNull(state.preview.uiState.value.previewError)
    assertNotNull(state.preview.previewController.value)

    // Renaming a dataset updates choiceDatasetId on questions referencing it.
    state.saveTo.renameTargetDataset("tree_species", "shade_species")
    assertEquals("shade_species", state.ui.form.find("q6")?.choiceDatasetId)

    // Switching back to manual clears choiceDatasetId.
    state.choices.setChoiceSource("q3", ChoiceSource.MANUAL)
    assertEquals(ChoiceSource.MANUAL, state.ui.form.find("q3")?.choiceSource)
    assertNull(state.ui.form.find("q3")?.choiceDatasetId)
  }

  @Test
  fun allowAddEntity_emitsAppearanceAndValidatesDatasetCreationForm() {
    val unlinkedDataset =
      EditorDataset(
        id = "tree_species",
        displayName = "Tree species",
        isMapLayer = false,
        keyProperty = "code",
        labelProperty = "common_name",
        properties = emptyList(),
        rows = listOf(EditorDatasetRow("grevillea", "Silky oak")),
        key = "d_species",
        linkedFormKey = null,
      )
    val linkedDataset =
      unlinkedDataset.copy(
        linkedFormKey = "f_species",
        linkedFormTitle = "Tree species form",
      )
    val generatedPlots =
      EditorDataset(
        id = "sample_plots",
        displayName = "Sample plots",
        isMapLayer = true,
        keyProperty = "plot_id",
        labelProperty = "plot_id",
        properties = emptyList(),
        key = "d_plots",
        isGenerated = true,
      )

    // With a dataset that has a creation form, allowAddEntity is valid and emits
    // appearance="add-entity".
    val state =
      formEditorViewModel(
        form = FormEditorSamples.shadeTreeVisit(),
        datasets = listOf(linkedDataset, generatedPlots),
      )
    state.choices.setChoiceSource("q3", ChoiceSource.DATA_TABLE)
    state.choices.setAllowAddEntity("q3", true)
    assertTrue(state.ui.form.find("q3")?.allowAddEntity == true)
    assertTrue(state.ui.issues.isEmpty())
    assertTrue(
      """<select1 ref="/data/has_shade_trees" appearance="add-entity">""" in state.ui.xformsXml
    )

    // Switching to a generated dataset clears allowAddEntity; if forced on, validator reports an
    // issue.
    state.choices.setChoiceSource("q3", ChoiceSource.MAP_LAYER)
    assertEquals(false, state.ui.form.find("q3")?.allowAddEntity)
    state.choices.setAllowAddEntity("q3", true)
    assertTrue(
      state.ui.issues.any {
        it.questionKey == "q3" &&
          it.message.messageKey == EditorIssueMessage.CHOICE_DATASET_GENERATED
      }
    )

    // If the dataset has no creation form, validator reports an issue.
    val unlinkedForm =
      state.ui.form.copy(
        questions =
          state.ui.form.questions.map {
            if (it.key == "q3") {
              it.copy(
                choiceSource = ChoiceSource.DATA_TABLE,
                choiceDatasetId = "tree_species",
                allowAddEntity = true,
              )
            } else {
              it
            }
          }
      )
    val unlinkedIssues = FormEditorValidator.validate(unlinkedForm, listOf(unlinkedDataset))
    assertTrue(
      unlinkedIssues.any {
        it.questionKey == "q3" &&
          it.message.messageKey == EditorIssueMessage.CHOICE_DATASET_NO_CREATION_FORM_DATA_TABLE
      }
    )

    // Switching back to Manual list clears allowAddEntity.
    state.choices.setChoiceSource("q3", ChoiceSource.MANUAL)
    assertEquals(false, state.ui.form.find("q3")?.allowAddEntity)
  }

  @Test
  fun state_updateCtaLabelOverridesButtonLabelAndFallsBackToTitleWhenBlank() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    assertEquals("", state.ui.form.ctaLabel)
    assertEquals("Shade Tree Farm Visit", state.ui.form.effectiveCtaLabel)

    state.editor.updateCtaLabel("Record shade visit")
    assertEquals("Record shade visit", state.ui.form.ctaLabel)
    assertEquals("Record shade visit", state.ui.form.effectiveCtaLabel)

    state.editor.updateTitle("Updated Shade Tree Visit")
    assertEquals("Record shade visit", state.ui.form.effectiveCtaLabel)

    state.editor.updateCtaLabel("   ")
    assertEquals("Updated Shade Tree Visit", state.ui.form.effectiveCtaLabel)
  }

  @Test
  fun undoRedo_rewindsAndReplaysFormMutationsAndSelection_andClearsRedoOnNewEdit() {
    val initialForm = FormEditorSamples.shadeTreeVisit()
    val state = formEditorViewModel(initialForm)
    assertFalse(state.ui.canUndo)
    assertFalse(state.ui.canRedo)
    assertTrue(state.ui.undoStack.isEmpty())
    assertTrue(state.ui.redoStack.isEmpty())

    // 1. Update form title.
    state.editor.updateTitle("Renamed Form")
    assertTrue(state.ui.canUndo)
    assertFalse(state.ui.canRedo)
    assertEquals(1, state.ui.undoStack.size)
    assertEquals("Renamed Form", state.ui.form.title)

    // 2. Add a question (changes selection to the newly added question).
    val selectedBeforeAdd = state.ui.selectedKey
    state.questions.addQuestion(EditorQuestionType.NUMBER)
    val addedKey = assertNotNull(state.ui.selectedKey)
    assertEquals(initialForm.questions.size + 1, state.ui.form.questions.size)
    assertEquals(2, state.ui.undoStack.size)

    // 3. Change question type (atomic single mutation).
    state.questions.changeType(addedKey, EditorQuestionType.TEXT)
    assertEquals(EditorQuestionType.TEXT, state.ui.form.find(addedKey)?.type)
    assertEquals(3, state.ui.undoStack.size)

    // Undo step 3 (changeType): restores NUMBER type.
    state.editor.undo()
    assertEquals(EditorQuestionType.NUMBER, state.ui.form.find(addedKey)?.type)
    assertEquals(2, state.ui.undoStack.size)
    assertEquals(1, state.ui.redoStack.size)
    assertTrue(state.ui.canUndo)
    assertTrue(state.ui.canRedo)

    // Undo step 2 (addQuestion): removes added question and restores previous selection.
    state.editor.undo()
    assertEquals(initialForm.questions.size, state.ui.form.questions.size)
    assertEquals(selectedBeforeAdd, state.ui.selectedKey)
    assertEquals(1, state.ui.undoStack.size)
    assertEquals(2, state.ui.redoStack.size)

    // Undo step 1 (updateTitle): restores initial form.
    state.editor.undo()
    assertEquals(initialForm, state.ui.form)
    assertFalse(state.ui.canUndo)
    assertTrue(state.ui.canRedo)
    assertEquals(3, state.ui.redoStack.size)

    // Replay step 1 and step 2.
    state.editor.redo()
    assertEquals("Renamed Form", state.ui.form.title)
    state.editor.redo()
    assertEquals(initialForm.questions.size + 1, state.ui.form.questions.size)
    assertEquals(addedKey, state.ui.selectedKey)
    assertEquals(EditorQuestionType.NUMBER, state.ui.form.find(addedKey)?.type)
    assertTrue(state.ui.canRedo)

    // Making a new edit after undo clears the remaining redo stack.
    state.editor.updateCtaLabel("Fresh CTA")
    assertFalse(state.ui.canRedo)
    assertTrue(state.ui.redoStack.isEmpty())
    assertEquals("Fresh CTA", state.ui.form.ctaLabel)
  }

  @Test
  fun multiLanguageEditing_updatesTranslationsPreservesDefaultAndSyncsPreviewController() {
    val state =
      formEditorViewModel(
        form = FormEditorSamples.shadeTreeVisit(),
        library =
          org.openforis.collectone.v2.web.ui.formeditor.FormLibraryContext(
            language = "en",
            supportedLanguages = listOf("en", "es"),
          ),
      )
    assertEquals("en", state.ui.defaultLanguage)
    assertEquals("en", state.ui.activeLanguage)
    assertTrue(state.ui.isDefaultLanguageSelected)

    // Switch to Spanish ("es") and translate Q1/Q2 labels/hints and Q3 label + choice labels.
    state.editor.selectLanguage("es")
    assertEquals("es", state.ui.activeLanguage)
    assertFalse(state.ui.isDefaultLanguageSelected)

    state.questions.updateQuestionLabel("q1", "Fecha de visita")
    state.questions.updateQuestionLabel("q2", "Registre la ubicación de la finca")
    state.questions.updateQuestionHint("q2", "Párese cerca del centro de la parcela.")
    state.questions.updateQuestionLabel("q3", "¿Hay árboles de sombra en la parcela?")
    state.choices.updateChoiceLabel("q3", 0, "Sí")
    state.choices.updateChoiceLabel("q3", 1, "No")

    val q1 = assertNotNull(state.ui.form.find("q1"))
    assertEquals("Visit date", q1.label)
    assertEquals("Fecha de visita", q1.labelIn("es", "en"))

    val q2 = assertNotNull(state.ui.form.find("q2"))
    assertEquals("Farm location", q2.label)
    assertEquals("Registre la ubicación de la finca", q2.labelIn("es", "en"))
    assertEquals("Stand near the center of the plot.", q2.hint)
    assertEquals("Párese cerca del centro de la parcela.", q2.hintIn("es", "en"))

    val q3 = assertNotNull(state.ui.form.find("q3"))
    assertEquals("Are shade trees present?", q3.label)
    assertEquals("¿Hay árboles de sombra en la parcela?", q3.labelIn("es", "en"))
    // Choice value and dependent relevance on q4 remain unchanged when translating choice labels.
    assertEquals("yes", q3.choices[0].value)
    assertEquals("Yes", q3.choices[0].label)
    assertEquals("Sí", q3.choices[0].labelIn("es", "en"))
    assertEquals("yes", state.ui.form.find("q4")?.relevance?.value)

    // Generated XForms XML includes <itext> with both en (default) and es translations.
    assertTrue("<itext>" in state.ui.xformsXml)
    assertTrue("""<translation lang="en" default="true()">""" in state.ui.xformsXml)
    assertTrue("""<translation lang="es">""" in state.ui.xformsXml)
    assertTrue("Registre la ubicación de la finca" in state.ui.xformsXml)
    assertTrue("¿Hay árboles de sombra en la parcela?" in state.ui.xformsXml)

    // Starting preview while "es" is selected initializes the preview controller to "es" and
    // switching back to "en" updates the preview controller's activeLanguage live.
    state.preview.startPreview()
    val controller = assertNotNull(state.preview.previewController.value)
    assertEquals("es", controller.formState.activeLanguage)
    assertEquals(FormUiText.Verbatim("Fecha de visita"), controller.steps.first().title)

    state.editor.selectLanguage("en")
    assertEquals("en", controller.formState.activeLanguage)
    assertEquals(FormUiText.Verbatim("Visit date"), controller.steps.first().title)
  }

  private fun sampleMapLayerDataset(id: String = "sample_plots") =
    EditorDataset(
      id = id,
      displayName = "Sample plots",
      isMapLayer = true,
      keyProperty = "id",
      labelProperty = "id",
      properties =
        listOf(
          EditorDatasetProperty("id", "ID", EditorPropertyKind.TEXT),
          EditorDatasetProperty("visit_date", "Visit date", EditorPropertyKind.DATE),
        ),
    )

  private fun sampleDataTableDataset(id: String = "farmers") =
    EditorDataset(
      id = id,
      displayName = "Farmers",
      isMapLayer = false,
      keyProperty = "id",
      labelProperty = "id",
      properties = listOf(EditorDatasetProperty("id", "ID", EditorPropertyKind.TEXT)),
    )

  @Test
  fun openInGoogleEarth_requiresWebAndSelectedMapFeatureUpdate_andAutoClearsWithUndo() {
    val mapLayer = sampleMapLayerDataset()
    val dataTable = sampleDataTableDataset()
    val state =
      formEditorViewModel(
        form =
          EditorForm(
            formId = "f1",
            title = "Plot survey",
            questions = listOf(q("q1")),
            availability = FormAvailability.MOBILE,
          ),
        datasets = listOf(mapLayer, dataTable),
      )
    assertFalse(state.ui.canOpenInGoogleEarth)
    assertFalse(state.ui.form.openInGoogleEarth)

    // Cannot enable while web availability is off or while form is in SaveToMode.CREATE.
    state.editor.updateOpenInGoogleEarth(true)
    assertFalse(state.ui.form.openInGoogleEarth)
    state.editor.updateAvailability(FormAvailability.BOTH)
    assertFalse(state.ui.canOpenInGoogleEarth)
    state.editor.updateOpenInGoogleEarth(true)
    assertFalse(state.ui.form.openInGoogleEarth)

    // Switching to SaveToMode.UPDATE picks mapLayer with SELECTED_FEATURE -> now eligible.
    state.saveTo.setSaveToMode(SaveToMode.UPDATE)
    assertTrue(state.ui.canOpenInGoogleEarth)
    state.editor.updateOpenInGoogleEarth(true)
    assertTrue(state.ui.form.openInGoogleEarth)

    // Turning web availability off clears Open in Google Earth; undo restores both.
    state.editor.updateAvailability(FormAvailability.MOBILE)
    assertFalse(state.ui.form.openInGoogleEarth)
    state.editor.undo()
    assertEquals(FormAvailability.BOTH, state.ui.form.availability)
    assertTrue(state.ui.form.openInGoogleEarth)

    // Switching lookup to QUESTION clears Open in Google Earth; undo restores both.
    state.saveTo.setIdSource(EntityIdSource.QUESTION)
    assertFalse(state.ui.canOpenInGoogleEarth)
    assertTrue(state.ui.updatesMapLayerByQuestion)
    assertFalse(state.ui.form.openInGoogleEarth)
    state.editor.undo()
    assertEquals(EntityIdSource.SELECTED_FEATURE, state.ui.form.saveTo.idSource)
    assertTrue(state.ui.form.openInGoogleEarth)

    // Retargeting from a Map layer to a Data table clears Open in Google Earth; undo restores both.
    state.saveTo.setTargetDataset(dataTable.id)
    assertFalse(state.ui.canOpenInGoogleEarth)
    assertFalse(state.ui.updatesMapLayerByQuestion)
    assertFalse(state.ui.form.openInGoogleEarth)
    state.editor.undo()
    assertEquals(mapLayer.id, state.ui.form.saveTo.targetDatasetId)
    assertTrue(state.ui.form.openInGoogleEarth)

    // Switching back to SaveToMode.CREATE clears Open in Google Earth; undo restores both.
    state.saveTo.setSaveToMode(SaveToMode.CREATE)
    assertFalse(state.ui.canOpenInGoogleEarth)
    assertFalse(state.ui.form.openInGoogleEarth)
    state.editor.undo()
    assertEquals(SaveToMode.UPDATE, state.ui.form.saveTo.mode)
    assertTrue(state.ui.form.openInGoogleEarth)
  }

  @Test
  fun openInGoogleEarth_flagsGeometryAndMediaQuestionsUntilResolvedOrDisabled() {
    val mapLayer = sampleMapLayerDataset()
    val state =
      formEditorViewModel(
        form =
          FormEditorSamples.shadeTreeVisit()
            .copy(
              saveTo =
                EditorSaveTo(
                  mode = SaveToMode.UPDATE,
                  targetDatasetId = mapLayer.id,
                  mappings =
                    listOf(
                      org.openforis.collectone.v2.app.domain.model.editor.EditorFieldMapping(
                        "q1",
                        "visit_date",
                      )
                    ),
                )
            ),
        datasets = listOf(mapLayer),
      )
    state.editor.updateAvailability(FormAvailability.BOTH)
    assertTrue(state.ui.issues.isEmpty())
    assertTrue(state.ui.googleEarthIncompatibleQuestions.isEmpty())

    // Enabling Open in Google Earth flags q2 (LOCATION) and q5 (PHOTO).
    state.editor.updateOpenInGoogleEarth(true)
    assertEquals(listOf("q2", "q5"), state.ui.googleEarthIncompatibleQuestions.map { it.key })
    assertEquals(
      listOf(EditorIssueMessage.GOOGLE_EARTH_INCOMPATIBLE_QUESTION),
      state.ui.issuesFor("q2").map { it.message.messageKey },
    )
    assertEquals(
      listOf(EditorIssueMessage.GOOGLE_EARTH_INCOMPATIBLE_QUESTION),
      state.ui.issuesFor("q5").map { it.message.messageKey },
    )
    assertTrue(state.ui.issuesFor("q1").isEmpty())

    // Changing q5 from PHOTO to TEXT clears its Google Earth incompatibility issue.
    state.questions.changeType("q5", EditorQuestionType.TEXT)
    assertEquals(listOf("q2"), state.ui.googleEarthIncompatibleQuestions.map { it.key })
    assertTrue(state.ui.issuesFor("q5").isEmpty())

    // Turning off Open in Google Earth clears the remaining Google Earth incompatibility issues.
    state.editor.updateOpenInGoogleEarth(false)
    assertTrue(state.ui.googleEarthIncompatibleQuestions.isEmpty())
    assertTrue(state.ui.issues.isEmpty())
  }

  @Test
  fun deleteQuestion_flagsQuestionAsDeletedPreservesSchemaAndHidesFromCompiledView() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    state.questions.deleteQuestion("q3") // has_shade_trees

    assertNull(state.ui.form.find("q3"))
    val deleted = state.ui.form.deletedQuestions.single()
    assertEquals("q3", deleted.key)
    assertEquals("has_shade_trees", deleted.name)
    assertTrue(deleted.isDeleted)

    val compiled = EditorXFormsGenerator.compile(state.ui.form)
    val xml = XFormsXmlSerializer.serializeFormDef(compiled.proto)
    // Omitted from active view components so collectors no longer see it after sync, while
    // preserved in the primary instance and bindings with collectone:deleted="true".
    assertTrue(xml.contains("<has_shade_trees/>"))
    assertTrue(xml.contains("nodeset=\"/data/has_shade_trees\""))
    assertTrue(xml.contains("collectone:deleted=\"true\""))
    assertFalse(xml.contains("ref=\"/data/has_shade_trees\""))

    // Round-tripping back from FormDefinition restores deletedQuestions with isDeleted = true.
    val reimported = assertNotNull(FormImport.fromFormDefinition(compiled)).form
    assertTrue(reimported.questions.none { it.name == "has_shade_trees" })
    val reimportedDeleted = reimported.deletedQuestions.single { it.name == "has_shade_trees" }
    assertTrue(reimportedDeleted.isDeleted)
    assertEquals("Are shade trees present?", reimportedDeleted.label)

    // Adding a question, deleting it, and adding another of the same type avoids colliding with
    // the deleted question's column name.
    state.questions.addQuestion(EditorQuestionType.TEXT)
    val firstTextKey = assertNotNull(state.ui.selectedKey)
    assertEquals("text", state.ui.form.find(firstTextKey)?.name)
    state.questions.deleteQuestion(firstTextKey)
    state.questions.addQuestion(EditorQuestionType.TEXT)
    val secondTextKey = assertNotNull(state.ui.selectedKey)
    assertEquals("text_2", state.ui.form.find(secondTextKey)?.name)
  }

  @Test
  fun questionTypeAvailability_disablesIncompatibleTypesForEnabledVariants() {
    val state =
      formEditorViewModel(
        form = FormEditorSamples.shadeTreeVisit(),
        datasets = listOf(sampleMapLayerDataset()),
      )

    // Mobile-only: every question type is available.
    assertEquals(
      EditorQuestionType.entries.toSet(),
      EditorQuestionType.entries.filter(state.ui::isQuestionTypeAvailable).toSet(),
    )

    // Web enabled (without Google Earth): all question types, including geometry, remain available.
    state.editor.updateAvailability(FormAvailability.BOTH)
    assertEquals(
      EditorQuestionType.entries.toSet(),
      EditorQuestionType.entries.filter(state.ui::isQuestionTypeAvailable).toSet(),
    )

    // Web + Google Earth enabled: both geometry and media types are unavailable.
    state.saveTo.setSaveToMode(SaveToMode.UPDATE)
    state.editor.updateOpenInGoogleEarth(true)
    assertEquals(
      setOf(
        EditorQuestionType.LOCATION,
        EditorQuestionType.LINE,
        EditorQuestionType.POLYGON,
        EditorQuestionType.PHOTO,
        EditorQuestionType.VIDEO,
        EditorQuestionType.AUDIO,
      ),
      EditorQuestionType.entries.filterNot(state.ui::isQuestionTypeAvailable).toSet(),
    )

    // Disabling web clears Google Earth and restores availability of all question types.
    state.editor.updateAvailability(FormAvailability.MOBILE)
    assertEquals(
      EditorQuestionType.entries.toSet(),
      EditorQuestionType.entries.filter(state.ui::isQuestionTypeAvailable).toSet(),
    )
  }
}
