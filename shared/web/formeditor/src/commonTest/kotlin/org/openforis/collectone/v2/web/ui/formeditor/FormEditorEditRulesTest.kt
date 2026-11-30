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
package org.openforis.collectone.v2.web.ui.formeditor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.v2.app.domain.model.FormAvailability
import org.openforis.collectone.v2.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.v2.app.domain.model.editor.EditorChoice
import org.openforis.collectone.v2.app.domain.model.editor.EditorDataset
import org.openforis.collectone.v2.app.domain.model.editor.EditorDatasetRow
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.editor.EditorRelevance
import org.openforis.collectone.v2.app.domain.model.editor.EditorSaveTo
import org.openforis.collectone.v2.app.domain.model.editor.EditorSection
import org.openforis.collectone.v2.app.domain.model.editor.EditorStatusBadge
import org.openforis.collectone.v2.app.domain.model.editor.EditorStatusConfig
import org.openforis.collectone.v2.app.domain.model.editor.EditorStatusRule
import org.openforis.collectone.v2.app.domain.model.editor.EntityIdSource
import org.openforis.collectone.v2.app.domain.model.editor.RelevanceOperator
import org.openforis.collectone.v2.app.domain.model.editor.SaveToMode
import org.openforis.collectone.v2.app.domain.model.editor.StatusConditionSubject
import org.openforis.collectone.v2.web.ui.surveyeditor.formEditorViewModel
import org.openforis.collectone.v2.web.ui.surveyeditor.ui

/**
 * The rules the Form editor applies when a select question's choices, the status markers, the
 * feature lookup, and questions and sections are edited.
 */
class FormEditorEditRulesTest {

  private fun dataset(
    id: String,
    isMapLayer: Boolean = false,
    isLinkedToThisForm: Boolean = false,
    key: String = "",
    linkedFormKey: String? = null,
    isGenerated: Boolean = false,
    rows: List<EditorDatasetRow> = emptyList(),
  ) =
    EditorDataset(
      id = id,
      displayName = id,
      isMapLayer = isMapLayer,
      keyProperty = "code",
      labelProperty = "name",
      properties = emptyList(),
      rows = rows,
      isLinkedToThisForm = isLinkedToThisForm,
      key = key,
      linkedFormKey = linkedFormKey,
      isGenerated = isGenerated,
    )

  private fun select(
    key: String = "q1",
    choices: List<EditorChoice> = listOf(EditorChoice("yes", "Yes"), EditorChoice("no", "No")),
    choiceDatasetId: String? = null,
    choiceSource: ChoiceSource = ChoiceSource.MANUAL,
    allowAddEntity: Boolean = false,
    parentQuestionKey: String = "",
  ) =
    EditorQuestion(
      key = key,
      name = "choice_$key",
      type = EditorQuestionType.SELECT_ONE,
      label = "Choice $key",
      choices = choices,
      choiceDatasetId = choiceDatasetId,
      choiceSource = choiceSource,
      allowAddEntity = allowAddEntity,
      parentQuestionKey = parentQuestionKey,
    )

  private fun text(key: String, name: String = "text_$key", sectionId: String = "") =
    EditorQuestion(key, name, EditorQuestionType.TEXT, "Text $key", sectionId = sectionId)

  private fun editor(
    vararg questions: EditorQuestion,
    datasets: List<EditorDataset> = emptyList(),
    saveTo: EditorSaveTo = EditorSaveTo(),
    sections: List<EditorSection> = emptyList(),
  ): FormEditorViewModels =
    formEditorViewModel(
      EditorForm("visit", "Visit", questions.toList(), saveTo = saveTo, sections = sections),
      datasets,
    )

  private fun FormEditorViewModels.question(key: String): EditorQuestion =
    ui.form.questions.first { it.key == key }

  private val FormEditorViewModels.rules: List<EditorStatusRule>
    get() = ui.form.saveTo.status.rules

  // --- Where a select question's choices come from ---

  @Test
  fun setChoiceSource_dataTable_picksTheFirstTableThisFormDoesNotAddTo() {
    val vm =
      editor(
        select(),
        datasets =
          listOf(
            dataset("visits", isLinkedToThisForm = true),
            dataset("plots", isMapLayer = true),
            dataset("species"),
            dataset("trees"),
          ),
      )

    vm.choices.setChoiceSource("q1", ChoiceSource.DATA_TABLE)

    assertEquals(ChoiceSource.DATA_TABLE, vm.question("q1").choiceSource)
    assertEquals("species", vm.question("q1").choiceDatasetId)
  }

  @Test
  fun setChoiceSource_keepsTheCurrentDatasetWhenItIsOfThatKind() {
    val vm =
      editor(
        select(choiceDatasetId = "trees", choiceSource = ChoiceSource.MAP_LAYER),
        datasets = listOf(dataset("species"), dataset("trees")),
      )

    vm.choices.setChoiceSource("q1", ChoiceSource.DATA_TABLE)

    assertEquals(ChoiceSource.DATA_TABLE, vm.question("q1").choiceSource)
    assertEquals("trees", vm.question("q1").choiceDatasetId)
  }

  @Test
  fun setChoiceSource_offersTheFormsOwnDatasetOnlyWhenThereIsNoOther() {
    val vm = editor(select(), datasets = listOf(dataset("visits", isLinkedToThisForm = true)))

    vm.choices.setChoiceSource("q1", ChoiceSource.DATA_TABLE)

    assertEquals("visits", vm.question("q1").choiceDatasetId)
  }

  @Test
  fun setChoiceSource_withoutADatasetOfThatKind_leavesTheDatasetUnset() {
    val vm = editor(select(), datasets = listOf(dataset("species")))

    vm.choices.setChoiceSource("q1", ChoiceSource.MAP_LAYER)

    assertEquals(ChoiceSource.MAP_LAYER, vm.question("q1").choiceSource)
    assertNull(vm.question("q1").choiceDatasetId)
  }

  @Test
  fun setChoiceSource_keepsAddingFeaturesOnlyWhereTheNewDatasetAllowsIt() {
    fun allowAddAfterSwitchingTo(layer: EditorDataset?): Boolean {
      val vm =
        editor(
          select(
            choiceDatasetId = "species",
            choiceSource = ChoiceSource.DATA_TABLE,
            allowAddEntity = true,
          ),
          datasets = listOfNotNull(dataset("species"), layer),
        )
      vm.choices.setChoiceSource("q1", ChoiceSource.MAP_LAYER)
      return vm.question("q1").allowAddEntity
    }

    assertTrue(allowAddAfterSwitchingTo(dataset("plots", isMapLayer = true)))
    assertTrue(
      allowAddAfterSwitchingTo(
        dataset("plots", isMapLayer = true, key = "plots", linkedFormKey = "other")
      )
    )
    assertFalse(allowAddAfterSwitchingTo(dataset("plots", isMapLayer = true, key = "plots")))
    assertFalse(allowAddAfterSwitchingTo(dataset("plots", isMapLayer = true, isGenerated = true)))
    assertFalse(allowAddAfterSwitchingTo(null))
  }

  @Test
  fun setChoiceSource_manual_dropsTheDatasetAndStartsWithTheTwoPlaceholderOptions() {
    val vm =
      editor(
        select(
          choices = emptyList(),
          choiceDatasetId = "species",
          choiceSource = ChoiceSource.DATA_TABLE,
          allowAddEntity = true,
        ),
        datasets = listOf(dataset("species")),
      )

    vm.choices.setChoiceSource("q1", ChoiceSource.MANUAL)

    val question = vm.question("q1")
    assertEquals(ChoiceSource.MANUAL, question.choiceSource)
    assertNull(question.choiceDatasetId)
    assertFalse(question.allowAddEntity)
    assertEquals(
      listOf(EditorChoice("option_1", "Option 1"), EditorChoice("option_2", "Option 2")),
      question.choices,
    )
  }

  @Test
  fun setChoiceDataset_unknownDataset_keepsADatasetSourceOrAssumesAMapLayer() {
    val fromManual = editor(select())
    fromManual.choices.setChoiceDataset("q1", "new_layer")
    assertEquals(ChoiceSource.MAP_LAYER, fromManual.question("q1").choiceSource)
    assertEquals("new_layer", fromManual.question("q1").choiceDatasetId)

    val fromTable =
      editor(
        select(
          choiceDatasetId = "species",
          choiceSource = ChoiceSource.DATA_TABLE,
          allowAddEntity = true,
        ),
        datasets = listOf(dataset("species")),
      )
    fromTable.choices.setChoiceDataset("q1", "new_table")
    assertEquals(ChoiceSource.DATA_TABLE, fromTable.question("q1").choiceSource)
    assertTrue(fromTable.question("q1").allowAddEntity)
  }

  @Test
  fun setChoiceDataset_stopsAddingFeaturesToADatasetThatDoesNotAllowIt() {
    val vm =
      editor(
        select(
          choiceDatasetId = "species",
          choiceSource = ChoiceSource.DATA_TABLE,
          allowAddEntity = true,
        ),
        datasets = listOf(dataset("species"), dataset("plots", isMapLayer = true, key = "plots")),
      )

    vm.choices.setChoiceDataset("q1", "plots")

    assertEquals(ChoiceSource.MAP_LAYER, vm.question("q1").choiceSource)
    assertFalse(vm.question("q1").allowAddEntity)
  }

  @Test
  fun setAllowAddEntity_isIgnoredForManualChoices() {
    val vm = editor(select())

    vm.choices.setAllowAddEntity("q1", true)

    assertFalse(vm.question("q1").allowAddEntity)
    assertFalse(vm.ui.canUndo)
  }

  // --- Choices ---

  @Test
  fun updateChoiceLabel_valueFollowsTheLabelUntilItWasCustomized() {
    val vm =
      editor(select(choices = listOf(EditorChoice("yes", "Yes"), EditorChoice("n", "No way"))))

    vm.choices.updateChoiceLabel("q1", 0, "Yes, many")
    vm.choices.updateChoiceLabel("q1", 1, "Never")

    assertEquals(
      listOf(EditorChoice("yes_many", "Yes, many"), EditorChoice("n", "Never")),
      vm.question("q1").choices,
    )
  }

  @Test
  fun updateChoice_renamedValue_followsIntoDisplayLogicCascadesAndStatusRules() {
    val child =
      select(
        key = "q2",
        choices = listOf(EditorChoice("a", "A", parentValue = "yes"), EditorChoice("b", "B")),
        parentQuestionKey = "q1",
      )
    val shown = text("q3").copy(relevance = EditorRelevance("q1", RelevanceOperator.EQUALS, "yes"))
    val status =
      EditorStatusConfig(
        enabled = true,
        rules =
          listOf(
            EditorStatusRule(
              subject = StatusConditionSubject.QUESTION,
              questionKey = "q1",
              value = "yes",
            ),
            EditorStatusRule(
              subject = StatusConditionSubject.QUESTION,
              questionKey = "q2",
              value = "yes",
            ),
          ),
      )
    val vm = editor(select(), child, shown, saveTo = EditorSaveTo(status = status))

    vm.choices.updateChoice("q1", 0, EditorChoice("si", "Sí"))

    assertEquals(listOf("si", "no"), vm.question("q1").choices.map { it.value })
    assertEquals(listOf("si", ""), vm.question("q2").choices.map { it.parentValue })
    assertEquals("si", vm.question("q3").relevance?.value)
    assertEquals(listOf("si", "yes"), vm.rules.map { it.value })
    vm.editor.undo()
    assertEquals(listOf("yes", "no"), vm.question("q1").choices.map { it.value })
  }

  @Test
  fun updateChoice_unknownChoice_changesNothing() {
    val vm = editor(select())

    vm.choices.updateChoice("q1", 5, EditorChoice("x", "X"))
    vm.choices.updateChoice("missing", 0, EditorChoice("x", "X"))

    assertFalse(vm.ui.canUndo)
  }

  @Test
  fun addChoice_numbersTheOptionPastTheOnesTaken() {
    val vm =
      editor(select(choices = listOf(EditorChoice("option_1", "A"), EditorChoice("option_3", "B"))))

    vm.choices.addChoice("q1")
    vm.choices.addChoice("q1")

    assertEquals(
      listOf(EditorChoice("option_4", "Option 4"), EditorChoice("option_5", "Option 5")),
      vm.question("q1").choices.drop(2),
    )
  }

  @Test
  fun setChoiceColor_storesUppercaseHex_andIgnoresAnythingElse() {
    val vm = editor(select())

    vm.choices.setChoiceColor("q1", 0, "#1a73e8")
    vm.choices.setChoiceColor("q1", 1, "blue")

    assertEquals(listOf("#1A73E8", null), vm.question("q1").choices.map { it.colorHex })
  }

  @Test
  fun importQuestionChoices_appendSkipsValuesAlreadyThere() {
    val vm = editor(select())

    vm.choices.importQuestionChoices(
      "q1",
      listOf(EditorChoice("no", "Nope"), EditorChoice("maybe", "Maybe")),
      append = true,
    )

    assertEquals(
      listOf(EditorChoice("yes", "Yes"), EditorChoice("no", "No"), EditorChoice("maybe", "Maybe")),
      vm.question("q1").choices,
    )
  }

  @Test
  fun importQuestionChoices_replacesThePlaceholderOptionsEvenWhenAppending() {
    val vm =
      editor(
        select(choices = listOf(EditorChoice("option_1", "One"), EditorChoice("option_2", "Two")))
      )
    val imported = listOf(EditorChoice("oak", "Oak"))

    vm.choices.importQuestionChoices("q1", imported, append = true)

    assertEquals(imported, vm.question("q1").choices)
  }

  @Test
  fun importQuestionChoices_withoutAppend_replaces_andAnEmptyListChangesNothing() {
    val vm = editor(select())
    val imported = listOf(EditorChoice("oak", "Oak"))

    vm.choices.importQuestionChoices("q1", emptyList(), append = false)
    assertFalse(vm.ui.canUndo)
    vm.choices.importQuestionChoices(0, imported, append = false)

    assertEquals(imported, vm.question("q1").choices)
  }

  // --- Status markers ---

  @Test
  fun setStatusEnabled_restoresTheDefaultRuleWhenNoneAreLeft() {
    val vm =
      editor(text("q1"), saveTo = EditorSaveTo(status = EditorStatusConfig(rules = listOf())))

    vm.saveTo.setStatusEnabled(true)

    assertTrue(vm.ui.form.saveTo.status.enabled)
    assertEquals(EditorStatusConfig.defaultRules(), vm.rules)
  }

  @Test
  fun addStatusRule_testsTheFirstChoiceQuestion_beforeTheCatchAllRule() {
    val vm = editor(text("q1"), select(key = "q2"))

    vm.saveTo.addStatusRule()

    assertEquals(
      listOf(
        EditorStatusRule(
          subject = StatusConditionSubject.QUESTION,
          questionKey = "q2",
          operator = RelevanceOperator.EQUALS,
          value = "yes",
          badge = EditorStatusBadge.IN_PROGRESS,
        )
      ) + EditorStatusConfig.defaultRules(),
      vm.rules,
    )
  }

  @Test
  fun addStatusRule_defaultValueDependsOnTheQuestionType() {
    fun valueFor(question: EditorQuestion): Pair<RelevanceOperator, String> {
      val vm = editor(question)
      vm.saveTo.addStatusRule()
      return vm.rules.first().let { it.operator to it.value }
    }

    assertEquals(RelevanceOperator.EQUALS to "yes", valueFor(text("q1")))
    assertEquals(
      RelevanceOperator.EQUALS to "1",
      valueFor(EditorQuestion("q1", "n", EditorQuestionType.NUMBER, "N")),
    )
    assertEquals(
      RelevanceOperator.IS_ANSWERED to "",
      valueFor(EditorQuestion("q1", "p", EditorQuestionType.PHOTO, "P")),
    )
    assertEquals(
      RelevanceOperator.EQUALS to "yes",
      valueFor(select(choices = emptyList())),
    )
  }

  @Test
  fun addStatusRule_takesItsDefaultValueFromTheChoiceDataset() {
    val vm =
      editor(
        select(choiceDatasetId = "species", choiceSource = ChoiceSource.DATA_TABLE),
        datasets = listOf(dataset("species", rows = listOf(EditorDatasetRow("oak", "Oak")))),
      )

    vm.saveTo.addStatusRule()

    assertEquals("oak", vm.rules.first().value)
  }

  @Test
  fun addStatusRule_withoutQuestions_countsSubmissions_andGoesLastAfterASpecificRule() {
    val specific =
      EditorStatusRule(subject = StatusConditionSubject.SUBMISSIONS, minSubmissions = 3)
    val vm =
      editor(
        EditorQuestion("q1", "note", EditorQuestionType.NOTE, "Note"),
        saveTo = EditorSaveTo(status = EditorStatusConfig(rules = listOf(specific))),
      )

    vm.saveTo.addStatusRule()

    assertEquals(
      listOf(
        specific,
        EditorStatusRule(
          subject = StatusConditionSubject.SUBMISSIONS,
          minSubmissions = 2,
          badge = EditorStatusBadge.SURVEYED,
        ),
      ),
      vm.rules,
    )
  }

  @Test
  fun updateAndMoveStatusRule_changeTheRuleAtThatIndex_andIgnoreIndexesOutOfRange() {
    val vm = editor(text("q1"))
    vm.saveTo.addStatusRule()
    val (first, second) = vm.rules

    vm.saveTo.updateStatusRule(5) { it.copy(value = "x") }
    vm.saveTo.moveStatusRule(1, 1)
    vm.saveTo.moveStatusRule(0, -1)
    assertEquals(listOf(first, second), vm.rules)

    vm.saveTo.moveStatusRule(0, 1)
    assertEquals(listOf(second, first), vm.rules)
    vm.saveTo.updateStatusRule(1) { it.copy(value = "done") }
    assertEquals(listOf(second, first.copy(value = "done")), vm.rules)
  }

  // --- Which feature a Form updates ---

  private val farmers = dataset("farmers")

  private val plots = dataset("plots", isMapLayer = true)

  @Test
  fun setIdSource_question_keepsTheQuestionAndPropertyAlreadyChosen() {
    val vm =
      editor(
        text("q1"),
        text("q2"),
        datasets = listOf(farmers),
        saveTo =
          EditorSaveTo(
            mode = SaveToMode.UPDATE,
            targetDatasetId = "farmers",
            idSource = EntityIdSource.SELECTED_FEATURE,
            idQuestionKey = "q2",
            idMatchProperty = "name",
          ),
      )

    vm.saveTo.setIdSource(EntityIdSource.QUESTION)

    val saveTo = vm.ui.form.saveTo
    assertEquals(EntityIdSource.QUESTION, saveTo.idSource)
    assertEquals("q2", saveTo.idQuestionKey)
    assertEquals("name", saveTo.idMatchProperty)
  }

  @Test
  fun setIdSource_question_defaultsToTheQuestionNamedLikeTheKeyProperty() {
    val vm =
      editor(
        text("q1"),
        text("q2", name = "code"),
        datasets = listOf(farmers),
        saveTo =
          EditorSaveTo(
            mode = SaveToMode.UPDATE,
            targetDatasetId = "farmers",
            idSource = EntityIdSource.SELECTED_FEATURE,
          ),
      )

    vm.saveTo.setIdSource(EntityIdSource.QUESTION)

    assertEquals("q2", vm.ui.form.saveTo.idQuestionKey)
    assertEquals("code", vm.ui.form.saveTo.idMatchProperty)
  }

  @Test
  fun setIdSource_withoutATarget_onlyChangesTheSource() {
    val vm =
      editor(
        text("q1"),
        saveTo = EditorSaveTo(mode = SaveToMode.UPDATE, idSource = EntityIdSource.SELECTED_FEATURE),
      )

    vm.saveTo.setIdSource(EntityIdSource.QUESTION)

    assertEquals(
      EditorSaveTo(mode = SaveToMode.UPDATE, idSource = EntityIdSource.QUESTION),
      vm.ui.form.saveTo,
    )
  }

  @Test
  fun saveToAndAvailabilityEdits_turnOffOpenInGoogleEarthOnceItNoLongerApplies() {
    fun earthEditor(): FormEditorViewModels =
      formEditorViewModel(
        EditorForm(
          "visit",
          "Visit",
          listOf(text("q1")),
          saveTo =
            EditorSaveTo(
              mode = SaveToMode.UPDATE,
              targetDatasetId = "plots",
              idSource = EntityIdSource.SELECTED_FEATURE,
            ),
          availability = FormAvailability.MOBILE.withWeb(true),
          openInGoogleEarth = true,
        ),
        listOf(plots, farmers),
      )

    assertTrue(earthEditor().ui.form.canOpenInGoogleEarth(listOf(plots, farmers)))
    assertFalse(
      earthEditor().apply { saveTo.setIdSource(EntityIdSource.QUESTION) }.ui.form.openInGoogleEarth
    )
    assertFalse(
      earthEditor().apply { saveTo.setSaveToMode(SaveToMode.CREATE) }.ui.form.openInGoogleEarth
    )
    assertFalse(
      earthEditor().apply { saveTo.setTargetDataset("farmers") }.ui.form.openInGoogleEarth
    )
    assertFalse(
      earthEditor()
        .apply { editor.updateAvailability(FormAvailability.MOBILE) }
        .ui
        .form
        .openInGoogleEarth
    )

    val mobileOnly = earthEditor().apply { editor.updateAvailability(FormAvailability.MOBILE) }
    mobileOnly.editor.updateOpenInGoogleEarth(true)
    assertFalse(mobileOnly.ui.form.openInGoogleEarth)
  }

  // --- Questions and sections ---

  @Test
  fun duplicateQuestion_insertsARenamedCopyAfterTheOriginal_andSelectsIt() {
    val vm = editor(text("q1", name = "plot_2"), text("q2"))

    vm.questions.duplicateQuestion("q1")

    val copy = vm.ui.form.questions[1]
    assertEquals(listOf("q1", copy.key, "q2"), vm.ui.form.questions.map { it.key })
    assertEquals("q3", copy.key)
    assertEquals("plot", copy.name)
    assertEquals(vm.question("q1").copy(key = copy.key, name = copy.name), copy)
    assertEquals(copy.key, vm.ui.selectedKey)

    vm.questions.duplicateQuestionBranch("q1")
    assertEquals(listOf("q1", "q4", "q3", "q2"), vm.ui.form.questions.map { it.key })
    assertEquals("plot_3", vm.question("q4").name)
  }

  @Test
  fun addQuestion_startsWithTheDefaultsOfItsType_afterTheSelectedQuestion() {
    val vm = editor(text("q1", name = "number"), text("q2"))
    vm.editor.select("q1")

    vm.questions.addQuestion(EditorQuestionType.NUMBER, atIndex = null)
    vm.questions.addQuestion(EditorQuestionType.SELECT_ONE, atIndex = 0)

    assertEquals(listOf("q4", "q1", "q3", "q2"), vm.ui.form.questions.map { it.key })
    val number = vm.question("q3")
    assertEquals("number_2", number.name)
    assertEquals(EditorQuestion.DEFAULT_DECIMAL_PLACES, number.decimalPlaces)
    assertTrue(number.choices.isEmpty())
    val choice = vm.question("q4")
    assertEquals("choice", choice.name)
    assertEquals(0, choice.decimalPlaces)
    assertEquals(listOf("option_1", "option_2"), choice.choices.map { it.value })
    assertEquals("q4", vm.ui.selectedKey)
  }

  @Test
  fun updateDecimalPlaces_staysWithinTheSupportedRange() {
    val vm = editor(EditorQuestion("q1", "n", EditorQuestionType.NUMBER, "N", decimalPlaces = 2))

    vm.questions.updateDecimalPlaces("q1", 40)
    assertEquals(EditorQuestion.MAX_DECIMAL_PLACES, vm.question("q1").decimalPlaces)
    vm.questions.updateDecimalPlaces("q1", -3)
    assertEquals(0, vm.question("q1").decimalPlaces)
  }

  @Test
  fun enableRelevance_testsTheClosestEarlierQuestionAgainstItsFirstChoice() {
    val vm =
      editor(
        select(key = "q1"),
        EditorQuestion("q2", "photo", EditorQuestionType.PHOTO, "Photo"),
        text("q3"),
        text("q4"),
      )

    vm.questions.enableRelevance("q2")
    vm.questions.enableRelevance("q3")
    vm.questions.enableRelevance("q1")

    assertEquals(
      EditorRelevance("q1", RelevanceOperator.EQUALS, "yes"),
      vm.question("q2").relevance,
    )
    assertEquals(
      EditorRelevance("q2", RelevanceOperator.IS_ANSWERED, ""),
      vm.question("q3").relevance,
    )
    assertNull(vm.question("q1").relevance)

    vm.questions.enableRelevance("q4")
    assertEquals(EditorRelevance("q3", RelevanceOperator.EQUALS, ""), vm.question("q4").relevance)
  }

  @Test
  fun enableSectionRelevance_defaultsLikeAQuestion_andKeepsExistingLogic() {
    val vm =
      editor(
        select(key = "q1"),
        text("q2", sectionId = "a"),
        sections = listOf(EditorSection("a", "A")),
      )

    vm.questions.enableSectionRelevance("a")
    val expected = EditorRelevance("q1", RelevanceOperator.EQUALS, "yes")
    assertEquals(expected, vm.ui.form.section("a")?.relevance)

    vm.questions.updateSection("a") { it.copy(relevance = expected.copy(value = "no")) }
    vm.questions.enableSectionRelevance("a")
    assertEquals("no", vm.ui.form.section("a")?.relevance?.value)
  }

  @Test
  fun deleteSection_keepsItsQuestions_includingDeletedOnes_outsideAnySection() {
    val vm =
      editor(
        text("q1", sectionId = "a"),
        text("q2", sectionId = "a"),
        text("q3", sectionId = "b"),
        sections = listOf(EditorSection("a", "A"), EditorSection("b", "B")),
      )
    vm.questions.deleteQuestion("q2")

    vm.questions.deleteSection("a")

    assertEquals(listOf("b"), vm.ui.form.sections.map { it.id })
    assertEquals(listOf("", "b"), vm.ui.form.questions.map { it.sectionId })
    assertEquals(listOf(""), vm.ui.form.deletedQuestions.map { it.sectionId })
  }
}
