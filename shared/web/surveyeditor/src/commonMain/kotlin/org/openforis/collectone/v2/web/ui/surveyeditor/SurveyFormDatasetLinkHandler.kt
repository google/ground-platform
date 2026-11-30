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
package org.openforis.collectone.v2.web.ui.surveyeditor

import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.SaveToMode
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftForms
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection

/**
 * [FormDatasetLinkActions] of the Survey editor: the datasets Forms add features to or update, and
 * datasets created for choice questions. Changes made from a Form are recorded on its undo stack.
 */
internal class SurveyFormDatasetLinkHandler(private val session: SurveyDraftSession) :
  FormDatasetLinkActions {
  override fun createDatasetForForm(formKey: String, kind: DatasetKind?, open: Boolean) =
    session.editForForm(formKey) { createDatasetForForm(formKey, kind, open) }

  override fun createDatasetForChoiceQuestion(
    formKey: String,
    questionIndex: Int,
    kind: DatasetKind,
  ) = session.editForForm(formKey) { createDatasetForChoiceQuestion(formKey, questionIndex, kind) }

  override fun createDatasetForChoiceQuestion(questionIndex: Int, kind: DatasetKind) {
    val currentFormKey =
      (session.section as? SurveyEditorSection.Form)?.key
        ?: session.draft.forms.firstOrNull()?.key
        ?: return
    createDatasetForChoiceQuestion(currentFormKey, questionIndex, kind)
  }

  override fun createFormForDataset(datasetKey: String, open: Boolean) {
    val activeFormKey = if (!open) (session.section as? SurveyEditorSection.Form)?.key else null
    val block: SurveyDraftEdits.() -> Unit = {
      SurveyDraftForms.addForDataset(toDraft(), datasetKey)?.let { (updated, formKey) ->
        setDraft(updated)
        if (open) section = SurveyEditorSection.Form(formKey)
      }
    }
    if (activeFormKey != null) {
      session.editForForm(activeFormKey, block)
    } else {
      session.edit(block)
    }
  }

  override fun setFormSaveToMode(formKey: String, mode: SaveToMode) {
    if (session.draft.forms.none { it.key == formKey }) return
    session.editForForm(formKey) {
      setDraft(SurveyDraftForms.withSaveToMode(toDraft(), formKey, mode, defaultNames::dataset))
    }
  }

  override fun unlinkDataset(datasetKey: String) {
    val targetFormKey =
      session.draft.datasets.firstOrNull { it.key == datasetKey }?.linkedFormKey
        ?: (session.section as? SurveyEditorSection.Form)?.key
    if (targetFormKey != null) {
      session.editForForm(targetFormKey) {
        updateDataset(datasetKey) { it.copy(linkedFormKey = null) }
      }
    } else {
      session.updateDataset(datasetKey) { it.copy(linkedFormKey = null) }
    }
  }
}
