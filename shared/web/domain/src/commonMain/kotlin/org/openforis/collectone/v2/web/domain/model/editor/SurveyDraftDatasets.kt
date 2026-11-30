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

import org.openforis.collectone.v2.app.domain.exporter.toEditorDataset
import org.openforis.collectone.v2.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.v2.app.domain.model.editor.DatasetIds
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.EntityProperty
import org.openforis.collectone.v2.app.domain.model.editor.EntityRow
import org.openforis.collectone.v2.app.domain.model.editor.FormDatasetLinks
import org.openforis.collectone.v2.app.domain.model.editor.PropertyType
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.editor.dataset
import org.openforis.collectone.v2.app.domain.model.editor.form
import org.openforis.collectone.v2.app.domain.model.editor.withForm
import org.openforis.collectone.v2.app.domain.model.editor.withNewKey
import org.openforis.collectone.v2.map.GeometryType

/**
 * Adding, importing, deleting, and reordering the datasets (Map layers and Data tables) of a survey
 * draft. Pure: each function returns the changed draft, with the key of what it added.
 */
object SurveyDraftDatasets {
  /**
   * [draft] with a new, empty dataset of [kind] named [name] (made unique in the survey), and the
   * dataset's key. The dataset starts with an ID property, its key, and a name property, its label.
   */
  fun addBlank(
    draft: SurveyEditorDraft,
    kind: DatasetKind,
    name: String,
  ): Pair<SurveyEditorDraft, String> {
    val (keyed, key) = draft.withNewKey("d")
    val dataset = blankDataset(key, kind, name, draft.datasets)
    return keyed.copy(datasets = draft.datasets + dataset) to key
  }

  /**
   * [draft] without dataset [key]. Forms that can no longer open in Google Earth without it stop
   * doing so. A missing dataset returns [draft] as it is.
   */
  fun delete(draft: SurveyEditorDraft, key: String): SurveyEditorDraft {
    if (draft.dataset(key) == null) return draft
    val remaining = draft.datasets.filterNot { it.key == key }
    val forms =
      draft.forms.map { entry ->
        val form = entry.form
        val opensInGoogleEarth =
          form.openInGoogleEarth &&
            form.canOpenInGoogleEarth(remaining.map { it.toEditorDataset(entry.key, draft.forms) })
        if (form.openInGoogleEarth && !opensInGoogleEarth) {
          entry.copy(form = form.copy(openInGoogleEarth = false))
        } else {
          entry
        }
      }
    return draft.copy(forms = forms, datasets = remaining)
  }

  /**
   * [draft] with dataset [key] moved to position [toIndex] among the datasets of its kind; datasets
   * of the other kind keep their places. A missing dataset returns [draft] as it is.
   */
  fun move(draft: SurveyEditorDraft, key: String, toIndex: Int): SurveyEditorDraft {
    val kind = draft.dataset(key)?.kind ?: return draft
    val siblings = draft.datasets.filter { it.kind == kind }
    val reordered = siblings.moved(siblings.indexOfFirst { it.key == key }, toIndex).iterator()
    return draft.copy(
      datasets = draft.datasets.map { if (it.kind == kind) reordered.next() else it }
    )
  }

  /**
   * [draft] with a new dataset that submissions of Form [formKey] add features to, and the
   * dataset's key; `null` if the draft has no such Form. The dataset is of [kind], or of the kind
   * that fits the Form (a Map layer if it captures a location), and is named after the Form, or
   * [defaultName] of its kind when the Form has no title. Datasets the Form added to before are
   * detached: deleted while empty, otherwise kept unlinked.
   */
  fun createForForm(
    draft: SurveyEditorDraft,
    formKey: String,
    kind: DatasetKind?,
    defaultName: (DatasetKind) -> String,
  ): Pair<SurveyEditorDraft, String>? {
    val form = draft.form(formKey)?.form ?: return null
    val resolvedKind = kind ?: FormDatasetLinks.datasetKindFor(form)
    val remaining = SaveToModeSwitch.detachLinkedDatasets(draft.datasets, formKey)
    val (keyed, key) = draft.withNewKey("d")
    val title =
      FormDatasetLinks.uniqueTitle(
        form.title.ifBlank { defaultName(resolvedKind) },
        remaining.map { it.displayName },
      )
    val dataset =
      FormDatasetLinks.newLinkedDataset(
        form = form,
        key = key,
        formKey = formKey,
        displayName = title,
        id = DatasetIds.forName(title, remaining.map { it.id }),
        kind = resolvedKind,
      )
    return keyed.copy(datasets = remaining + dataset) to key
  }

  /**
   * [draft] with a new, empty dataset of [kind] named [name] (made unique in the survey) that
   * question [questionIndex] of Form [formKey] loads its choices from. A missing Form or question
   * returns [draft] as it is.
   */
  fun createForChoiceQuestion(
    draft: SurveyEditorDraft,
    formKey: String,
    questionIndex: Int,
    kind: DatasetKind,
    name: String,
  ): SurveyEditorDraft {
    val form = draft.form(formKey)?.form ?: return draft
    if (questionIndex !in form.questions.indices) return draft
    val (keyed, key) = draft.withNewKey("d")
    val dataset = blankDataset(key, kind, name, draft.datasets)
    val source =
      if (kind == DatasetKind.MAP_LAYER) ChoiceSource.MAP_LAYER else ChoiceSource.DATA_TABLE
    return keyed.copy(datasets = draft.datasets + dataset).withForm(formKey) { f ->
      f.copy(
        questions =
          f.questions.mapIndexed { index, question ->
            if (index == questionIndex) {
              question.copy(choiceSource = source, choiceDatasetId = dataset.id)
            } else {
              question
            }
          }
      )
    }
  }

  /**
   * [draft] with the Map layer of [plan] added, named after the plan (made unique in the survey),
   * and the layer's key.
   */
  fun importMapLayer(
    draft: SurveyEditorDraft,
    plan: MapLayerImportPlan,
  ): Pair<SurveyEditorDraft, String> {
    val title = FormDatasetLinks.uniqueTitle(plan.name, draft.datasets.map { it.displayName })
    var nextKeyId = draft.nextKeyId
    val key = "d${nextKeyId++}"
    val dataset =
      EntityDataset(
        key = key,
        kind = DatasetKind.MAP_LAYER,
        id = DatasetIds.forName(title, draft.datasets.map { it.id }),
        displayName = title,
        geometryType = plan.geometryType,
        keyProperty = plan.keyProperty,
        labelProperty = plan.labelProperty,
        properties = plan.properties,
        rows =
          plan.rows.map { (values, geometry) -> EntityRow("r${nextKeyId++}", values, geometry) },
      )
    return draft.copy(datasets = draft.datasets + dataset, nextKeyId = nextKeyId) to key
  }

  /**
   * [draft] with the Data table of [plan] added, named after the plan (made unique in the survey),
   * and the table's key.
   */
  fun importDataTable(
    draft: SurveyEditorDraft,
    plan: DataTableImportPlan,
  ): Pair<SurveyEditorDraft, String> {
    val title = FormDatasetLinks.uniqueTitle(plan.name, draft.datasets.map { it.displayName })
    var nextKeyId = draft.nextKeyId
    val key = "d${nextKeyId++}"
    val dataset =
      EntityDataset(
        key = key,
        kind = DatasetKind.DATA_TABLE,
        id = DatasetIds.forName(title, draft.datasets.map { it.id }),
        displayName = title,
        geometryType = GeometryType.POINT,
        keyProperty = plan.keyProperty,
        labelProperty = plan.labelProperty,
        properties = plan.properties,
        rows = plan.rows.map { values -> EntityRow("r${nextKeyId++}", values, emptyList()) },
      )
    return draft.copy(datasets = draft.datasets + dataset, nextKeyId = nextKeyId) to key
  }

  /** An empty dataset [key] of [kind] named [name], made unique among [existing]. */
  private fun blankDataset(
    key: String,
    kind: DatasetKind,
    name: String,
    existing: List<EntityDataset>,
  ): EntityDataset {
    val title = FormDatasetLinks.uniqueTitle(name, existing.map { it.displayName })
    return EntityDataset(
      key = key,
      kind = kind,
      id = DatasetIds.forName(title, existing.map { it.id }),
      displayName = title,
      geometryType = GeometryType.POINT,
      keyProperty = "id",
      labelProperty = "name",
      properties =
        listOf(
          EntityProperty("id", "ID", PropertyType.TEXT, required = true),
          EntityProperty("name", "Name", PropertyType.TEXT),
        ),
    )
  }
}

/**
 * A copy of this list with the element at [from] moved to [to]; unchanged if either is out of
 * range.
 */
internal fun <T> List<T>.moved(from: Int, to: Int): List<T> {
  if (from !in indices || to !in indices || from == to) return this
  return toMutableList().apply { add(to, removeAt(from)) }
}
