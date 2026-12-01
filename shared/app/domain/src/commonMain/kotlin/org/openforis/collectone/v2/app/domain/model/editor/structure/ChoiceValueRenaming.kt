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
package org.openforis.collectone.v2.app.domain.model.editor.structure

import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorRelevance
import org.openforis.collectone.v2.app.domain.model.editor.EditorSaveTo
import org.openforis.collectone.v2.app.domain.model.editor.StatusConditionSubject

// The Form editor's structural edits (inserting, copying, moving, retyping, and removing questions
// and sections) as functions of the Form, so FormEditorViewModel only decides what to select and
// records the result for undo. They're pure apart from the key counter they're given.

/**
 * This Form with choice value [oldValue] of question [key] renamed to [newValue] wherever it is
 * referred to: the display logic of questions and sections that compare against it, the parent
 * values of the choices of questions cascading from [key], and the status rules that test [key]
 * against it.
 */
fun EditorForm.withChoiceValueRenamed(
  key: String,
  oldValue: String,
  newValue: String,
): EditorForm {
  fun EditorRelevance?.renamed(): EditorRelevance? =
    if (this != null && sourceQuestionKey == key && value == oldValue) copy(value = newValue)
    else this
  val cascadeChildKeys = cascadeChildrenOf(key).map { it.key }.toSet()
  return copy(
    questions =
      questions.map { q ->
        val renamed =
          q.copy(
            relevance = q.relevance.renamed(),
            requiredCondition = q.requiredCondition.renamed(),
            validation = q.validation?.let { v -> v.copy(condition = v.condition.renamed()) },
          )
        if (q.key in cascadeChildKeys) {
          renamed.copy(
            choices =
              renamed.choices.map { c ->
                if (c.parentValue == oldValue) c.copy(parentValue = newValue) else c
              }
          )
        } else {
          renamed
        }
      },
    sections = sections.map { it.copy(relevance = it.relevance.renamed()) },
    saveTo = saveTo.withStatusValueRenamed(key, oldValue, newValue),
  )
}

/** These save-to settings with status rules testing question [key] against [oldValue] renamed. */
private fun EditorSaveTo.withStatusValueRenamed(
  key: String,
  oldValue: String,
  newValue: String,
): EditorSaveTo =
  copy(
    status =
      status.copy(
        rules =
          status.rules.map { rule ->
            if (
              rule.subject == StatusConditionSubject.QUESTION &&
                rule.questionKey == key &&
                rule.value == oldValue
            ) {
              rule.copy(value = newValue)
            } else {
              rule
            }
          }
      )
  )
