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
package org.openforis.collectone.web.ui.text

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.openforis.collectone.web.domain.model.editor.DataTableImporter
import org.openforis.collectone.web.domain.model.editor.DateOrder

/** The English text of the Survey editor's data table import notes and sampling problems. */
class SurveyEditorTextTest {

  private fun english(text: EditorText): String = runBlocking {
    when (text) {
      is EditorText.Resource -> getString(text.res, *text.args.toTypedArray())
      is EditorText.Plural -> getPluralString(text.res, text.quantity, *text.args.toTypedArray())
      is EditorText.Verbatim -> text.text
      is EditorText.Localized -> text.text.resolveString()
    }
  }

  private fun importNotes(csv: String, dateOrder: DateOrder = DateOrder.DAY_FIRST) =
    DataTableImporter.plan("trees.csv", csv, dateOrder).notes.map { english(it.toEditorText()) }

  @Test
  fun dateOrderLabels() {
    assertEquals(
      listOf("Day first", "Month first"),
      DateOrder.entries.map { runBlocking { getString(it.labelRes) } },
    )
  }

  @Test
  fun importNotes_emptyFiles() {
    assertEquals(listOf("The file is empty."), importNotes(""))
    assertEquals(listOf("The file has a header row but no data rows."), importNotes("id,name\n"))
  }

  @Test
  fun importNotes_raggedRowsAndRepeatedIds() {
    assertEquals(
      listOf(
        "2 rows have a different number of columns than the header. Missing cells are left " +
          "blank and extra cells are dropped.",
        "The id column has blank or repeated values, so a new Row ID column is added.",
      ),
      importNotes("id,name\n1,A,extra\n1\n"),
    )
  }

  @Test
  fun importNotes_ambiguousDates() {
    assertEquals(
      listOf("Dates in \"Visited\" could be day or month first. They're read as MM/DD/YYYY."),
      importNotes("name,Visited\nA,03/04/2025\n", DateOrder.MONTH_FIRST),
    )
  }
}
