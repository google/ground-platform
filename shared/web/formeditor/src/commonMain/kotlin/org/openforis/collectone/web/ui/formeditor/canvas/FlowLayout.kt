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
package org.openforis.collectone.web.ui.formeditor.canvas

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.FlowEdge
import org.openforis.collectone.app.domain.model.editor.FormFlowGraph
import org.openforis.collectone.web.ui.formeditor.form

internal val CardWidth = 184.dp

internal val CardHeight = 312.dp

internal val StartButtonWidth = 148.dp

internal val StartButtonHeight = 48.dp

internal val TerminalWidth = 104.dp

internal val TerminalHeight = 56.dp

internal val SlotGap = 72.dp

private val CanvasPadding = 32.dp

private val BranchGap = 48.dp

internal val ArcInset = 22.dp

internal fun arcRise(span: Int): Dp = 36.dp + 24.dp * (span - 2).coerceIn(0, 6)

// ---------------------------------------------------------------------------------------------
// Flow canvas
// ---------------------------------------------------------------------------------------------

/**
 * Precomputed 2D Dp geometry for every flow slot (Start, questions, the end Ghost card, and End) on
 * the Form editor's horizontal DAG canvas.
 *
 * Layout invariants:
 * - Slot `0` (Start) sits at `(col = 0, row = 0)`. Unconditional trunk questions advance on `row =
 *   0`.
 * - Conditional questions (`question.relevance != null`) branch onto rows `>= 1` keyed by
 *   `(sourceQuestionKey, operator, value)`: sibling questions testing the exact same condition
 *   share a horizontal branch row in consecutive columns, whereas distinct conditions stack on
 *   separate rows.
 * - `trunkCol` advances past every branch column so subsequent unconditional questions return to
 *   `row = 0` to the right of earlier branches without horizontal overlap.
 * - [cardTop] reserves vertical headroom above `row = 0` for the tallest forward skip-arc (`span >
 *   1`).
 */
class FlowLayout(
  val questionCount: Int,
  val edges: List<FlowEdge>,
  val form: EditorForm? = null,
  val includeGhostSlot: Boolean = true,
) {
  val slotCount = questionCount + 2
  val endSlot = questionCount + 1
  private val maxRise: Dp = edges.filter { it.span > 1 }.maxOfOrNull { arcRise(it.span) } ?: 0.dp
  val cardTop: Dp = CanvasPadding + maxRise + 8.dp
  val midY: Dp = cardTop + CardHeight / 2

  fun width(slot: Int): Dp =
    when (slot) {
      0 -> StartButtonWidth
      endSlot -> TerminalWidth
      else -> CardWidth
    }

  fun height(slot: Int): Dp =
    when (slot) {
      0 -> StartButtonHeight
      endSlot -> TerminalHeight
      else -> CardHeight
    }

  private val slotCol = mutableMapOf<Int, Int>()
  private val slotRow = mutableMapOf<Int, Int>()

  val ghostCol: Int
  val endCol: Int
  val maxRow: Int

  init {
    slotCol[0] = 0
    slotRow[0] = 0

    var trunkCol = 0
    val branchRows = mutableMapOf<String, Int>()
    var nextBranchRow = 1
    val lastColInRow = mutableMapOf<Int, Int>()
    for (qIdx in 0 until questionCount) {
      val slot = qIdx + 1
      val relevance = form?.questions?.getOrNull(qIdx)?.relevance

      if (relevance == null || form == null) {
        // Main trunk: row 0, advance column
        trunkCol++
        slotCol[slot] = trunkCol
        slotRow[slot] = 0
        lastColInRow[0] = trunkCol
      } else {
        // Conditional branch!
        val sourceKey = relevance.sourceQuestionKey
        val sourceIndex = form.indexOf(sourceKey)
        val parentSlot = if (sourceIndex >= 0) FormFlowGraph.questionSlot(sourceIndex) else 0
        val parentCol = slotCol[parentSlot] ?: 0

        val branchKey = "${sourceKey}_${relevance.operator}_${relevance.value}"
        val branchRow = branchRows.getOrPut(branchKey) { nextBranchRow++ }
        val prevColOnRow = lastColInRow[branchRow] ?: parentCol
        val col = maxOf(parentCol + 1, prevColOnRow + 1)
        slotCol[slot] = col
        slotRow[slot] = branchRow
        lastColInRow[branchRow] = col
        trunkCol = maxOf(trunkCol, col)
      }
    }

    val maxQuestionsCol = slotCol.values.maxOrNull() ?: trunkCol
    ghostCol = maxOf(trunkCol + 1, maxQuestionsCol + 1)
    endCol = if (includeGhostSlot) ghostCol + 1 else ghostCol

    slotCol[endSlot] = endCol
    slotRow[endSlot] = 0

    maxRow = slotRow.values.maxOrNull() ?: 0
  }

  fun slotCol(slot: Int): Int = slotCol[slot] ?: 0

  fun slotRow(slot: Int): Int = slotRow[slot] ?: 0

  private fun colX(col: Int): Dp =
    if (col == 0) {
      CanvasPadding
    } else {
      CanvasPadding + StartButtonWidth + SlotGap + (CardWidth + SlotGap) * (col - 1)
    }

  private fun rowY(row: Int): Dp = cardTop + (CardHeight + BranchGap) * row

  fun slotX(slot: Int): Dp = colX(slotCol(slot))

  fun slotY(slot: Int): Dp = rowY(slotRow(slot)) + (CardHeight - height(slot)) / 2

  fun x(slot: Int): Dp = slotX(slot)

  fun top(slot: Int): Dp = slotY(slot)

  val ghostX: Dp = colX(ghostCol)
  val ghostY: Dp = rowY(0)

  val totalWidth: Dp = colX(endCol) + TerminalWidth + CanvasPadding
  val totalHeight: Dp = rowY(maxRow) + CardHeight + CanvasPadding + 32.dp
}
