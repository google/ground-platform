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
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.SharingSettings
import org.openforis.collectone.v2.app.domain.model.editor.SurveyDetails
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.v2.app.domain.model.editor.withDataset
import org.openforis.collectone.v2.app.domain.model.editor.withDatasetsSyncedToForm
import org.openforis.collectone.v2.app.domain.model.editor.withForm
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftDatasets
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftNotice
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.v2.web.ui.text.EditorDefaultNames

/**
 * Mutable working copy of a Survey editor draft for one edit, mirroring the draft's fields plus the
 * editor's selected [section] and [organizationNotice]. See [SurveyDraftSession.edit].
 */
internal class SurveyDraftEdits(
  draft: SurveyEditorDraft,
  section: SurveyEditorSection,
  organizationNotice: SurveyDraftNotice?,
  /** Starting names of the items this edit creates, in the language the editor shows. */
  val defaultNames: EditorDefaultNames = EditorDefaultNames.ENGLISH,
) {
  var details: SurveyDetails = draft.details
  var sharing: SharingSettings = draft.sharing
  var forms: List<SurveyEditorForm> = draft.forms
  var datasets: List<EntityDataset> = draft.datasets
  var section: SurveyEditorSection = section
  var organizationNotice: SurveyDraftNotice? = organizationNotice
  var nextId = draft.nextKeyId

  fun newKey(prefix: String) = "$prefix${nextId++}"

  fun toDraft() =
    SurveyEditorDraft(
      details = details,
      sharing = sharing,
      forms = forms,
      datasets = datasets,
      nextKeyId = nextId,
    )

  fun dataset(key: String): EntityDataset? = datasets.firstOrNull { it.key == key }

  /** Replaces the working copy's draft with [draft], keeping the section and notice. */
  fun setDraft(draft: SurveyEditorDraft) {
    details = draft.details
    sharing = draft.sharing
    forms = draft.forms
    datasets = draft.datasets
    nextId = draft.nextKeyId
  }

  /** Replaces Form [formKey] with [transform] of it; see [withForm]. */
  fun updateForm(formKey: String, transform: (EditorForm) -> EditorForm) =
    setDraft(toDraft().withForm(formKey, transform))

  /** Replaces dataset [key] with [transform] of it; see [withDataset]. */
  fun updateDataset(key: String, transform: (EntityDataset) -> EntityDataset) =
    setDraft(toDraft().withDataset(key, transform))

  /** Synchronizes the schema of all datasets linked to Form [formKey] with its questions. */
  fun syncDatasetsLinkedToForm(formKey: String) =
    setDraft(toDraft().withDatasetsSyncedToForm(formKey))

  /** Creates a dataset linked to Form [formKey]; see [SurveyEditorActions.createDatasetForForm]. */
  fun createDatasetForForm(formKey: String, kind: DatasetKind?, open: Boolean) {
    val (updated, datasetKey) =
      SurveyDraftDatasets.createForForm(toDraft(), formKey, kind, defaultNames::dataset) ?: return
    setDraft(updated)
    if (open) section = SurveyEditorSection.Dataset(datasetKey)
  }

  /**
   * Creates a dataset of [kind] and binds question [questionIndex] of Form [formKey] to it, keeping
   * the user on the form editor.
   */
  fun createDatasetForChoiceQuestion(
    formKey: String,
    questionIndex: Int,
    kind: DatasetKind,
  ) =
    setDraft(
      SurveyDraftDatasets.createForChoiceQuestion(
        toDraft(),
        formKey,
        questionIndex,
        kind,
        defaultNames.dataset(kind),
      )
    )
}
