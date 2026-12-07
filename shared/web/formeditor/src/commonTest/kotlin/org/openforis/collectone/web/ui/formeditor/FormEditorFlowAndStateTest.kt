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
import org.openforis.collectone.app.domain.exporter.xforms.EditorXFormsGenerator
import org.openforis.collectone.app.domain.importer.FormImport
import org.openforis.collectone.app.domain.model.DomainMessage
import org.openforis.collectone.app.domain.model.editor.DisplayLogicMessage
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorIssueMessage
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EditorRelevance
import org.openforis.collectone.app.domain.model.editor.FlowEdge
import org.openforis.collectone.app.domain.model.editor.FlowEdgeKind
import org.openforis.collectone.app.domain.model.editor.FormFlowGraph
import org.openforis.collectone.app.domain.model.editor.RelevanceOperator
import org.openforis.collectone.app.domain.model.editor.slugify
import org.openforis.collectone.app.domain.model.message
import org.openforis.collectone.app.domain.model.messageKey
import org.openforis.collectone.app.domain.validation.FormEditorValidator
import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer
import org.openforis.collectone.core.forms.ui.FormRunnerViewModel
import org.openforis.collectone.core.forms.ui.FormWizardStep
import org.openforis.collectone.web.ui.surveyeditor.formEditorViewModel
import org.openforis.collectone.web.ui.surveyeditor.ui

class FormEditorFlowAndStateTest {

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
  fun state_advancedExpansionPersistsAcrossSelection() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    assertFalse(state.ui.isAdvancedExpanded)
    state.editor.setAdvancedExpanded(true)
    state.editor.select("q5")
    assertTrue(state.ui.isAdvancedExpanded)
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
}
