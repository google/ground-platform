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
package org.openforis.collectone.web.ui.formeditor

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import org.openforis.collectone.app.domain.model.editor.ChoiceColors
import org.openforis.collectone.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EditorChoice
import org.openforis.collectone.app.domain.model.editor.EditorChoiceImage
import org.openforis.collectone.app.domain.model.editor.addingChoice
import org.openforis.collectone.app.domain.model.editor.hasOnlyPlaceholderChoices
import org.openforis.collectone.app.domain.model.editor.isAcceptedForChoice
import org.openforis.collectone.app.domain.model.editor.storedHex
import org.openforis.collectone.app.domain.model.editor.withAllowAddEntity
import org.openforis.collectone.app.domain.model.editor.withChoiceDataset
import org.openforis.collectone.app.domain.model.editor.withChoiceReplaced
import org.openforis.collectone.app.domain.model.editor.withChoiceSource
import org.openforis.collectone.app.domain.model.editor.withImportedChoices
import org.openforis.collectone.app.domain.model.editor.withLabel
import org.openforis.collectone.app.domain.usecase.ChoiceListImporter
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.web.domain.repository.SurveyDraftEditingRepository

/**
 * ViewModel for editing a select question's choices, dataset source, and cascading parent in
 * [draftEditing].
 */
class FormChoicesViewModel(
  private val formKey: String,
  private val draftEditing: SurveyDraftEditingRepository,
  private val libraryFlow: StateFlow<FormLibraryContext>,
  private val createDatasetForChoiceQuestionCallback:
    ((questionIndex: Int, kind: DatasetKind) -> Unit)? =
    null,
  private val coroutineScope: CoroutineScope = viewModelScopeOn(ViewModelDispatcher),
) : ViewModel(coroutineScope), ChoiceActions {

  override fun setChoiceSource(key: String, source: ChoiceSource) =
    draftEditing.updateFormQuestion(formKey, key) {
      it.withChoiceSource(source, draftEditing.datasetsForForm(formKey))
    }

  override fun setChoiceDataset(key: String, datasetId: String?) =
    draftEditing.updateFormQuestion(formKey, key) {
      it.withChoiceDataset(datasetId, draftEditing.datasetsForForm(formKey))
    }

  override fun setAllowAddEntity(key: String, allow: Boolean) =
    draftEditing.updateFormQuestion(formKey, key) { it.withAllowAddEntity(allow) }

  override fun updateChoiceLabel(key: String, index: Int, label: String) {
    val question = draftEditing.form(formKey).find(key) ?: return
    val old = question.choices.getOrNull(index) ?: return
    val library = libraryFlow.value
    val activeLang = draftEditing.activeLanguage(formKey, library)
    val defaultLang = draftEditing.defaultLanguage(library)
    updateChoice(key, index, old.withLabel(label, activeLang, defaultLang))
  }

  override fun updateChoice(key: String, index: Int, choice: EditorChoice) =
    draftEditing.mutateForm(formKey) { it.withChoiceReplaced(key, index, choice) }

  override fun addChoice(key: String) =
    draftEditing.updateFormQuestion(formKey, key) { it.addingChoice() }

  override fun removeChoice(key: String, index: Int) =
    draftEditing.updateFormQuestion(formKey, key) { q ->
      q.copy(choices = q.choices.filterIndexed { i, _ -> i != index })
    }

  override fun moveChoice(key: String, fromIndex: Int, toIndex: Int) =
    draftEditing.updateFormQuestion(formKey, key) { q ->
      if (
        fromIndex !in q.choices.indices || toIndex !in q.choices.indices || fromIndex == toIndex
      ) {
        q
      } else {
        q.copy(choices = q.choices.toMutableList().apply { add(toIndex, removeAt(fromIndex)) })
      }
    }

  override fun setChoiceColor(key: String, index: Int, colorHex: String?) {
    val color = colorHex?.let { ChoiceColors.storedHex(it) ?: return }
    draftEditing.updateFormChoiceAt(formKey, key, index) { it.copy(colorHex = color) }
  }

  override fun setChoiceImage(key: String, index: Int, image: EditorChoiceImage?): Boolean {
    val valid =
      !draftEditing.isReadOnly &&
        (image == null || image.isAcceptedForChoice) &&
        draftEditing.form(formKey).find(key)?.choices?.getOrNull(index) != null
    if (valid) {
      draftEditing.updateFormChoiceAt(formKey, key, index) { it.copy(image = image) }
    }
    return valid
  }

  override fun createDatasetForChoiceQuestion(questionIndex: Int, kind: DatasetKind) {
    if (draftEditing.isReadOnly) return
    if (createDatasetForChoiceQuestionCallback != null) {
      createDatasetForChoiceQuestionCallback.invoke(questionIndex, kind)
    } else {
      draftEditing.mutateForm(formKey) { form ->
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
    val idx = draftEditing.form(formKey).questions.indexOfFirst { it.key == key }
    if (idx >= 0) {
      createDatasetForChoiceQuestion(idx, kind)
    }
  }

  override fun updateQuestionParentKey(questionIndex: Int, parentQuestionKey: String) {
    val targetKey = draftEditing.form(formKey).questions.getOrNull(questionIndex)?.key ?: return
    updateQuestionParentKey(targetKey, parentQuestionKey)
  }

  override fun updateQuestionParentKey(key: String, parentQuestionKey: String) {
    draftEditing.mutateForm(formKey) { form ->
      form.copy(
        questions =
          form.questions.map { q ->
            if (q.key == key) q.copy(parentQuestionKey = parentQuestionKey) else q
          }
      )
    }
  }

  override fun updateChoiceParentValue(questionIndex: Int, choiceIndex: Int, parentValue: String) {
    val targetKey = draftEditing.form(formKey).questions.getOrNull(questionIndex)?.key ?: return
    updateChoiceParentValue(targetKey, choiceIndex, parentValue)
  }

  override fun updateChoiceParentValue(key: String, choiceIndex: Int, parentValue: String) {
    draftEditing.updateFormChoiceAt(formKey, key, choiceIndex) {
      it.copy(parentValue = parentValue)
    }
  }

  override fun importQuestionChoices(
    questionIndex: Int,
    importedChoices: List<EditorChoice>,
    append: Boolean,
  ) {
    val targetKey = draftEditing.form(formKey).questions.getOrNull(questionIndex)?.key ?: return
    importQuestionChoices(targetKey, importedChoices, append)
  }

  override fun importQuestionChoices(
    key: String,
    importedChoices: List<EditorChoice>,
    append: Boolean,
  ) =
    draftEditing.updateFormQuestion(formKey, key) {
      it.withImportedChoices(importedChoices, append)
    }

  override fun importChoicesFromFile(
    key: String,
    text: String,
    fileName: String,
  ): ChoiceFileImport {
    val question = draftEditing.form(formKey).find(key)
    val parsed =
      if (question != null) ChoiceListImporter.parseChoices(text, fileName) else emptyList()
    return when {
      question == null || parsed.isEmpty() -> ChoiceFileImport.NothingToImport
      question.choices.isNotEmpty() && !question.hasOnlyPlaceholderChoices ->
        ChoiceFileImport.NeedsConfirmation(parsed)
      else -> {
        importQuestionChoices(key, parsed, append = false)
        ChoiceFileImport.Replaced
      }
    }
  }

  /** Cancels this ViewModel's coroutine scope when used outside a ViewModelStore. */
  fun close() = coroutineScope.cancel()
}
