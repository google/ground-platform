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

import kotlinx.coroutines.flow.StateFlow
import org.openforis.collectone.v2.app.domain.importer.ImportedForm
import org.openforis.collectone.v2.app.domain.model.editor.SurveyFormTemplates
import org.openforis.collectone.v2.app.domain.model.editor.withPurpose
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftForms
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.v2.web.domain.usecase.ImportFormIntoDraftUseCase
import org.openforis.collectone.v2.web.ui.formeditor.FormLibraryContext

/**
 * [FormCatalogActions] of the Survey editor: adding Forms (blank, imported with
 * [importFormIntoDraft], or from the library in [libraryContext]), deleting, and reordering them.
 * [onFormImported] and [onFormDeleted] let the owner follow up on the Form's editor.
 */
internal class SurveyFormCatalogHandler(
  private val session: SurveyDraftSession,
  private val libraryContext: StateFlow<FormLibraryContext>,
  private val importFormIntoDraft: ImportFormIntoDraftUseCase,
  private val onFormImported: (formKey: String) -> Unit,
  private val onFormDeleted: (formKey: String) -> Unit,
) : FormCatalogActions {
  override fun addForm() = session.edit {
    val (updated, formKey) = SurveyDraftForms.addBlank(toDraft(), defaultNames.form)
    setDraft(updated)
    section = SurveyEditorSection.Form(formKey)
  }

  override fun addFormFromTemplate(templateId: String, openDataset: Boolean): String? {
    val template = libraryContext.value.library.formTemplate(templateId) ?: return null
    var formKey: String? = null
    session.edit {
      val (updated, key) = SurveyFormTemplates.addTemplate(toDraft(), template)
      forms = updated.forms
      datasets = updated.datasets
      nextId = updated.nextKeyId
      val linkedDataset = datasets.firstOrNull { it.linkedFormKey == key }
      section =
        if (openDataset && linkedDataset != null) SurveyEditorSection.Dataset(linkedDataset.key)
        else SurveyEditorSection.Form(key)
      formKey = key
    }
    return formKey
  }

  override fun addFormsForPurpose(
    packId: String,
    starterTemplateId: String,
    programIds: List<String>,
  ): String? {
    val library = libraryContext.value.library
    val pack = library.purposePack(packId) ?: return null
    val starter = pack.starterTemplate(starterTemplateId)
    val templates = starter.formTemplateIds.mapNotNull(library::formTemplate)
    if (templates.isEmpty()) return null
    var firstKey: String? = null
    session.edit {
      val (updated, key) = SurveyDraftForms.addFromTemplates(toDraft(), templates)
      setDraft(updated)
      firstKey = key
      key?.let { section = SurveyEditorSection.Form(it) }
    }
    session.updateDetails { it.withPurpose(packId, programIds) }
    return firstKey
  }

  override fun importForm(imported: ImportedForm): String {
    var formKey = ""
    session.edit {
      val library = libraryContext.value.library
      val (updated, key) = importFormIntoDraft(toDraft(), imported) { library.concept(it) != null }
      setDraft(updated)
      formKey = key
      section = SurveyEditorSection.Form(key)
    }
    if (formKey.isNotEmpty()) onFormImported(formKey)
    return formKey
  }

  override fun deleteForm(key: String) {
    session.edit {
      val index = forms.indexOfFirst { it.key == key }
      if (index < 0) return@edit
      setDraft(SurveyDraftForms.delete(toDraft(), key))
      section =
        forms.getOrNull(index.coerceAtMost(forms.lastIndex))?.let {
          SurveyEditorSection.Form(it.key)
        } ?: SurveyEditorSection.Details
    }
    onFormDeleted(key)
  }

  override fun moveForm(key: String, toIndex: Int) = session.edit {
    setDraft(SurveyDraftForms.move(toDraft(), key, toIndex))
  }
}
