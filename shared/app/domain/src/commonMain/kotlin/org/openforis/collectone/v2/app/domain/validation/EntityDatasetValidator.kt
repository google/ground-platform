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
package org.openforis.collectone.v2.app.domain.validation

import org.openforis.collectone.v2.app.domain.model.DomainMessage
import org.openforis.collectone.v2.app.domain.model.editor.DatasetIssue
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EditorIssueCountedMessage
import org.openforis.collectone.v2.app.domain.model.editor.EditorIssueMessage
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.EntityRow
import org.openforis.collectone.v2.app.domain.model.message

object EntityDatasetValidator {
  fun validate(
    dataset: EntityDataset,
    allDatasetIds: List<String> = listOf(dataset.id),
    lazyLoadedProperties: Boolean = false,
  ): List<DatasetIssue> = buildList {
    validateSchema(dataset, allDatasetIds, this)
    validateRows(dataset, lazyLoadedProperties, this)
  }

  private fun validateSchema(
    dataset: EntityDataset,
    allDatasetIds: List<String>,
    issues: MutableList<DatasetIssue>,
  ) {
    if (!FormEditorValidator.isValidName(dataset.id)) {
      issues += DatasetIssue(message = EditorIssueMessage.DATASET_ID_INVALID.message())
    } else if (allDatasetIds.count { it == dataset.id } > 1) {
      issues += DatasetIssue(message = EditorIssueMessage.DATASET_ID_DUPLICATE.message(dataset.id))
    }
    if (dataset.displayName.isBlank()) {
      issues += DatasetIssue(message = EditorIssueMessage.NAME_REQUIRED.message())
    }
    val names = dataset.properties.map { it.name }
    dataset.properties.forEach { p ->
      if (!FormEditorValidator.isValidName(p.name) || p.name == "geometry") {
        issues +=
          DatasetIssue(message = EditorIssueMessage.DATASET_PROPERTY_NAME_INVALID.message(p.name))
      }
    }
    if (names.toSet().size != names.size) {
      issues += DatasetIssue(message = EditorIssueMessage.DATASET_PROPERTY_NAME_DUPLICATE.message())
    }
    if (dataset.property(dataset.keyProperty) == null) {
      issues += DatasetIssue(message = EditorIssueMessage.DATASET_KEY_PROPERTY_MISSING.message())
    }
    if (dataset.property(dataset.labelProperty) == null) {
      issues += DatasetIssue(message = EditorIssueMessage.DATASET_LABEL_PROPERTY_MISSING.message())
    }
  }

  private fun validateRows(
    dataset: EntityDataset,
    lazyLoadedProperties: Boolean,
    issues: MutableList<DatasetIssue>,
  ) {
    val keys = mutableSetOf<String>()
    dataset.rows.forEach { row ->
      val keyValue = row.values[dataset.keyProperty].orEmpty().trim()
      val rowName = dataset.labelOf(row)
      when {
        keyValue.isEmpty() ->
          issues +=
            DatasetIssue(
              EditorIssueMessage.DATASET_ROW_KEY_MISSING.message(rowName),
              row.key,
            )
        !keys.add(keyValue) ->
          issues +=
            DatasetIssue(
              EditorIssueMessage.DATASET_ROW_KEY_DUPLICATE.message(keyValue),
              row.key,
            )
      }
      validateRowValues(dataset, row, rowName, lazyLoadedProperties, issues)
      if (
        dataset.kind == DatasetKind.MAP_LAYER &&
          row.geometry.size < dataset.geometryType.minVertices
      ) {
        issues +=
          DatasetIssue(
            EditorIssueCountedMessage.DATASET_ROW_GEOMETRY_TOO_SHORT.message(
              dataset.geometryType.minVertices,
              rowName,
              dataset.geometryType.minVertices,
            ),
            row.key,
          )
      }
    }
  }

  private fun validateRowValues(
    dataset: EntityDataset,
    row: EntityRow,
    rowName: String,
    lazyLoadedProperties: Boolean,
    issues: MutableList<DatasetIssue>,
  ) {
    val isLazyServerRow =
      lazyLoadedProperties &&
        dataset.kind == DatasetKind.MAP_LAYER &&
        org.openforis.collectone.v2.core.ids.RecordIds.isUuid(row.key)
    dataset.properties.forEach { p ->
      val rawValue = row.values[p.name]
      if (rawValue == null && isLazyServerRow && p.name != dataset.keyProperty) {
        return@forEach
      }
      val v = rawValue.orEmpty()
      if (p.required && v.isBlank() && p.name != dataset.keyProperty) {
        issues +=
          DatasetIssue(
            EditorIssueMessage.DATASET_ROW_VALUE_MISSING.message(rowName, p.label),
            row.key,
          )
      } else if (!p.type.accepts(v)) {
        issues +=
          DatasetIssue(
            EditorIssueMessage.DATASET_ROW_VALUE_WRONG_TYPE.message(
              rowName,
              p.label,
              DomainMessage.Lowercase(DomainMessage.Label(p.type)),
            ),
            row.key,
          )
      }
    }
  }
}
