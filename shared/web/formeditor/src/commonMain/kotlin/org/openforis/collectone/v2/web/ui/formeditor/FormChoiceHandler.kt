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
package org.openforis.collectone.v2.web.ui.formeditor

import org.openforis.collectone.v2.app.domain.model.editor.ChoiceColors
import org.openforis.collectone.v2.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EditorChoice
import org.openforis.collectone.v2.app.domain.model.editor.EditorChoiceImage
import org.openforis.collectone.v2.app.domain.model.editor.addingChoice
import org.openforis.collectone.v2.app.domain.model.editor.hasOnlyPlaceholderChoices
import org.openforis.collectone.v2.app.domain.model.editor.isAcceptedForChoice
import org.openforis.collectone.v2.app.domain.model.editor.storedHex
import org.openforis.collectone.v2.app.domain.model.editor.withAllowAddEntity
import org.openforis.collectone.v2.app.domain.model.editor.withChoiceDataset
import org.openforis.collectone.v2.app.domain.model.editor.withChoiceReplaced
import org.openforis.collectone.v2.app.domain.model.editor.withChoiceSource
import org.openforis.collectone.v2.app.domain.model.editor.withImportedChoices
import org.openforis.collectone.v2.app.domain.model.editor.withLabel
import org.openforis.collectone.v2.app.domain.usecase.ChoiceListImporter

/**
 * [ChoiceActions] of the Form editor: a select question's choices, the dataset they come from, and
 * cascading parents, applied to the Form of [session]. Datasets for choice questions are created
 * through [createDatasetForChoiceQuestionCallback] when the editor is part of a survey.
 */
internal class FormChoiceHandler(
  private val session: FormDraftSession,
  private val createDatasetForChoiceQuestionCallback:
    ((questionIndex: Int, kind: DatasetKind) -> Unit)?,
) : ChoiceActions {
  override fun setChoiceSource(key: String, source: ChoiceSource) =
    session.updateQuestion(key) { it.withChoiceSource(source, session.datasets) }

  override fun setChoiceDataset(key: String, datasetId: String?) =
    session.updateQuestion(key) { it.withChoiceDataset(datasetId, session.datasets) }

  override fun setAllowAddEntity(key: String, allow: Boolean) =
    session.updateQuestion(key) { it.withAllowAddEntity(allow) }

  /**
   * Updates a choice's label in the active language; in the survey's default language the choice's
   * value follows the label until it was edited by hand (see [withLabel]).
   */
  override fun updateChoiceLabel(key: String, index: Int, label: String) {
    val question = session.form.find(key) ?: return
    val old = question.choices.getOrNull(index) ?: return
    val state = session.uiState
    updateChoice(key, index, old.withLabel(label, state.activeLanguage, state.defaultLanguage))
  }

  /**
   * Replaces choice [index] on question [key]; a renamed value is followed by everything that
   * referred to it (see [withChoiceReplaced]).
   */
  override fun updateChoice(key: String, index: Int, choice: EditorChoice) = session.mutateForm {
    it.withChoiceReplaced(key, index, choice)
  }

  override fun addChoice(key: String) = session.updateQuestion(key) { it.addingChoice() }

  override fun removeChoice(key: String, index: Int) =
    session.updateQuestion(key) { q ->
      q.copy(choices = q.choices.filterIndexed { i, _ -> i != index })
    }

  override fun setChoiceColor(key: String, index: Int, colorHex: String?) {
    val color = colorHex?.let { ChoiceColors.storedHex(it) ?: return }
    session.updateChoiceAt(key, index) { it.copy(colorHex = color) }
  }

  override fun setChoiceImage(key: String, index: Int, image: EditorChoiceImage?): Boolean {
    if (session.isReadOnly) return false
    if (image != null && !image.isAcceptedForChoice) return false
    if (session.form.find(key)?.choices?.getOrNull(index) == null) return false
    session.updateChoiceAt(key, index) { it.copy(image = image) }
    return true
  }

  override fun createDatasetForChoiceQuestion(questionIndex: Int, kind: DatasetKind) {
    if (session.isReadOnly) return
    if (createDatasetForChoiceQuestionCallback != null) {
      createDatasetForChoiceQuestionCallback.invoke(questionIndex, kind)
    } else {
      session.mutateForm { form ->
        form.copy(
          questions =
            form.questions.mapIndexed { idx, q ->
              if (idx == questionIndex) {
                q.copy(
                  choiceSource =
                    if (kind == DatasetKind.MAP_LAYER) ChoiceSource.MAP_LAYER
                    else ChoiceSource.DATA_TABLE,
                  choiceDatasetId = "new_dataset",
                )
              } else q
            }
        )
      }
    }
  }

  override fun createDatasetForChoiceQuestion(key: String, kind: DatasetKind) {
    val idx = session.observedForm.questions.indexOfFirst { it.key == key }
    if (idx >= 0) {
      createDatasetForChoiceQuestion(idx, kind)
    }
  }

  override fun updateQuestionParentKey(questionIndex: Int, parentQuestionKey: String) {
    val targetKey = session.observedForm.questions.getOrNull(questionIndex)?.key ?: return
    updateQuestionParentKey(targetKey, parentQuestionKey)
  }

  override fun updateQuestionParentKey(key: String, parentQuestionKey: String) {
    session.mutateForm { form ->
      form.copy(
        questions =
          form.questions.map { q ->
            if (q.key == key) q.copy(parentQuestionKey = parentQuestionKey) else q
          }
      )
    }
  }

  override fun updateChoiceParentValue(questionIndex: Int, choiceIndex: Int, parentValue: String) {
    val targetKey = session.observedForm.questions.getOrNull(questionIndex)?.key ?: return
    updateChoiceParentValue(targetKey, choiceIndex, parentValue)
  }

  override fun updateChoiceParentValue(key: String, choiceIndex: Int, parentValue: String) {
    session.updateChoiceAt(key, choiceIndex) { it.copy(parentValue = parentValue) }
  }

  override fun importQuestionChoices(
    questionIndex: Int,
    importedChoices: List<EditorChoice>,
    append: Boolean,
  ) {
    val targetKey = session.observedForm.questions.getOrNull(questionIndex)?.key ?: return
    importQuestionChoices(targetKey, importedChoices, append)
  }

  override fun importQuestionChoices(
    key: String,
    importedChoices: List<EditorChoice>,
    append: Boolean,
  ) = session.updateQuestion(key) { it.withImportedChoices(importedChoices, append) }

  override fun importChoicesFromFile(
    key: String,
    text: String,
    fileName: String,
  ): ChoiceFileImport {
    val question = session.form.find(key) ?: return ChoiceFileImport.NothingToImport
    val parsed = ChoiceListImporter.parseChoices(text, fileName)
    if (parsed.isEmpty()) return ChoiceFileImport.NothingToImport
    if (question.choices.isNotEmpty() && !question.hasOnlyPlaceholderChoices) {
      return ChoiceFileImport.NeedsConfirmation(parsed)
    }
    importQuestionChoices(key, parsed, append = false)
    return ChoiceFileImport.Replaced
  }
}
