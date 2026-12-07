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

// Edits to one question's or section's settings that follow a rule: default display logic, and the
// limits on decimal places and validation.

/**
 * This Form with question [key] shown only when the closest earlier question it can refer to has
 * its default answer (see [EditorRelevance.defaultFor]), replacing any display logic it had.
 * Unchanged when there is no such earlier question.
 */
fun EditorForm.withDefaultRelevance(key: String, datasets: List<EditorDataset>): EditorForm {
  val source = eligibleRelevanceSources(key).lastOrNull() ?: return this
  val relevance = EditorRelevance.defaultFor(source, datasets)
  return copy(
    questions = questions.map { if (it.key == key) it.copy(relevance = relevance) else it }
  )
}

/**
 * This Form with section [sectionId] shown only when the closest question asked before it has its
 * default answer (see [EditorRelevance.defaultFor]). Unchanged when the section already has display
 * logic or there is no such question.
 */
fun EditorForm.withDefaultSectionRelevance(
  sectionId: String,
  datasets: List<EditorDataset>,
): EditorForm {
  if (section(sectionId)?.relevance != null) return this
  val source = eligibleSectionRelevanceSources(sectionId).lastOrNull() ?: return this
  val relevance = EditorRelevance.defaultFor(source, datasets)
  return copy(
    sections = sections.map { if (it.id == sectionId) it.copy(relevance = relevance) else it }
  )
}

/** This question with [decimalPlaces], kept within 0 and [EditorQuestion.MAX_DECIMAL_PLACES]. */
fun EditorQuestion.withDecimalPlaces(decimalPlaces: Int): EditorQuestion =
  copy(decimalPlaces = decimalPlaces.coerceIn(0, EditorQuestion.MAX_DECIMAL_PLACES))

/**
 * This question with its validation replaced by [transform] of it (of an empty one when it has
 * none). Validation that ends up empty is removed. An edit that removes the last custom rule
 * ([EditorValidation.usesCustomRule]) also removes the error message written for it, so it doesn't
 * stay behind as the message of the predefined rules.
 */
fun EditorQuestion.withValidation(
  transform: (EditorValidation) -> EditorValidation
): EditorQuestion {
  val before = validation ?: EditorValidation()
  val edited = transform(before)
  val updated =
    if (before.usesCustomRule && !edited.usesCustomRule) edited.copy(message = "") else edited
  return copy(validation = updated.takeIf { it != EditorValidation() })
}
