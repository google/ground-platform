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
package org.openforis.collectone.app.domain.model.editor.structure

import org.openforis.collectone.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.app.domain.model.editor.EditorChoice
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EditorRelevance
import org.openforis.collectone.app.domain.model.editor.EditorSaveTo
import org.openforis.collectone.app.domain.model.editor.GeometryCapture
import org.openforis.collectone.app.domain.model.editor.MediaSource
import org.openforis.collectone.app.domain.model.editor.RelevanceOperator
import org.openforis.collectone.app.domain.model.editor.SaveToRules
import org.openforis.collectone.app.domain.model.editor.StatusConditionSubject
import org.openforis.collectone.app.domain.validation.rules.ValidationRules

// The Form editor's structural edits (inserting, copying, moving, retyping, and removing questions
// and sections) as functions of the Form, so FormEditorViewModel only decides what to select and
// records the result for undo. They're pure apart from the key counter they're given.

/**
 * Display logic [relevance] adapted to its source [key] being retyped to a type whose operators are
 * [allowed]: an operator the type doesn't offer falls back to its first one, with no value.
 */
private fun EditorRelevance?.afterSourceRetyped(
  key: String,
  allowed: List<RelevanceOperator>,
): EditorRelevance? =
  if (this != null && sourceQuestionKey == key && operator !in allowed) {
    copy(operator = allowed.first(), value = "")
  } else {
    this
  }

/**
 * Retypes question [key] to [type], dropping the settings the new type can't have (choices and
 * choice datasets, decimal places, geometry capture, media source, `required` on read-only types)
 * and adapting its validation. Questions whose display logic, and status rules whose condition,
 * test [key] with an operator the new type doesn't offer fall back to the type's first operator
 * with an empty value, as do sections whose display logic does; a Note leaves the save-to mapping,
 * and a non-geometry type stops feeding the feature geometry.
 */
fun EditorForm.retypingQuestion(
  key: String,
  type: EditorQuestionType,
  defaultChoices: () -> List<EditorChoice>,
): EditorForm {
  val allowed = RelevanceOperator.availableFor(type)
  return copy(
    questions =
      questions.map { q ->
        if (q.key == key) {
          q.retypedTo(type, defaultChoices)
        } else {
          q.copy(relevance = q.relevance.afterSourceRetyped(key, allowed))
        }
      },
    sections = sections.map { it.copy(relevance = it.relevance.afterSourceRetyped(key, allowed)) },
    saveTo = saveTo.afterTypeChange(key, type),
  )
}

private fun EditorQuestion.retypedTo(
  type: EditorQuestionType,
  defaultChoices: () -> List<EditorChoice>,
): EditorQuestion =
  copy(
    type = type,
    choices = if (type.hasChoices && choices.isEmpty()) defaultChoices() else choices,
    choiceDatasetId = if (type.hasChoices) choiceDatasetId else null,
    choiceSource = if (type.hasChoices) choiceSource else ChoiceSource.MANUAL,
    allowAddEntity = if (type.hasChoices) allowAddEntity else false,
    required = required && !type.isReadOnly,
    useAsLabel = useAsLabel && type.canLabelMapFeature,
    validation = ValidationRules.adaptToType(this.type, type, validation),
    decimalPlaces =
      when {
        !type.isNumeric -> 0
        this.type.isNumeric -> decimalPlaces
        else -> EditorQuestion.DEFAULT_DECIMAL_PLACES
      },
    capture = if (type.isGeometry) capture else GeometryCapture.GPS_ONLY,
    mediaSource = if (type.isMedia) mediaSource else MediaSource.CAPTURE_OR_UPLOAD,
  )

private fun EditorSaveTo.afterTypeChange(key: String, type: EditorQuestionType): EditorSaveTo {
  if (type == EditorQuestionType.NOTE) return withoutQuestion(key)
  val allowed = RelevanceOperator.availableFor(type)
  val updatedMapping =
    if (!type.isGeometry && propertyFor(key) == SaveToRules.GEOMETRY_PROPERTY) {
      withMapping(key, null)
    } else {
      this
    }
  return updatedMapping.copy(
    status =
      updatedMapping.status.copy(
        rules =
          updatedMapping.status.rules.map { rule ->
            if (
              rule.subject == StatusConditionSubject.QUESTION &&
                rule.questionKey == key &&
                rule.operator !in allowed
            ) {
              rule.copy(operator = allowed.first(), value = "")
            } else {
              rule
            }
          }
      )
  )
}
