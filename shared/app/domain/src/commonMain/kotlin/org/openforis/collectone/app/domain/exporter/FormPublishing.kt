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
package org.openforis.collectone.app.domain.exporter

import org.openforis.collectone.app.domain.exporter.xforms.EditorXFormsGenerator
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorDatasetProperty
import org.openforis.collectone.app.domain.model.editor.EditorDatasetRow
import org.openforis.collectone.app.domain.model.editor.EditorPropertyKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.PropertyType
import org.openforis.collectone.app.domain.model.editor.SaveToRules
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.app.domain.model.editor.derivation.RuntimeEntityRows
import org.openforis.collectone.core.forms.model.FormDefinition
import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer
import org.openforis.collectone.core.ids.RecordIds

/**
 * Projections from the Survey editor's entity datasets to the Form editor's catalog and the
 * published [FormDefinition] of a Form.
 */

/** The Form editor's view of this dataset, from the point of view of Form [formKey]. */
fun EntityDataset.toEditorDataset(
  formKey: String,
  forms: List<SurveyEditorForm> = emptyList(),
  surveyId: String = "",
): EditorDataset =
  EditorDataset(
    id = id,
    displayName = displayName,
    isMapLayer = kind == DatasetKind.MAP_LAYER,
    keyProperty = keyProperty,
    labelProperty = labelProperty,
    properties =
      properties.map { p ->
        EditorDatasetProperty(
          name = p.name,
          label = p.label,
          kind =
            when (p.type) {
              PropertyType.TEXT -> EditorPropertyKind.TEXT
              PropertyType.INTEGER -> EditorPropertyKind.INTEGER
              PropertyType.DECIMAL -> EditorPropertyKind.DECIMAL
              PropertyType.BOOLEAN -> EditorPropertyKind.BOOLEAN
              PropertyType.DATE -> EditorPropertyKind.DATE
              PropertyType.MEDIA -> EditorPropertyKind.MEDIA
            },
        )
      },
    rows =
      rows.map { row ->
        EditorDatasetRow(
          name =
            if (kind == DatasetKind.MAP_LAYER && RecordIds.isUuid(surveyId)) {
              RuntimeEntityRows.entityIdOf(this, row, surveyId)
            } else {
              row.values[keyProperty]?.takeIf { it.isNotBlank() } ?: row.key
            },
          label = labelOf(row),
          values = row.values,
        )
      },
    isLinkedToThisForm = linkedFormKey == formKey,
    key = key,
    linkedFormKey = linkedFormKey,
    linkedFormTitle = linkedFormKey?.let { fk -> forms.firstOrNull { it.key == fk }?.form?.title },
    isGenerated = isGenerated,
  )

/**
 * Compiled [FormDefinition] published for [entry], including its save-to logic. Features of an
 * updated dataset are embedded, since published Forms don't carry CSV attachments yet.
 */
fun SurveyEditorDraft.publishedForm(entry: SurveyEditorForm): FormDefinition {
  val catalog = datasets.map { it.toEditorDataset(entry.key, forms, details.surveyId) }
  return EditorXFormsGenerator.compile(
    entry.form,
    SaveToRules.saveTarget(entry.form, catalog),
    inlineRows = true,
    datasets = catalog,
    defaultLanguage = details.defaultLanguage,
  )
}

/**
 * XForms XML exported for [entry], including its save-to logic. Features of an updated dataset are
 * embedded, since published Forms don't carry CSV attachments yet.
 */
fun SurveyEditorDraft.publishedFormXml(entry: SurveyEditorForm): String =
  XFormsXmlSerializer.serialize(publishedForm(entry).proto, prettyPrint = true)
