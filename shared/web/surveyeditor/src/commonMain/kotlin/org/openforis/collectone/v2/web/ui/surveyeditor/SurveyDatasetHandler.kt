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
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.EntityProperty
import org.openforis.collectone.v2.map.LatLng
import org.openforis.collectone.v2.web.domain.model.editor.DataTableImportPlan
import org.openforis.collectone.v2.web.domain.model.editor.DataTableImportPreview
import org.openforis.collectone.v2.web.domain.model.editor.DatasetPropertyRename
import org.openforis.collectone.v2.web.domain.model.editor.DateOrder
import org.openforis.collectone.v2.web.domain.model.editor.MapLayerImportPlan
import org.openforis.collectone.v2.web.domain.model.editor.MapLayerImportPreview
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftDatasets
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.v2.web.domain.model.editor.withCell
import org.openforis.collectone.v2.web.domain.model.editor.withNewProperty
import org.openforis.collectone.v2.web.domain.model.editor.withNewRow
import org.openforis.collectone.v2.web.domain.model.editor.withRowGeometry
import org.openforis.collectone.v2.web.domain.model.editor.withoutProperty
import org.openforis.collectone.v2.web.domain.model.editor.withoutRow

/**
 * [DatasetActions] of the Survey editor: Map layers and Data tables, their properties and features,
 * and importing them from files, applied to the draft of [session].
 */
internal class SurveyDatasetHandler(private val session: SurveyDraftSession) : DatasetActions {
  override fun addDataset(kind: DatasetKind) = session.edit {
    val (updated, key) = SurveyDraftDatasets.addBlank(toDraft(), kind, defaultNames.dataset(kind))
    setDraft(updated)
    section = SurveyEditorSection.Dataset(key)
  }

  override fun deleteDataset(key: String) = session.edit {
    val dataset = dataset(key) ?: return@edit
    val siblings = datasets.filter { it.kind == dataset.kind }
    val index = siblings.indexOf(dataset)
    setDraft(SurveyDraftDatasets.delete(toDraft(), key))
    val remaining = siblings.filterNot { it.key == key }
    section =
      remaining.getOrNull(index.coerceAtMost(remaining.lastIndex))?.let {
        SurveyEditorSection.Dataset(it.key)
      } ?: SurveyEditorSection.Details
  }

  override fun updateDataset(key: String, transform: (EntityDataset) -> EntityDataset) =
    session.updateDataset(key, transform)

  override fun moveDataset(key: String, toIndex: Int) = session.edit {
    setDraft(SurveyDraftDatasets.move(toDraft(), key, toIndex))
  }

  override fun addProperty(key: String) =
    session.editForDataset(key) {
      updateDataset(key) { it.withNewProperty(defaultNames.property) }
    }

  override fun updateProperty(key: String, index: Int, property: EntityProperty) =
    session.editForDataset(key) {
      val updated = DatasetPropertyRename.apply(toDraft(), key, index, property)
      forms = updated.forms
      datasets = updated.datasets
    }

  override fun removeProperty(key: String, index: Int) =
    updateDataset(key) { it.withoutProperty(index) }

  override fun addRow(key: String, at: LatLng?, geometry: List<LatLng>?): String {
    var rowKey = ""
    session.editForDataset(key) {
      rowKey = newKey("r")
      updateDataset(key) { it.withNewRow(rowKey, at, geometry) }
    }
    return rowKey
  }

  override fun updateCell(key: String, rowKey: String, property: String, value: String) =
    updateDataset(key) { it.withCell(rowKey, property, value) }

  override fun updateGeometry(key: String, rowKey: String, geometry: List<LatLng>) =
    updateDataset(key) { it.withRowGeometry(rowKey, geometry) }

  override fun removeRow(key: String, rowKey: String) = updateDataset(key) { it.withoutRow(rowKey) }

  override fun importMapLayer(plan: MapLayerImportPlan, selectAfterImport: Boolean): String {
    var datasetKey = ""
    session.edit {
      val (updated, key) = SurveyDraftDatasets.importMapLayer(toDraft(), plan)
      setDraft(updated)
      datasetKey = key
      if (selectAfterImport) {
        section = SurveyEditorSection.Dataset(key)
      }
    }
    return datasetKey
  }

  override fun importDataTable(plan: DataTableImportPlan): String {
    var datasetKey = ""
    session.edit {
      val (updated, key) = SurveyDraftDatasets.importDataTable(toDraft(), plan)
      setDraft(updated)
      datasetKey = key
      section = SurveyEditorSection.Dataset(key)
    }
    return datasetKey
  }

  override fun previewDataTableImport(
    fileName: String,
    text: String,
    dateOrder: DateOrder,
  ): DataTableImportPreview = DataTableImportPreview.of(fileName, text, dateOrder)

  override fun previewMapLayerImport(fileName: String, text: String): MapLayerImportPreview =
    MapLayerImportPreview.of(fileName, text)
}
