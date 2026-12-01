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
package org.openforis.collectone.v2.app.domain.model.editor

import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.v2.app.domain.model.library.CodeListItem
import org.openforis.collectone.v2.app.domain.model.library.ConceptDataType
import org.openforis.collectone.v2.app.domain.model.library.ConceptLink
import org.openforis.collectone.v2.app.domain.model.library.LibraryConcept
import org.openforis.collectone.v2.app.domain.model.library.LocalizedText

/** Unlinking questions from concepts, and linking several questions or a concept made from one. */
class ConceptLinkingEditsTest {
  private fun concept(id: String, type: ConceptDataType, codes: List<String> = emptyList()) =
    LibraryConcept(
      id = id,
      organizationId = "kfs",
      label = LocalizedText.en(id),
      dataType = type,
      codeList = codes.map { CodeListItem(it, LocalizedText.en(it)) },
    )

  private val plotName = concept("core.plot_name", ConceptDataType.TEXT)
  private val farmerName = concept("core.farmer_name", ConceptDataType.TEXT)

  private val season =
    EditorQuestion(
      "q1",
      "season",
      EditorQuestionType.SELECT_ONE,
      "Season",
      choices = listOf(EditorChoice("main", "Main", code = "old"), EditorChoice("fly", "Fly")),
    )

  @Test
  fun unlink_dropsTheLinkAndTheChoiceCodes() {
    val linked = season.copy(conceptLink = ConceptLink(plotName.id))

    assertEquals(
      season.copy(choices = listOf(EditorChoice("main", "Main"), EditorChoice("fly", "Fly"))),
      ConceptLinking.unlink(linked),
    )
  }

  @Test
  fun linkAll_linksEachQuestionInOrder_seeingTheNamesGivenBefore() {
    val form =
      EditorForm(
        "f",
        "F",
        listOf(
          EditorQuestion("q1", "text", EditorQuestionType.TEXT, "Plot name"),
          EditorQuestion("q2", "text_2", EditorQuestionType.TEXT, "Farmer name"),
          EditorQuestion("q3", "text_3", EditorQuestionType.TEXT, "Also the plot name"),
          EditorQuestion("q4", "other", EditorQuestionType.TEXT, "Other"),
        ),
      )

    val edited =
      ConceptLinking.linkAll(
        form,
        listOf("q1" to plotName, "missing" to farmerName, "q2" to farmerName, "q3" to plotName),
        language = "en",
      )

    assertEquals(
      listOf(ConceptLink(plotName.id), ConceptLink(farmerName.id), ConceptLink(plotName.id), null),
      edited.questions.map { it.conceptLink },
    )
    assertEquals(
      listOf("plot_name", "farmer_name", "plot_name_2", "other"),
      edited.questions.map { it.name },
    )
    assertEquals(form, ConceptLinking.linkAll(form, emptyList(), language = "en"))
  }

  @Test
  fun linkToConceptMadeFrom_codesTheChoicesInOrder() {
    val made = concept("org.kfs.season", ConceptDataType.SELECT_ONE, codes = listOf("main"))

    val linked = ConceptLinking.linkToConceptMadeFrom(season, made)

    assertEquals(ConceptLink.to(made), linked.conceptLink)
    assertEquals(listOf("main", null), linked.choices.map { it.code })
  }

  @Test
  fun linkToConceptMadeFrom_withoutACodeList_keepsTheChoices() {
    val made = concept("org.kfs.season", ConceptDataType.SELECT_ONE)

    assertEquals(
      season.copy(conceptLink = ConceptLink.to(made)),
      ConceptLinking.linkToConceptMadeFrom(season, made),
    )
  }
}
