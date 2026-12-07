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
package org.openforis.collectone.app.domain.model.editor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import org.openforis.collectone.app.domain.model.editor.structure.branchKeys
import org.openforis.collectone.app.domain.model.editor.structure.defaultChoices
import org.openforis.collectone.app.domain.model.editor.structure.duplicateOf
import org.openforis.collectone.app.domain.model.editor.structure.duplicatingBranch
import org.openforis.collectone.app.domain.model.editor.structure.insertIndexFor
import org.openforis.collectone.app.domain.model.editor.structure.newQuestion
import org.openforis.collectone.app.domain.model.editor.structure.removingSection

/** Creating, copying, and removing questions and sections, and the defaults they start with. */
class QuestionEditsTest {
  private fun q(
    key: String,
    name: String = key,
    type: EditorQuestionType = EditorQuestionType.TEXT,
    section: String = "",
    dependsOn: String? = null,
  ) =
    EditorQuestion(
      key = key,
      name = name,
      type = type,
      label = key,
      sectionId = section,
      relevance = dependsOn?.let { EditorRelevance(it, RelevanceOperator.IS_ANSWERED) },
    )

  private val yesNo =
    q("gate", type = EditorQuestionType.SELECT_ONE)
      .copy(choices = listOf(EditorChoice("yes", "Yes"), EditorChoice("no", "No")))

  private fun form(vararg questions: EditorQuestion, sections: List<EditorSection> = emptyList()) =
    EditorForm("f", "F", questions.toList(), sections = sections)

  @Test
  fun withHintIn_changingTheDefaultLanguageHint_removesTheWebHint() {
    val webHint =
      EditorForeignAttribute(
        "http://openforis.org/collect-one/xforms",
        "collectone:webHint",
        "Draw the plot boundary.",
      )
    val other = EditorForeignAttribute("http://example.org/acme", "acme:style", "wide")
    val question =
      q("boundary")
        .copy(hint = "Walk or draw the plot boundary.", foreignAttributes = listOf(webHint, other))

    val sameHint = question.withHintIn("en", "en", "Walk or draw the plot boundary.")
    val translated = question.withHintIn("fr", "en", "Parcourez la limite.")
    val changed = question.withHintIn("en", "en", "Walk the plot boundary.")

    assertEquals(listOf(webHint, other), sameHint.foreignAttributes)
    assertEquals(listOf(webHint, other), translated.foreignAttributes)
    assertEquals(listOf(other), changed.foreignAttributes)
    assertEquals("Walk the plot boundary.", changed.hint)
  }

  @Test
  fun newQuestion_startsWithTheDefaultsOfItsType() {
    val form = form(q("q1", name = "number"), q("q2", section = "a"))
    val keys = QuestionKeyAllocator(nextId = 2)

    assertEquals(
      EditorQuestion(
        key = "q3",
        name = "number_2",
        type = EditorQuestionType.NUMBER,
        label = "New number",
        decimalPlaces = EditorQuestion.DEFAULT_DECIMAL_PLACES,
      ),
      form.newQuestion(
        EditorQuestionType.NUMBER,
        "New number",
        keys,
        atIndex = null,
        sectionId = null,
      ),
    )
    assertEquals(
      EditorQuestion(
        key = "q4",
        name = "choice",
        type = EditorQuestionType.SELECT_ONE,
        label = "",
        choices = defaultChoices(),
        sectionId = "a",
      ),
      form.newQuestion(EditorQuestionType.SELECT_ONE, "", keys, atIndex = 1, sectionId = null),
    )
    assertEquals(
      "b",
      form.newQuestion(EditorQuestionType.TEXT, "", keys, atIndex = 1, sectionId = "b").sectionId,
    )
  }

  @Test
  fun newQuestion_skipsKeysAndNamesOfDeletedQuestions() {
    val form = form(q("q1")).copy(deletedQuestions = listOf(q("q2", name = "text")))

    val added = form.newQuestion(EditorQuestionType.TEXT, "", QuestionKeyAllocator(2), null, null)

    assertEquals("q3", added.key)
    assertEquals("text_2", added.name)
  }

  @Test
  fun insertIndexFor_usesTheGivenIndex_elseFollowsTheSelection_elseAppends() {
    val form = form(q("q1"), q("q2"), q("q3"))

    assertEquals(1, form.insertIndexFor(atIndex = 1, selectedKey = "q3"))
    assertEquals(3, form.insertIndexFor(atIndex = 9, selectedKey = null))
    assertEquals(0, form.insertIndexFor(atIndex = -2, selectedKey = null))
    assertEquals(2, form.insertIndexFor(atIndex = null, selectedKey = "q2"))
    assertEquals(3, form.insertIndexFor(atIndex = null, selectedKey = "missing"))
    assertEquals(3, form.insertIndexFor(atIndex = null, selectedKey = null))
  }

  @Test
  fun duplicateOf_changesOnlyTheKeyAndName() {
    val original = q("q2", name = "plot_2", section = "a", dependsOn = "q1")
    val form = form(q("q1", name = "plot"), original)

    val copy = form.duplicateOf(original, QuestionKeyAllocator(nextId = 1))

    assertEquals(original.copy(key = "q3", name = "plot_3"), copy)
  }

  @Test
  fun duplicatingBranch_insertsTheCopiesAfterTheLastQuestionOfTheBranch() {
    val form = form(q("q1"), q("x"), q("q2", dependsOn = "q1"), q("y"))

    val (edited, firstCopyKey) =
      form.duplicatingBranch(form.branchKeys("q1"), QuestionKeyAllocator(nextId = 3))

    assertEquals(listOf("q1", "x", "q2", "q3", "q4", "y"), edited.questions.map { it.key })
    assertEquals("q3", firstCopyKey)
    assertEquals("q3", edited.find("q4")?.relevance?.sourceQuestionKey)
    val (unchanged, none) = form.duplicatingBranch(emptySet(), QuestionKeyAllocator(nextId = 3))
    assertEquals(form, unchanged)
    assertNull(none)
  }

  @Test
  fun removingSection_keepsItsQuestionsOutsideAnySection() {
    val form =
      form(
          q("q1", section = "a"),
          q("q3", section = "b"),
          sections = listOf(EditorSection("a", "A"), EditorSection("b", "B")),
        )
        .copy(deletedQuestions = listOf(q("q2", section = "a")))

    val edited = form.removingSection("a")

    assertEquals(listOf("b"), edited.sections.map { it.id })
    assertEquals(listOf("", "b"), edited.questions.map { it.sectionId })
    assertEquals(listOf(""), edited.deletedQuestions.map { it.sectionId })
    assertEquals(form, form.removingSection("missing"))
  }

  @Test
  fun defaultRelevance_comparesAgainstTheFirstChoice_orNothing() {
    assertEquals(
      EditorRelevance("gate", RelevanceOperator.EQUALS, "yes"),
      EditorRelevance.defaultFor(yesNo, emptyList()),
    )
    assertEquals(
      EditorRelevance("q1", RelevanceOperator.EQUALS, ""),
      EditorRelevance.defaultFor(q("q1"), emptyList()),
    )
    assertEquals(
      EditorRelevance("q1", RelevanceOperator.IS_ANSWERED, ""),
      EditorRelevance.defaultFor(q("q1", type = EditorQuestionType.PHOTO), emptyList()),
    )
    val species =
      EditorDataset(
        id = "species",
        displayName = "Species",
        isMapLayer = false,
        keyProperty = "code",
        labelProperty = "name",
        properties = emptyList(),
        rows = listOf(EditorDatasetRow("oak", "Oak")),
      )
    assertEquals(
      "oak",
      EditorRelevance.defaultFor(yesNo.copy(choiceDatasetId = "species"), listOf(species)).value,
    )
  }

  @Test
  fun withDefaultRelevance_testsTheClosestEarlierQuestion_replacingExistingLogic() {
    val form = form(yesNo, q("q2"), q("q3", dependsOn = "gate"))

    assertEquals(
      EditorRelevance("gate", RelevanceOperator.EQUALS, "yes"),
      form.withDefaultRelevance("q2", emptyList()).find("q2")?.relevance,
    )
    assertEquals(
      EditorRelevance("q2", RelevanceOperator.EQUALS, ""),
      form.withDefaultRelevance("q3", emptyList()).find("q3")?.relevance,
    )
    assertSame(form, form.withDefaultRelevance("gate", emptyList()))
    assertSame(form, form.withDefaultRelevance("missing", emptyList()))
  }

  @Test
  fun withDefaultSectionRelevance_testsTheQuestionBeforeTheSection_andKeepsExistingLogic() {
    val form = form(yesNo, q("q2", section = "a"), sections = listOf(EditorSection("a", "A")))
    val expected = EditorRelevance("gate", RelevanceOperator.EQUALS, "yes")

    val edited = form.withDefaultSectionRelevance("a", emptyList())

    assertEquals(expected, edited.section("a")?.relevance)
    assertSame(edited, edited.withDefaultSectionRelevance("a", emptyList()))
    val first = form(q("q2", section = "a"), sections = listOf(EditorSection("a", "A")))
    assertSame(first, first.withDefaultSectionRelevance("a", emptyList()))
  }

  @Test
  fun withDecimalPlaces_staysWithinTheSupportedRange() {
    val number = q("q1", type = EditorQuestionType.NUMBER)
    assertEquals(2, number.withDecimalPlaces(2).decimalPlaces)
    assertEquals(EditorQuestion.MAX_DECIMAL_PLACES, number.withDecimalPlaces(40).decimalPlaces)
    assertEquals(0, number.withDecimalPlaces(-3).decimalPlaces)
  }

  @Test
  fun withValidation_startsFromAnEmptyOne_andRemovesItWhenEmptyAgain() {
    val limited = q("q1").withValidation { it.copy(min = "0") }
    assertEquals(EditorValidation(min = "0"), limited.validation)
    assertEquals(
      EditorValidation(min = "0", max = "9"),
      limited.withValidation { it.copy(max = "9") }.validation,
    )
    assertNull(limited.withValidation { it.copy(min = "") }.validation)
  }
}
