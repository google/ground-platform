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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.openforis.collectone.v2.app.data.seed.SurveyEditorSamples
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.SampleAreaSource
import org.openforis.collectone.v2.app.domain.model.editor.SampleDesignConfig
import org.openforis.collectone.v2.app.domain.model.editor.SampleMethod
import org.openforis.collectone.v2.app.domain.model.editor.SamplePlotProperties
import org.openforis.collectone.v2.app.domain.model.editor.dataset
import org.openforis.collectone.v2.map.GeometryType

class SamplePlotLayersTest {
  private val draft = SurveyEditorSamples.draft()

  @Test
  fun newLayer_inASurveyWithAnArea_samplesTheSurveyArea() {
    assertTrue(!draft.details.surveyArea?.parts.isNullOrEmpty())

    val (updated, key) = SamplePlotLayers.newLayer(draft)
    val (again, secondKey) = SamplePlotLayers.newLayer(updated)

    val layer = assertNotNull(updated.dataset(key))
    assertEquals("d${draft.nextKeyId}", key)
    assertEquals(draft.nextKeyId + 1, updated.nextKeyId)
    assertEquals(draft.datasets + layer, updated.datasets)
    assertEquals(DatasetKind.MAP_LAYER, layer.kind)
    assertEquals("Sample plots", layer.displayName)
    assertEquals(SampleDesignConfig(), layer.generator)
    assertEquals(SamplePlotProperties.PLOT_ID, layer.keyProperty)
    assertEquals(SamplePlotProperties.schema, layer.properties)
    assertTrue(layer.rows.isEmpty())
    assertEquals("Sample plots 2", again.dataset(secondKey)?.displayName)
  }

  @Test
  fun newLayer_withoutAnArea_stratifiesByTheFirstFreePolygonLayerWithFeatures() {
    val withoutArea = draft.copy(details = draft.details.copy(surveyArea = null))
    val strata =
      withoutArea.datasets.first {
        it.kind == DatasetKind.MAP_LAYER &&
          it.geometryType == GeometryType.POLYGON &&
          it.linkedFormKey == null &&
          it.rows.isNotEmpty()
      }

    val (updated, key) = SamplePlotLayers.newLayer(withoutArea)
    val (withoutStrata, plainKey) =
      SamplePlotLayers.newLayer(withoutArea.copy(datasets = emptyList()))

    val design = assertNotNull(updated.dataset(key)?.generator)
    assertEquals(SampleMethod.STRATIFIED_RANDOM, design.method)
    val source = assertIs<SampleAreaSource.StrataLayer>(design.areaSource)
    assertEquals(strata.key, source.datasetKey)
    assertEquals(strata.labelProperty, source.stratumProperty)
    assertEquals(SampleDesignConfig(), withoutStrata.dataset(plainKey)?.generator)
  }
}
