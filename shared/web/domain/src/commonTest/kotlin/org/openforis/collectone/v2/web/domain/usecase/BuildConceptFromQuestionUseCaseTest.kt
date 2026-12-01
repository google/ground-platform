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
package org.openforis.collectone.v2.web.domain.usecase

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.openforis.collectone.v2.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.v2.app.domain.model.editor.EditorChoice
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.library.CodeListItem
import org.openforis.collectone.v2.app.domain.model.library.ConceptAggregation
import org.openforis.collectone.v2.app.domain.model.library.ConceptDataType
import org.openforis.collectone.v2.app.domain.model.library.LibraryConcept
import org.openforis.collectone.v2.app.domain.model.library.LibraryStatus
import org.openforis.collectone.v2.app.domain.model.library.LocalizedText
import org.openforis.collectone.v2.web.domain.usecase.BuildConceptFromQuestionUseCase.Result

class BuildConceptFromQuestionUseCaseTest {
  private val build = BuildConceptFromQuestionUseCase()

  private fun built(question: EditorQuestion): LibraryConcept =
    assertIs<Result.Built>(build(question, "kfs")).concept

  @Test
  fun numberQuestion_makesASummedDraftConceptNamedAfterTheLabel_describedByTheHint() {
    val question =
      EditorQuestion(
        "q1",
        "trees",
        EditorQuestionType.NUMBER,
        "  Trees planted (2024) ",
        hint = " Count every seedling ",
      )

    assertEquals(
      LibraryConcept(
        id = "org.kfs.trees_planted_2024",
        organizationId = "kfs",
        label = LocalizedText.en("Trees planted (2024)"),
        dataType = ConceptDataType.INTEGER,
        description = LocalizedText.en("Count every seedling"),
        aggregation = ConceptAggregation.SUM,
        status = LibraryStatus.DRAFT,
      ),
      built(question),
    )
    val decimal = built(question.copy(decimalPlaces = 2, hint = "  "))
    assertEquals(ConceptDataType.DECIMAL, decimal.dataType)
    assertEquals(LocalizedText(), decimal.description)
  }

  @Test
  fun textQuestion_isNotAggregated() {
    val concept = built(EditorQuestion("q1", "owner", EditorQuestionType.TEXT, "Owner"))

    assertEquals(ConceptDataType.TEXT, concept.dataType)
    assertEquals(ConceptAggregation.NONE, concept.aggregation)
    assertTrue(concept.codeList.isEmpty())
  }

  @Test
  fun selectQuestion_codesEachChoiceInOrder() {
    val concept =
      built(
        EditorQuestion(
          "q1",
          "season",
          EditorQuestionType.SELECT_MULTIPLE,
          "Season",
          choices =
            listOf(
              EditorChoice("main", "Main crop", code = "MAIN"),
              EditorChoice("Fly Crop!", ""),
              EditorChoice("", "Off season"),
              EditorChoice("", ""),
            ),
        )
      )

    assertEquals(ConceptDataType.SELECT_MULTIPLE, concept.dataType)
    assertEquals(ConceptAggregation.COUNT_BY_CODE, concept.aggregation)
    assertEquals(
      listOf(
        CodeListItem("MAIN", LocalizedText.en("Main crop")),
        CodeListItem("fly_crop", LocalizedText.en("Fly Crop!")),
        CodeListItem("off_season", LocalizedText.en("Off season")),
        CodeListItem("value", LocalizedText.en("")),
      ),
      concept.codeList,
    )
  }

  @Test
  fun selectQuestionWithChoicesFromADataset_getsNoCodeList() {
    val concept =
      built(
        EditorQuestion(
          "q1",
          "species",
          EditorQuestionType.SELECT_ONE,
          "Species",
          choices = listOf(EditorChoice("a", "A", code = "x")),
          choiceDatasetId = "species",
          choiceSource = ChoiceSource.DATA_TABLE,
        )
      )

    assertTrue(concept.codeList.isEmpty())
    assertEquals(ConceptAggregation.COUNT_BY_CODE, concept.aggregation)
  }

  @Test
  fun blankLabel_andNotes_buildNothing() {
    assertEquals(
      Result.NoLabel,
      build(EditorQuestion("q1", "text", EditorQuestionType.TEXT, "   "), "kfs"),
    )
    assertEquals(
      Result.UnsupportedType,
      build(EditorQuestion("q1", "note", EditorQuestionType.NOTE, "Read this"), "kfs"),
    )
    // The label is checked first.
    assertEquals(
      Result.NoLabel,
      build(EditorQuestion("q1", "note", EditorQuestionType.NOTE, ""), "kfs"),
    )
  }
}
