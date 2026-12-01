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
package org.openforis.collectone.v2.web.domain.model.editor

import org.openforis.collectone.v2.app.domain.model.editor.DatasetIds
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorFormTemplates
import org.openforis.collectone.v2.app.domain.model.editor.EditorSaveTo
import org.openforis.collectone.v2.app.domain.model.editor.FormDatasetLinks
import org.openforis.collectone.v2.app.domain.model.editor.FormIds
import org.openforis.collectone.v2.app.domain.model.editor.SaveToMode
import org.openforis.collectone.v2.app.domain.model.editor.SaveToRules
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.v2.app.domain.model.editor.SurveyFormTemplates
import org.openforis.collectone.v2.app.domain.model.editor.dataset
import org.openforis.collectone.v2.app.domain.model.editor.datasetCatalog
import org.openforis.collectone.v2.app.domain.model.editor.derivation.SurveyEditorDerivation
import org.openforis.collectone.v2.app.domain.model.editor.form
import org.openforis.collectone.v2.app.domain.model.editor.withDataset
import org.openforis.collectone.v2.app.domain.model.editor.withForm
import org.openforis.collectone.v2.app.domain.model.editor.withNewKey
import org.openforis.collectone.v2.app.domain.model.library.FormTemplate

/**
 * Adding, deleting, and reordering the Forms of a survey draft, and switching what their
 * submissions save to. Pure: each function returns the changed draft, with the key of what it
 * added.
 */
object SurveyDraftForms {
  /**
   * [draft] with a new blank Form titled [title] (made unique in the survey) and the dataset its
   * submissions add features to, and the Form's key.
   */
  fun addBlank(
    draft: SurveyEditorDraft,
    title: String,
    newFormId: () -> String = FormIds::newFormId,
  ): Pair<SurveyEditorDraft, String> {
    val uniqueTitle = FormDatasetLinks.uniqueTitle(title, draft.forms.map { it.form.title })
    val form = EditorFormTemplates.blank(newFormId(), uniqueTitle)
    val (withFormKey, formKey) = draft.withNewKey("f")
    val (keyed, datasetKey) = withFormKey.withNewKey("d")
    val dataset =
      FormDatasetLinks.newLinkedDataset(
        form = form,
        key = datasetKey,
        formKey = formKey,
        displayName = uniqueTitle,
        id = DatasetIds.forName(uniqueTitle, draft.datasets.map { it.id }),
      )
    val updated =
      keyed.copy(
        forms = draft.forms + SurveyEditorForm(formKey, form),
        datasets = draft.datasets + dataset,
      )
    return updated to formKey
  }

  /**
   * [draft] with a new Form that adds features to dataset [datasetKey], with one question per
   * property of the dataset, and the Form's key; `null` if the draft has no such dataset. The Form
   * is titled after the dataset.
   */
  fun addForDataset(
    draft: SurveyEditorDraft,
    datasetKey: String,
    newFormId: () -> String = FormIds::newFormId,
  ): Pair<SurveyEditorDraft, String>? {
    val dataset = draft.dataset(datasetKey) ?: return null
    val (keyed, formKey) = draft.withNewKey("f")
    val title =
      FormDatasetLinks.uniqueTitle("${dataset.displayName} form", draft.forms.map { it.form.title })
    val form =
      EditorForm(
        formId = newFormId(),
        title = title,
        questions = FormDatasetLinks.questionsFor(dataset),
      )
    val linked = keyed.withDataset(datasetKey) { it.copy(linkedFormKey = formKey) }
    return linked.copy(forms = linked.forms + SurveyEditorForm(formKey, form)) to formKey
  }

  /**
   * [draft] with a copy of each of [templates] added in order (see
   * [SurveyFormTemplates.addTemplate]), and the key of the first Form added (`null` when
   * [templates] is empty).
   */
  fun addFromTemplates(
    draft: SurveyEditorDraft,
    templates: List<FormTemplate>,
  ): Pair<SurveyEditorDraft, String?> {
    var updated = draft
    var firstKey: String? = null
    templates.forEach { template ->
      val (next, key) = SurveyFormTemplates.addTemplate(updated, template)
      updated = next
      if (firstKey == null) firstKey = key
    }
    return updated to firstKey
  }

  /**
   * [draft] without Form [key]; datasets its submissions added features to are kept, unlinked. A
   * missing Form returns [draft] as it is.
   */
  fun delete(draft: SurveyEditorDraft, key: String): SurveyEditorDraft {
    if (draft.form(key) == null) return draft
    return draft.copy(
      forms = draft.forms.filterNot { it.key == key },
      datasets =
        draft.datasets.map { if (it.linkedFormKey == key) it.copy(linkedFormKey = null) else it },
    )
  }

  /** [draft] with Form [key] moved to position [toIndex] among the Forms. */
  fun move(draft: SurveyEditorDraft, key: String, toIndex: Int): SurveyEditorDraft =
    draft.copy(forms = draft.forms.moved(draft.forms.indexOfFirst { it.key == key }, toIndex))

  /**
   * [draft] with Form [formKey] switched to [mode]: adding new features to a dataset of its own
   * ([SaveToMode.CREATE]) or updating features of an existing dataset ([SaveToMode.UPDATE]).
   *
   * Switching to updates detaches the dataset the Form added to (deleted while empty, otherwise
   * kept unlinked), picks a target and default field mappings (see [SaveToModeSwitch]), and adds to
   * the target the properties the mappings write. Switching to adding gives the Form a new linked
   * dataset if it has none, named after the Form or [defaultDatasetName] of its kind. Either way
   * the Form only keeps opening in Google Earth when it still can. A missing Form returns [draft]
   * as it is.
   */
  fun withSaveToMode(
    draft: SurveyEditorDraft,
    formKey: String,
    mode: SaveToMode,
    defaultDatasetName: (DatasetKind) -> String,
  ): SurveyEditorDraft {
    val entry = draft.form(formKey) ?: return draft
    // Pick the update target while the form's own dataset is still linked, so it isn't chosen.
    val saveTo = SaveToModeSwitch.saveToFor(entry.form, draft.datasetCatalog(formKey), mode)
    return when (mode) {
      SaveToMode.UPDATE -> switchedToUpdate(draft, formKey, entry.form, saveTo)
      SaveToMode.CREATE -> {
        val switched =
          draft.withForm(formKey) { it.copy(saveTo = saveTo, openInGoogleEarth = false) }
        if (switched.datasets.any { it.linkedFormKey == formKey }) {
          switched
        } else {
          SurveyDraftDatasets.createForForm(switched, formKey, kind = null, defaultDatasetName)
            ?.first ?: switched
        }
      }
    }
  }

  /** [draft] with Form [formKey] ([form]) updating the target of [saveTo]; see [withSaveToMode]. */
  private fun switchedToUpdate(
    draft: SurveyEditorDraft,
    formKey: String,
    form: EditorForm,
    saveTo: EditorSaveTo,
  ): SurveyEditorDraft {
    val detached =
      draft.copy(datasets = SaveToModeSwitch.detachLinkedDatasets(draft.datasets, formKey))
    val target = detached.datasets.firstOrNull { it.id == saveTo.targetDatasetId }
    val mappedSaveTo =
      if (target != null && saveTo.mappings.none { it.property != null }) {
        saveTo.copy(
          mappings = SaveToModeSwitch.defaultUpdateMappings(form, saveTo.idQuestionKey, target)
        )
      } else {
        saveTo
      }
    val switched =
      detached.withForm(formKey) {
        val next = it.copy(saveTo = mappedSaveTo)
        next.copy(
          openInGoogleEarth =
            next.openInGoogleEarth && next.canOpenInGoogleEarth(detached.datasetCatalog(formKey))
        )
      }
    val updatedForm = switched.form(formKey)?.form
    if (target == null || updatedForm == null) return switched
    val withProperties =
      switched.datasets.map { d ->
        if (d.key == target.key) SurveyEditorDerivation.withMappedProperties(d, updatedForm) else d
      }
    return switched.copy(
      datasets = SaveToRules.inheritConcepts(updatedForm, formKey, withProperties)
    )
  }
}
