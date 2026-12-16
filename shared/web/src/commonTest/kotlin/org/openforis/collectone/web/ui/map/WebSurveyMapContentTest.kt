/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.web.ui.map

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.app.ui.map.SurveyMap
import org.openforis.collectone.app.ui.map.SurveyMapIds
import org.openforis.collectone.app.ui.map.content.SurveyMapContent
import org.openforis.collectone.app.ui.map.mainSurveyMap
import org.openforis.collectone.web.ui.WebAppState
import org.openforis.collectone.web.ui.surveyeditor.surveyEditorViewModel
import org.openforis.collectone.web.ui.surveyeditor.ui

/** The survey map's content after edits only the web console makes (layer styles, imagery). */
class WebSurveyMapContentTest {
  private val state = WebAppState(dataHolder = sampleDataHolder())

  private fun SurveyMap.entityFeatures() =
    content.sources.first { it.id == SurveyMapContent.ENTITY_SOURCE }.features

  @Test
  fun main_usesThePublishedSurveyEditorLayerStyle() {
    val editor = surveyEditorViewModel(state.dataHolder.appData.value.editorDraft)
    val plots = editor.ui.mapLayers.first { it.id == "shade_monitoring_plots" }
    editor.updateDataset(plots.key) {
      it.copy(style = it.style.copy(colorHex = "#AD1457", iconName = "flag"))
    }
    state.dataHolder.launch {
      state.dataHolder.surveyEditorRepository.saveDraft(
        state.viewModels.dashboardSurveys.uiState.value.activeSurveyId,
        editor.ui.survey.draft,
      )
    }

    val layer =
      state.viewModels.dashboard.uiState.value.survey.mapLayers.first {
        it.datasetId == "shade_monitoring_plots"
      }
    assertEquals(0xFFAD1457, layer.colorArgb)
    assertEquals("flag", layer.iconName)
    val layerEntityIds =
      state.viewModels.surveyMap.uiState.value.survey.visibleMapEntities
        .filter { it.layerId == layer.id }
        .map { it.id }
        .toSet()
    assertTrue(layerEntityIds.isNotEmpty())
    val map = state.viewModels.mainSurveyMap()
    map
      .entityFeatures()
      .filter {
        SurveyMapIds.entityIdOf(it.id) in layerEntityIds &&
          it.properties[SurveyMapContent.PROP_KIND] != SurveyMapContent.KIND_VERTEX
      }
      .forEach { assertEquals("#AD1457", it.properties["stroke"]) }
  }
}
