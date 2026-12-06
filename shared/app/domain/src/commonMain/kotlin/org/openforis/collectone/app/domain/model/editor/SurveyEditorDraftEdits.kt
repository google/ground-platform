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
package org.openforis.collectone.app.domain.model.editor

import org.openforis.collectone.app.domain.exporter.toEditorDataset

/** The Form with key [key], or `null` if the draft has none. */
fun SurveyEditorDraft.form(key: String): SurveyEditorForm? = forms.firstOrNull { it.key == key }

/** The dataset with key [key], or `null` if the draft has none. */
fun SurveyEditorDraft.dataset(key: String): EntityDataset? = datasets.firstOrNull { it.key == key }

/** The draft's datasets as the save-to settings of Form [formKey] see them. */
fun SurveyEditorDraft.datasetCatalog(formKey: String): List<EditorDataset> = datasets.map {
  it.toEditorDataset(formKey, forms)
}

/**
 * The draft and the key it allocates next from [prefix], with the draft's counter moved past it.
 */
fun SurveyEditorDraft.withNewKey(prefix: String): Pair<SurveyEditorDraft, String> =
  copy(nextKeyId = nextKeyId + 1) to "$prefix$nextKeyId"

/**
 * The draft with Form [formKey] replaced by [transform] of it, and the datasets that depend on the
 * Form kept in step: when its questions change, datasets linked to it follow them; when its
 * questions or save-to settings change, the properties its questions save to inherit their
 * concepts. A missing Form or a [transform] that changes nothing returns the draft as it is.
 */
fun SurveyEditorDraft.withForm(
  formKey: String,
  transform: (EditorForm) -> EditorForm,
): SurveyEditorDraft {
  val entry = form(formKey) ?: return this
  val updated = transform(entry.form)
  if (updated == entry.form) return this
  val questionsChanged = updated.questions != entry.form.questions
  val replaced = copy(forms = forms.map { if (it.key == formKey) it.copy(form = updated) else it })
  val synced =
    if (questionsChanged) replaced.withDatasetsSyncedToForm(formKey, previous = entry.form)
    else replaced
  return if (questionsChanged || updated.saveTo != entry.form.saveTo) {
    synced.copy(datasets = SaveToRules.inheritConcepts(updated, formKey, synced.datasets))
  } else {
    synced
  }
}

/**
 * The draft with dataset [key] replaced by [transform] of it. When that changes the dataset's ID,
 * Forms that save to the dataset or load choices from it follow the new ID. A missing dataset
 * returns the draft as it is.
 */
fun SurveyEditorDraft.withDataset(
  key: String,
  transform: (EntityDataset) -> EntityDataset,
): SurveyEditorDraft {
  val old = dataset(key) ?: return this
  val updated = transform(old)
  val replaced = copy(datasets = datasets.map { if (it.key == key) updated else it })
  if (updated.id == old.id) return replaced
  return replaced.copy(
    forms = forms.map { it.copy(form = it.form.withRenamedTargetDataset(old.id, updated.id)) }
  )
}

/**
 * The draft with the schema of every dataset linked to Form [formKey] following its questions.
 * [previous] is the Form before the change being synced, if known, so a dataset's label follows a
 * renamed question.
 */
fun SurveyEditorDraft.withDatasetsSyncedToForm(
  formKey: String,
  previous: EditorForm? = null,
): SurveyEditorDraft {
  val form = form(formKey)?.form ?: return this
  if (datasets.none { it.linkedFormKey == formKey }) return this
  return copy(
    datasets =
      datasets.map { d ->
        if (d.linkedFormKey != formKey) d else FormDatasetLinks.syncedWithForm(d, form, previous)
      }
  )
}

/**
 * The draft moved to organization [organizationId] (`null` or blank for none). A survey without an
 * organization can't be shared with one, so [SharingPolicy.ORGANIZATION] falls back to
 * [SharingPolicy.RESTRICTED].
 */
fun SurveyEditorDraft.withOrganization(organizationId: String?): SurveyEditorDraft {
  val normalized = organizationId?.takeIf { it.isNotBlank() }
  val moved = copy(details = details.copy(organizationId = normalized))
  return if (normalized == null && sharing.policy == SharingPolicy.ORGANIZATION) {
    moved.copy(sharing = sharing.copy(policy = SharingPolicy.RESTRICTED))
  } else {
    moved
  }
}

/**
 * Whether this draft and [other] hold the same survey content. The key counter is ignored: it moves
 * when keys are allocated, even if what they were allocated for is removed again.
 */
fun SurveyEditorDraft.hasSameContentAs(other: SurveyEditorDraft): Boolean =
  copy(nextKeyId = 0) == other.copy(nextKeyId = 0)
