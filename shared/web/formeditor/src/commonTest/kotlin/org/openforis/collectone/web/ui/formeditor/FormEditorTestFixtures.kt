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
package org.openforis.collectone.web.ui.formeditor

import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorDatasetProperty
import org.openforis.collectone.app.domain.model.editor.EditorPropertyKind
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EditorRelevance
import org.openforis.collectone.app.domain.model.editor.GeometryCapture
import org.openforis.collectone.app.domain.model.editor.MediaSource
import org.openforis.collectone.app.domain.model.editor.RelevanceOperator
import org.openforis.collectone.core.forms.ui.FormRunnerViewModel
import org.openforis.collectone.core.forms.ui.FormWizardStep

internal fun q(key: String, conditional: Boolean = false) =
  EditorQuestion(
    key = key,
    name = key,
    type = EditorQuestionType.TEXT,
    label = key,
    relevance = if (conditional) EditorRelevance("a", RelevanceOperator.IS_ANSWERED) else null,
  )

internal fun shadeTreeStep(controller: FormRunnerViewModel) =
  controller.steps.filterIsInstance<FormWizardStep.QuestionStep>().first {
    it.control.canonicalPath.endsWith("/has_shade_trees")
  }

internal fun geometryQuestion(
  key: String,
  type: EditorQuestionType,
  capture: GeometryCapture = GeometryCapture.GPS_ONLY,
) = EditorQuestion(key = key, name = key, type = type, label = "Where is it?", capture = capture)

internal fun mediaQuestion(
  key: String,
  type: EditorQuestionType,
  source: MediaSource = MediaSource.CAPTURE_OR_UPLOAD,
) = EditorQuestion(key = key, name = key, type = type, label = "Show it", mediaSource = source)

internal fun sampleMapLayerDataset(id: String = "sample_plots") =
  EditorDataset(
    id = id,
    displayName = "Sample plots",
    isMapLayer = true,
    keyProperty = "id",
    labelProperty = "id",
    properties =
      listOf(
        EditorDatasetProperty("id", "ID", EditorPropertyKind.TEXT),
        EditorDatasetProperty("visit_date", "Visit date", EditorPropertyKind.DATE),
      ),
  )

internal fun sampleDataTableDataset(id: String = "farmers") =
  EditorDataset(
    id = id,
    displayName = "Farmers",
    isMapLayer = false,
    keyProperty = "id",
    labelProperty = "id",
    properties = listOf(EditorDatasetProperty("id", "ID", EditorPropertyKind.TEXT)),
  )
