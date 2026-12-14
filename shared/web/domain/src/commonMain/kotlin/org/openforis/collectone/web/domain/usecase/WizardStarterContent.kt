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
package org.openforis.collectone.web.domain.usecase

import org.openforis.collectone.app.domain.model.editor.DatasetIds
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorFormTemplates
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.EntityProperty
import org.openforis.collectone.app.domain.model.editor.PropertyType
import org.openforis.collectone.map.GeometryType

/** What a survey created in the wizard starts with: its primary Map layer and its first Form. */
internal object WizardStarterContent {
  /** A layer of sites of geometry type [defaultGeomKind], identified by an `id` property. */
  fun surveySitesLayer(
    layerKey: String,
    layerTitle: String,
    datasets: List<EntityDataset>,
    defaultGeomKind: GeometryType,
    fieldCreationEnabled: Boolean,
  ): EntityDataset {
    return EntityDataset(
      key = layerKey,
      kind = DatasetKind.MAP_LAYER,
      id = DatasetIds.forName(layerTitle, datasets.map { it.id }),
      displayName = layerTitle,
      geometryType = defaultGeomKind,
      keyProperty = "id",
      labelProperty = "id",
      fieldCreationEnabled = fieldCreationEnabled,
      properties = listOf(EntityProperty("id", "ID", PropertyType.TEXT, required = true)),
    )
  }

  /** The first Form: a blank Form. */
  fun form(formId: String, formTitle: String): EditorForm =
    EditorFormTemplates.blank(formId, formTitle)
}
