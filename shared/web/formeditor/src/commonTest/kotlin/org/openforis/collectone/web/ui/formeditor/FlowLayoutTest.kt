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
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.editor.EditorChoice
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EditorRelevance
import org.openforis.collectone.app.domain.model.editor.FormFlowGraph
import org.openforis.collectone.app.domain.model.editor.RelevanceOperator
import org.openforis.collectone.web.ui.formeditor.canvas.FlowLayout

class FlowLayoutTest {

  private fun choiceQuestion(key: String) =
    EditorQuestion(
      key = key,
      name = key,
      type = EditorQuestionType.SELECT_ONE,
      label = key,
      choices = listOf(EditorChoice("yes", "Yes"), EditorChoice("no", "No")),
    )

  private fun textQuestion(key: String, relevance: EditorRelevance? = null) =
    EditorQuestion(
      key = key,
      name = key,
      type = EditorQuestionType.TEXT,
      label = key,
      relevance = relevance,
    )

  @Test
  fun linearTrunk_placesSlotsInMonotonicColumnsOnRowZero() {
    val form = EditorForm("f", "Form", listOf(textQuestion("q1"), textQuestion("q2")))
    val layout =
      FlowLayout(form.questions.size, FormFlowGraph.edges(form), form, includeGhostSlot = true)

    assertEquals(0, layout.slotRow(0))
    assertEquals(0, layout.slotRow(1))
    assertEquals(0, layout.slotRow(2))
    assertEquals(0, layout.slotRow(layout.endSlot))
    assertEquals(0, layout.maxRow)
    assertTrue(layout.slotX(0) < layout.slotX(1))
    assertTrue(layout.slotX(1) < layout.slotX(2))
    assertTrue(layout.slotX(2) < layout.ghostX)
    assertTrue(layout.ghostX < layout.slotX(layout.endSlot))
  }

  @Test
  fun conditionalBranches_shareRowForSameConditionAndSeparateDistinctConditions() {
    val q1 = choiceQuestion("q1")
    val yesA =
      textQuestion("q2", relevance = EditorRelevance("q1", RelevanceOperator.EQUALS, "yes"))
    val yesB =
      textQuestion("q3", relevance = EditorRelevance("q1", RelevanceOperator.EQUALS, "yes"))
    val noA = textQuestion("q4", relevance = EditorRelevance("q1", RelevanceOperator.EQUALS, "no"))
    val trunkEnd = textQuestion("q5")
    val form = EditorForm("f", "Form", listOf(q1, yesA, yesB, noA, trunkEnd))
    val layout = FlowLayout(form.questions.size, FormFlowGraph.edges(form), form)

    // Same condition ("q1 == yes") shares row 1 in consecutive columns; "q1 == no" gets row 2.
    assertEquals(1, layout.slotRow(2))
    assertEquals(1, layout.slotRow(3))
    assertTrue(layout.slotCol(3) > layout.slotCol(2))
    assertEquals(2, layout.slotRow(4))
    // Following unconditional question returns to row 0 past the branched columns.
    assertEquals(0, layout.slotRow(5))
    assertTrue(layout.slotCol(5) > layout.slotCol(3))
    assertEquals(2, layout.maxRow)
  }

  @Test
  fun readOnlyMode_hasNoGhostColumnBeforeTheEnd() {
    val form = EditorForm("f", "Form", listOf(textQuestion("q1")))
    val edges = FormFlowGraph.edges(form)

    val editable = FlowLayout(form.questions.size, edges, form, includeGhostSlot = true)
    assertEquals(editable.ghostCol + 1, editable.endCol)

    val readOnly = FlowLayout(form.questions.size, edges, form, includeGhostSlot = false)
    assertEquals(readOnly.ghostCol, readOnly.endCol)
  }
}
