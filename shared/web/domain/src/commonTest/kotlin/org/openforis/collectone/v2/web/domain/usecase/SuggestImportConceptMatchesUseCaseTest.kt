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
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.library.ConceptDataType
import org.openforis.collectone.v2.app.domain.model.library.ConceptLink
import org.openforis.collectone.v2.app.domain.model.library.LibraryConcept
import org.openforis.collectone.v2.app.domain.model.library.LibraryStatus
import org.openforis.collectone.v2.app.domain.model.library.LocalizedText
import org.openforis.collectone.v2.web.domain.usecase.SuggestImportConceptMatchesUseCase.Match

class SuggestImportConceptMatchesUseCaseTest {
  private val suggest = SuggestImportConceptMatchesUseCase(SearchConceptsUseCase())

  private fun concept(
    id: String,
    label: String,
    type: ConceptDataType,
    organizationId: String = Organization.ALL_USERS_ID,
  ) =
    LibraryConcept(
      id = id,
      organizationId = organizationId,
      label = LocalizedText.en(label),
      dataType = type,
      status = LibraryStatus.STABLE,
    )

  private val plotArea = concept("core.plot_area", "Plot area", ConceptDataType.DECIMAL)
  private val plotName = concept("core.plot_name", "Plot name", ConceptDataType.TEXT)
  private val farmerName = concept("core.farmer_name", "Farmer name", ConceptDataType.TEXT)
  private val shadeTrees =
    concept("org.kfs.shade_tree_count", "Shade trees", ConceptDataType.INTEGER, "kfs")
  private val concepts = listOf(shadeTrees, plotArea, plotName, farmerName)

  private fun matches(vararg questions: EditorQuestion): List<Match> =
    suggest(questions.toList(), concepts, organizationId = "kfs", boostedConceptIds = emptySet())

  @Test
  fun matchesByLabel_thenByDataName_andSkipsNotesAndLinkedQuestions() {
    val byName = EditorQuestion("q2", "farmer_name", EditorQuestionType.TEXT, "Zzyzx qwv")
    val byLabel = EditorQuestion("q4", "plot", EditorQuestionType.TEXT, "Plot name")

    assertEquals(
      listOf(Match(byName, farmerName, isStrong = true), Match(byLabel, plotName, isStrong = true)),
      matches(
        EditorQuestion("q1", "note", EditorQuestionType.NOTE, "Plot name"),
        byName,
        EditorQuestion(
          "q3",
          "linked",
          EditorQuestionType.TEXT,
          "Plot name",
          conceptLink = ConceptLink(plotName.id),
        ),
        byLabel,
      ),
    )
  }

  @Test
  fun offersAConceptOnlyForTheFirstQuestionThatMatchesIt() {
    val first = EditorQuestion("q1", "name", EditorQuestionType.TEXT, "Farmer name")
    val second = EditorQuestion("q2", "farmer_name", EditorQuestionType.TEXT, "Zzyzx qwv")

    assertEquals(listOf(Match(first, farmerName, isStrong = true)), matches(first, second))
  }

  @Test
  fun looserMatchesAreNotStrong_andOnlyConceptsOfACompatibleTypeMatch() {
    val area =
      EditorQuestion(
        "q1",
        "area",
        EditorQuestionType.NUMBER,
        "Plot area",
        decimalPlaces = EditorQuestion.DEFAULT_DECIMAL_PLACES,
      )
    val count = EditorQuestion("q2", "count", EditorQuestionType.NUMBER, "Trees (shade)")

    val found =
      matches(area, count, EditorQuestion("q3", "remarks", EditorQuestionType.TEXT, "Qwv"))

    assertEquals(listOf(plotArea, shadeTrees), found.map { it.concept })
    assertTrue(found[0].isStrong)
    assertFalse(found[1].isStrong)
  }
}
