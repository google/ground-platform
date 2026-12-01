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

import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.library.LibraryConcept

/**
 * Finds the dictionary concept each question of an imported Form most likely stands for. Pure.
 *
 * Only questions without a concept link are matched, and notes never are. A question is searched by
 * its label first (boosting the organization's concepts and those given as boosted), then by its
 * data name with underscores as spaces. A fuzzy hit weaker than [MIN_FUZZY_SCORE] is dropped, and a
 * concept is offered for the first question that matches it only.
 */
class SuggestImportConceptMatchesUseCase(private val searchConcepts: SearchConceptsUseCase) {
  /** [concept] matched for [question]. */
  data class Match(
    val question: EditorQuestion,
    val concept: LibraryConcept,
    /** Whether the match is exact or near-exact, rather than a looser one worth a second look. */
    val isStrong: Boolean,
  )

  operator fun invoke(
    questions: List<EditorQuestion>,
    concepts: List<LibraryConcept>,
    organizationId: String?,
    boostedConceptIds: Set<String>,
  ): List<Match> =
    questions
      .filter { it.conceptLink == null && it.type != EditorQuestionType.NOTE }
      .mapNotNull { question ->
        val best =
          searchConcepts(
              concepts,
              question.label,
              SearchConceptsUseCase.SearchOptions(
                questionType = question.type,
                limit = 1,
                organizationId = organizationId,
                boostedConceptIds = boostedConceptIds,
              ),
            )
            .firstOrNull()
            ?: searchConcepts(
                concepts,
                question.name.replace('_', ' '),
                SearchConceptsUseCase.SearchOptions(questionType = question.type, limit = 1),
              )
              .firstOrNull()
            ?: return@mapNotNull null
        if (best.kind == ConceptMatchKind.FUZZY && best.score < MIN_FUZZY_SCORE) {
          return@mapNotNull null
        }
        Match(
          question = question,
          concept = best.concept,
          isStrong = best.kind == ConceptMatchKind.EXACT || best.kind == ConceptMatchKind.PREFIX,
        )
      }
      .distinctBy { it.concept.id }

  private companion object {
    /** Weakest fuzzy match offered (a single typo in a label word). */
    const val MIN_FUZZY_SCORE = 18.0
  }
}
