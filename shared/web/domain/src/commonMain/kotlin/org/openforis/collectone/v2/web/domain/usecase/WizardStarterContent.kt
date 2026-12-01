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

import org.openforis.collectone.v2.app.domain.model.editor.DatasetIds
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EditorChoice
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorFormTemplates
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.EntityProperty
import org.openforis.collectone.v2.app.domain.model.editor.LayerStyle
import org.openforis.collectone.v2.app.domain.model.editor.PropertyType
import org.openforis.collectone.v2.app.domain.model.editor.SampleDesignConfig
import org.openforis.collectone.v2.app.domain.model.editor.SamplePlotProperties
import org.openforis.collectone.v2.app.domain.model.editor.SubPlotMode
import org.openforis.collectone.v2.map.GeometryType
import org.openforis.collectone.v2.web.domain.model.editor.SurveyCollectionMode

/** What a survey created in the wizard starts with: its primary Map layer and its first Form. */
internal object WizardStarterContent {
  /**
   * A layer of sample plots, generated from a default sample design with sub-plots
   * [defaultSubPlot].
   */
  fun samplePlotsLayer(
    layerKey: String,
    layerTitle: String,
    datasets: List<EntityDataset>,
    defaultSubPlot: SubPlotMode,
    effectiveMode: SurveyCollectionMode,
  ): EntityDataset {
    val design = SampleDesignConfig(subPlot = defaultSubPlot)
    return EntityDataset(
      key = layerKey,
      kind = DatasetKind.MAP_LAYER,
      id = DatasetIds.forName(layerTitle, datasets.map { it.id }),
      displayName = layerTitle,
      description = "Sample plots generated from a statistical sample design.",
      geometryType = design.geometryType,
      keyProperty = SamplePlotProperties.PLOT_ID,
      labelProperty = SamplePlotProperties.PLOT_ID,
      fieldCreationEnabled = effectiveMode.defaultFieldCreationEnabled,
      properties = SamplePlotProperties.schema,
      style = LayerStyle(colorHex = "#F9A825", fillOpacity = 0.15),
      generator = design,
    )
  }

  /** A layer of sites of geometry type [defaultGeomKind], identified by an `id` property. */
  fun surveySitesLayer(
    layerKey: String,
    layerTitle: String,
    datasets: List<EntityDataset>,
    defaultGeomKind: GeometryType,
    effectiveMode: SurveyCollectionMode,
  ): EntityDataset {
    return EntityDataset(
      key = layerKey,
      kind = DatasetKind.MAP_LAYER,
      id = DatasetIds.forName(layerTitle, datasets.map { it.id }),
      displayName = layerTitle,
      geometryType = defaultGeomKind,
      keyProperty = "id",
      labelProperty = "id",
      fieldCreationEnabled = effectiveMode.defaultFieldCreationEnabled,
      properties = listOf(EntityProperty("id", "ID", PropertyType.TEXT, required = true)),
    )
  }

  /** The first Form: a land cover question for visual classification, else a blank Form. */
  fun form(formId: String, formTitle: String, effectiveMode: SurveyCollectionMode): EditorForm =
    if (effectiveMode == SurveyCollectionMode.VISUAL_CLASSIFICATION) {
      EditorForm(
        formId = formId,
        title = formTitle,
        availability = effectiveMode.formAvailability,
        questions =
          listOf(
            EditorQuestion(
              key = "q1",
              name = "land_cover",
              type = EditorQuestionType.SELECT_ONE,
              label = "What is the primary land cover?",
              required = true,
              choices =
                listOf(
                  EditorChoice("forest", "Forest", colorHex = "#3C8D40"),
                  EditorChoice("non_forest", "Non-forest", colorHex = "#F37C22"),
                ),
            )
          ),
      )
    } else {
      EditorFormTemplates.blank(formId, formTitle)
        .copy(availability = effectiveMode.formAvailability)
    }
}
