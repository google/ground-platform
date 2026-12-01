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

import org.openforis.collectone.v2.app.domain.model.editor.ConceptLinking
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.library.CodeListItem
import org.openforis.collectone.v2.app.domain.model.library.ConceptAggregation
import org.openforis.collectone.v2.app.domain.model.library.LibraryConcept
import org.openforis.collectone.v2.app.domain.model.library.LibraryIds
import org.openforis.collectone.v2.app.domain.model.library.LibraryStatus
import org.openforis.collectone.v2.app.domain.model.library.LocalizedText

/**
 * Builds the draft dictionary concept an organization gets from one of its Form questions. Pure:
 * the caller adds the concept to the dictionary and links the question to it.
 *
 * The concept is named after the question's label and described by its hint (both as English text),
 * and takes the data type matching the question's type. A choice question with a manual list gets a
 * code list with one value per choice, in order: the choice's code if it has one, else a name made
 * from its value (or its label when the value is blank). Choice concepts are counted by code,
 * number concepts summed, and others not aggregated.
 */
class BuildConceptFromQuestionUseCase {
  /** The concept built from a question, or why none can be. */
  sealed interface Result {
    /** [concept] is ready to be added to the dictionary. */
    data class Built(val concept: LibraryConcept) : Result

    /** The question has no label to name the concept after. */
    data object NoLabel : Result

    /** No concept type matches the question's type (a note). */
    data object UnsupportedType : Result
  }

  operator fun invoke(question: EditorQuestion, organizationId: String): Result {
    val label = question.label.trim()
    if (label.isEmpty()) return Result.NoLabel
    val dataType =
      ConceptLinking.conceptTypeFor(question.type, question.decimalPlaces)
        ?: return Result.UnsupportedType
    val name = LibraryIds.nameFrom(label)
    val codeList =
      if (dataType.hasCodeList && !question.usesDatasetChoices) {
        question.choices.map { choice ->
          CodeListItem(
            code =
              choice.code ?: LibraryIds.nameFrom(choice.value.ifBlank { choice.label }, "value"),
            label = LocalizedText.en(choice.label.ifBlank { choice.value }),
          )
        }
      } else {
        emptyList()
      }
    return Result.Built(
      LibraryConcept(
        id = LibraryIds.organizationEntryId(organizationId, name),
        organizationId = organizationId,
        label = LocalizedText.en(label),
        dataType = dataType,
        description =
          LocalizedText.en(question.hint.trim()).takeUnless { question.hint.isBlank() }
            ?: LocalizedText(),
        codeList = codeList,
        aggregation =
          when {
            dataType.hasCodeList -> ConceptAggregation.COUNT_BY_CODE
            question.type.isNumeric -> ConceptAggregation.SUM
            else -> ConceptAggregation.NONE
          },
        status = LibraryStatus.DRAFT,
      )
    )
  }
}
