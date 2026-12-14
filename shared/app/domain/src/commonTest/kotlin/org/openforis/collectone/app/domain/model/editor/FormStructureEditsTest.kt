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
import org.openforis.collectone.app.domain.model.editor.structure.branchKeys
import org.openforis.collectone.app.domain.model.editor.structure.copiesOf
import org.openforis.collectone.app.domain.model.editor.structure.defaultChoices
import org.openforis.collectone.app.domain.model.editor.structure.insertingQuestion
import org.openforis.collectone.app.domain.model.editor.structure.movingQuestion
import org.openforis.collectone.app.domain.model.editor.structure.movingQuestionTo
import org.openforis.collectone.app.domain.model.editor.structure.nameStem
import org.openforis.collectone.app.domain.model.editor.structure.questionsWithout
import org.openforis.collectone.app.domain.model.editor.structure.removingQuestion
import org.openforis.collectone.app.domain.model.editor.structure.retypingQuestion
import org.openforis.collectone.app.domain.model.editor.structure.uniqueName

class FormStructureEditsTest {
  private fun q(
    key: String,
    name: String = key,
    dependsOn: String? = null,
    parent: String = "",
  ) =
    EditorQuestion(
      key = key,
      name = name,
      type = EditorQuestionType.TEXT,
      label = key,
      relevance = dependsOn?.let { EditorRelevance(it, RelevanceOperator.IS_ANSWERED) },
      parentQuestionKey = parent,
    )

  private fun form(vararg questions: EditorQuestion) = EditorForm("f", "F", questions.toList())

  private fun EditorForm.keys() = questions.map { it.key }

  @Test
  fun keyAllocator_skipsTakenKeysAndNeverGoesBack() {
    val keys = QuestionKeyAllocator(nextId = 1)
    assertEquals("q2", keys.allocate { it == "q1" })
    // q1 is free now, but the counter has moved past it.
    assertEquals("q3", keys.allocate { false })
  }

  @Test
  fun uniqueName_keepsAFreeStemAndNumbersFromTwo() {
    assertEquals("plot", uniqueName("plot", setOf("other")))
    assertEquals("plot_2", uniqueName("plot", setOf("plot")))
    assertEquals("plot_4", uniqueName("plot", setOf("plot", "plot_2", "plot_3")))
  }

  @Test
  fun nameStem_dropsOneNumberedSuffix() {
    assertEquals("plot", nameStem("plot_2"))
    assertEquals("plot_2", nameStem("plot_2_3"))
    assertEquals("plot2", nameStem("plot2"))
  }

  @Test
  fun branchKeys_collectsLaterDependentsTransitively() {
    val f =
      form(
        q("a"),
        q("b", dependsOn = "a"),
        q("c"),
        q("d", dependsOn = "b"),
        q("e", parent = "a"),
        q("f", dependsOn = "c"),
      )
    assertEquals(listOf("a", "b", "d", "e"), f.branchKeys("a").toList())
    assertEquals(emptySet(), f.branchKeys("missing"))
  }

  @Test
  fun copiesOf_rewiresReferencesInsideTheCopiedSetOnly() {
    val f = form(q("q1", name = "site"), q("q2", name = "trees_2", dependsOn = "q1"), q("q3"))
    val outside = q("q4", name = "x", dependsOn = "q3", parent = "q3")
    val copies =
      f.copy(questions = f.questions + outside)
        .copiesOf(listOf(f.questions[0], f.questions[1], outside), QuestionKeyAllocator(1))
    assertEquals(listOf("q5", "q6", "q7"), copies.map { it.key })
    assertEquals(listOf("site_2", "trees", "x_2"), copies.map { it.name })
    assertEquals("q5", copies[1].relevance?.sourceQuestionKey)
    assertEquals("q3", copies[2].relevance?.sourceQuestionKey)
    assertEquals("q3", copies[2].parentQuestionKey)
  }

  @Test
  fun movingQuestion_swapsWithTheNeighborItPassed() {
    val f = form(q("a"), q("b"), q("c"), q("d"))
    assertEquals(listOf("a", "c", "b", "d"), f.movingQuestion(index = 1, delta = 1).keys())
    assertEquals(listOf("a", "c", "b", "d"), f.movingQuestion(index = 2, delta = -1).keys())
  }

  @Test
  fun movingQuestionTo_dropsAtTheTargetIndexClampedToTheList() {
    val f = form(q("a"), q("b"), q("c"))
    assertEquals(listOf("a", "c", "b"), f.movingQuestionTo(fromIndex = 2, targetIndex = 1).keys())
    assertEquals(listOf("b", "c", "a"), f.movingQuestionTo(fromIndex = 0, targetIndex = 9).keys())
    assertEquals(listOf("c", "a", "b"), f.movingQuestionTo(fromIndex = 2, targetIndex = -1).keys())
  }

  @Test
  fun retypingQuestion_resetsIncompatibleDependentOperators() {
    val number = q("a").copy(type = EditorQuestionType.NUMBER)
    val greater = q("b").copy(relevance = EditorRelevance("a", RelevanceOperator.GREATER_THAN, "3"))
    val equals = q("c").copy(relevance = EditorRelevance("a", RelevanceOperator.EQUALS, "3"))
    val retyped =
      form(number, greater, equals).retypingQuestion("a", EditorQuestionType.TEXT) {
        error("text has no choices")
      }
    assertEquals(EditorQuestionType.TEXT, retyped.questions[0].type)
    assertEquals(EditorRelevance("a", RelevanceOperator.EQUALS, ""), retyped.questions[1].relevance)
    // Still valid for text, so kept as it was.
    assertEquals(equals.relevance, retyped.questions[2].relevance)
  }

  @Test
  fun retypingQuestion_toNumberGetsDefaultDecimalPlacesAndToChoicesGetsDefaultChoices() {
    val numeric = form(q("a")).retypingQuestion("a", EditorQuestionType.NUMBER) { emptyList() }
    assertEquals(EditorQuestion.DEFAULT_DECIMAL_PLACES, numeric.questions[0].decimalPlaces)
    val choices =
      form(q("a")).retypingQuestion("a", EditorQuestionType.SELECT_ONE, ::defaultChoices)
    assertEquals(defaultChoices(), choices.questions[0].choices)
    val text = numeric.retypingQuestion("a", EditorQuestionType.TEXT) { emptyList() }
    assertEquals(0, text.questions[0].decimalPlaces)
  }

  @Test
  fun questionsWithout_dropsDisplayLogicOnRemovedQuestions() {
    val remaining = form(q("a"), q("b", dependsOn = "a"), q("c")).questionsWithout(setOf("a"))
    assertEquals(listOf("b", "c"), remaining.map { it.key })
    assertNull(remaining[0].relevance)
  }

  @Test
  fun insertingAndRemovingQuestion_keepTheOtherQuestionsInOrder() {
    val base = form(q("q1"), q("q2"), q("q3"))

    val withStart = base.insertingQuestion(q("q0"), insertAt = 0)
    assertEquals(listOf("q0", "q1", "q2", "q3"), withStart.keys())

    val withMiddle = withStart.insertingQuestion(q("q_mid"), insertAt = 2)
    assertEquals(listOf("q0", "q1", "q_mid", "q2", "q3"), withMiddle.keys())

    // An index past the end is clamped to the list.
    assertEquals("q_end", withMiddle.insertingQuestion(q("q_end"), insertAt = 9).keys().last())

    assertEquals(listOf("q0", "q1", "q2", "q3"), withMiddle.removingQuestion("q_mid").keys())
  }
}
