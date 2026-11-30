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

import org.openforis.collectone.v2.app.domain.model.editor.DatasetIds
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.FormDatasetLinks
import org.openforis.collectone.v2.app.domain.model.editor.LayerStyle
import org.openforis.collectone.v2.app.domain.model.editor.SampleAreaSource
import org.openforis.collectone.v2.app.domain.model.editor.SampleDesignConfig
import org.openforis.collectone.v2.app.domain.model.editor.SampleMethod
import org.openforis.collectone.v2.app.domain.model.editor.SamplePlotProperties
import org.openforis.collectone.v2.app.domain.model.editor.SaveToMode
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.editor.withNewKey
import org.openforis.collectone.v2.map.GeometryType

/** Map layers whose features are sample plots generated from a statistical sample design. */
object SamplePlotLayers {
  /**
   * [draft] with a new, still empty sample plot layer, and the layer's key.
   *
   * The layer samples the survey area when the survey has one. Otherwise, if the survey has a
   * polygon layer that can serve as strata (hand-made, with features, and that no Form adds to or
   * updates), the layer starts as a stratified random sample of that layer.
   */
  fun newLayer(draft: SurveyEditorDraft): Pair<SurveyEditorDraft, String> {
    val title = FormDatasetLinks.uniqueTitle("Sample plots", draft.datasets.map { it.displayName })
    val strata = strataLayer(draft)
    val design =
      if (!draft.details.surveyArea?.parts.isNullOrEmpty() || strata == null) {
        SampleDesignConfig()
      } else {
        SampleDesignConfig(
          method = SampleMethod.STRATIFIED_RANDOM,
          areaSource = SampleAreaSource.StrataLayer(strata.key, strata.labelProperty),
        )
      }
    val (keyed, key) = draft.withNewKey("d")
    val dataset =
      EntityDataset(
        key = key,
        kind = DatasetKind.MAP_LAYER,
        id = DatasetIds.forName(title, draft.datasets.map { it.id }),
        displayName = title,
        description = "Sample plots generated from a statistical sample design.",
        geometryType = design.geometryType,
        keyProperty = SamplePlotProperties.PLOT_ID,
        labelProperty = SamplePlotProperties.PLOT_ID,
        properties = SamplePlotProperties.schema,
        style = LayerStyle(colorHex = "#F9A825", fillOpacity = 0.15),
        generator = design,
      )
    return keyed.copy(datasets = draft.datasets + dataset) to key
  }

  /** The first Map layer of [draft] whose polygons can serve as the strata of a sample. */
  private fun strataLayer(draft: SurveyEditorDraft): EntityDataset? =
    draft.datasets.firstOrNull {
      it.kind == DatasetKind.MAP_LAYER &&
        it.geometryType == GeometryType.POLYGON &&
        !it.isGenerated &&
        it.linkedFormKey == null &&
        it.rows.isNotEmpty() &&
        draft.forms.none { f ->
          f.form.saveTo.mode == SaveToMode.UPDATE && f.form.saveTo.targetDatasetId == it.id
        }
    }
}
