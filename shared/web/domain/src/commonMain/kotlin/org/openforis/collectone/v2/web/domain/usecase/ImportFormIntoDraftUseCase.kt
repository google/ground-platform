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

import org.openforis.collectone.v2.app.domain.importer.ImportedForm
import org.openforis.collectone.v2.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.v2.app.domain.model.editor.DatasetIds
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.EntityIdSource
import org.openforis.collectone.v2.app.domain.model.editor.FormConceptLinkSync
import org.openforis.collectone.v2.app.domain.model.editor.FormDatasetLinks
import org.openforis.collectone.v2.app.domain.model.editor.FormIds
import org.openforis.collectone.v2.app.domain.model.editor.SaveToMode
import org.openforis.collectone.v2.app.domain.model.editor.SaveToRules
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.v2.app.domain.model.editor.datasetCatalog
import org.openforis.collectone.v2.app.domain.model.editor.derivation.SurveyEditorDerivation
import org.openforis.collectone.v2.app.domain.model.editor.withNewKey
import org.openforis.collectone.v2.app.domain.validation.FormEditorValidator

/**
 * Adds a Form imported from a file to a survey draft, fitting it to the survey it lands in. Pure:
 * it reads and writes no store.
 *
 * The Form gets a title and Form ID unique in the survey. Choices loaded from a dataset the survey
 * doesn't have fall back to the question's listed choices, and concept links are kept only for
 * concepts the survey's dictionary knows.
 *
 * A Form that adds features is linked to the dataset the file names when the survey has it and it
 * is free (hand-made and not linked to another Form), otherwise to a new dataset. A Form that
 * updates features targets the dataset the file names; when the survey doesn't have it, the Form
 * falls back to the first hand-made dataset (or the first dataset), dropping the lookup and the
 * field mappings that don't fit it. With no dataset at all, the Form keeps its settings as
 * imported.
 */
class ImportFormIntoDraftUseCase(private val newFormId: () -> String = FormIds::newFormId) {
  /**
   * [draft] with [imported] added as a new Form, and the Form's key. [isKnownConcept] tells whether
   * the survey's dictionary has a concept ID.
   */
  operator fun invoke(
    draft: SurveyEditorDraft,
    imported: ImportedForm,
    isKnownConcept: (conceptId: String) -> Boolean,
  ): Pair<SurveyEditorDraft, String> {
    val (keyed, formKey) = draft.withNewKey("f")
    val title =
      FormDatasetLinks.uniqueTitle(
        imported.form.title.ifBlank { "Imported form" },
        draft.forms.map { it.form.title },
      )
    val baseId = imported.form.formId.takeIf { it.isNotBlank() && it != "data" } ?: newFormId()
    val formId = FormDatasetLinks.uniqueId(baseId, draft.forms.map { it.form.formId })
    // Imported `collectone:concept` links stay linked only when the concept is in the dictionary.
    val form =
      FormConceptLinkSync.reconcileImported(
        imported.form.copy(
          formId = formId,
          title = title,
          questions = questionsFor(imported.form, draft.datasets),
        ),
        isKnownConcept,
      )
    val (savedForm, fitted) =
      if (form.saveTo.mode == SaveToMode.UPDATE) {
        updatingExistingFeatures(keyed, form, imported, formKey)
      } else {
        form to addingNewFeatures(keyed, form, imported, formKey)
      }
    val linked =
      fitted.copy(datasets = SaveToRules.inheritConcepts(savedForm, formKey, fitted.datasets))
    val normalizedForm =
      savedForm.copy(
        openInGoogleEarth =
          savedForm.openInGoogleEarth &&
            savedForm.canOpenInGoogleEarth(linked.datasetCatalog(formKey))
      )
    return linked.copy(forms = linked.forms + SurveyEditorForm(formKey, normalizedForm)) to formKey
  }

  /**
   * [form]'s questions, with choices loaded from a dataset that [datasets] lacks falling back to
   * the question's listed choices, when it lists any.
   */
  private fun questionsFor(form: EditorForm, datasets: List<EntityDataset>): List<EditorQuestion> {
    val datasetIds = datasets.map { it.id }.toSet()
    return form.questions.map { q ->
      if (q.choiceDatasetId != null && q.choiceDatasetId !in datasetIds && q.choices.isNotEmpty()) {
        q.copy(choiceDatasetId = null, choiceSource = ChoiceSource.MANUAL, allowAddEntity = false)
      } else {
        q
      }
    }
  }

  /**
   * [form], which updates features, fitted to the dataset of [draft] it will update, and [draft]
   * with that dataset declaring the properties the Form writes (only when it is the dataset the
   * file names).
   */
  private fun updatingExistingFeatures(
    draft: SurveyEditorDraft,
    form: EditorForm,
    imported: ImportedForm,
    formKey: String,
  ): Pair<EditorForm, SurveyEditorDraft> {
    val datasets = draft.datasets
    val requestedId = form.saveTo.targetDatasetId
    val targetIndex =
      datasets.indexOfFirst { it.id == requestedId }.takeIf { it >= 0 }
        ?: datasets.indexOfFirst { !it.isGenerated }.takeIf { it >= 0 }
        ?: datasets.indices.firstOrNull()
        ?: return form to draft
    val target = datasets[targetIndex]
    val isRequested = target.id == requestedId
    val fitting = if (isRequested) form else withoutSettingsUnfitFor(form, target, imported)
    val saved =
      fitting.copy(
        saveTo =
          SurveyEditorDerivation.updateSaveTo(fitting, imported, formKey, datasets, target.id)
      )
    if (!isRequested) return saved to draft
    val withProperties =
      datasets.toMutableList().apply {
        set(targetIndex, SurveyEditorDerivation.withMappedProperties(target, saved))
      }
    return saved to draft.copy(datasets = withProperties)
  }

  /**
   * [form] without the save-to settings that don't fit [target], a dataset other than the one the
   * file names: field mappings to properties [target] lacks, and the feature lookup unless it
   * matches a column [target] has.
   */
  private fun withoutSettingsUnfitFor(
    form: EditorForm,
    target: EntityDataset,
    imported: ImportedForm,
  ): EditorForm {
    val validProps = target.properties.map { it.name }.toSet()
    val validMatch =
      imported.idMatchColumn in setOf("name", "label") || imported.idMatchColumn in validProps
    return form.copy(
      saveTo =
        form.saveTo.copy(
          idSource = if (validMatch) form.saveTo.idSource else EntityIdSource.SELECTED_FEATURE,
          idQuestionKey = if (validMatch) form.saveTo.idQuestionKey else null,
          mappings = form.saveTo.mappings.filter { it.property in validProps },
        )
    )
  }

  /**
   * [draft] with the dataset that [form], which adds features, adds them to: the free dataset the
   * file names, linked to the Form and following its questions, or a new dataset named after the
   * Form.
   */
  private fun addingNewFeatures(
    draft: SurveyEditorDraft,
    form: EditorForm,
    imported: ImportedForm,
    formKey: String,
  ): SurveyEditorDraft {
    val datasets = draft.datasets
    val linkIndex =
      imported.createDatasetId?.let { id ->
        datasets
          .indexOfFirst { it.id == id && it.linkedFormKey == null && !it.isGenerated }
          .takeIf { it >= 0 }
      }
    if (linkIndex != null) {
      val linked = datasets[linkIndex].copy(linkedFormKey = formKey)
      return draft.copy(
        datasets =
          datasets.toMutableList().apply {
            set(linkIndex, FormDatasetLinks.syncedWithForm(linked, form))
          }
      )
    }
    val datasetTitle = FormDatasetLinks.uniqueTitle(form.title, datasets.map { it.displayName })
    val (keyed, datasetKey) = draft.withNewKey("d")
    val dataset =
      FormDatasetLinks.newLinkedDataset(
        form = form,
        key = datasetKey,
        formKey = formKey,
        displayName = datasetTitle,
        id =
          imported.createDatasetId
            ?.takeIf { FormEditorValidator.isValidName(it) }
            ?.let { FormDatasetLinks.uniqueId(it, datasets.map { d -> d.id }) }
            ?: DatasetIds.forName(datasetTitle, datasets.map { it.id }),
      )
    return keyed.copy(datasets = datasets + dataset)
  }
}
