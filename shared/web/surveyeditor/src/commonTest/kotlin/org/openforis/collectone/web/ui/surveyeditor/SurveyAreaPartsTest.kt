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
package org.openforis.collectone.web.ui.surveyeditor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.app.domain.model.editor.SurveyAreaSource
import org.openforis.collectone.map.LatLng

/** [SurveyAreaEditorViewModel.drawEditor] and how the Draw tab starts. */
class SurveyAreaPartsTest {
  private val triangle = listOf(LatLng(0.0, 0.0), LatLng(0.0, 1.0), LatLng(1.0, 1.0))

  @Test
  fun drawnPartsEditor_numbersNewParts() {
    val vm = SurveyAreaEditorViewModel(initial = null)

    assertEquals("r1000", vm.addDrawnPart(triangle))
    assertEquals("r1001", vm.addDrawnPart(triangle))
    assertEquals(
      listOf("PAR-1", "PAR-2"),
      vm.uiState.value.partsDataset.rows.map { it.values["id"] },
    )
  }

  @Test
  fun drawnPartsEditor_editsOnlyItsOwnDataset() {
    val vm = SurveyAreaEditorViewModel(initial = null)
    val datasetKey = vm.uiState.value.partsDataset.key
    val key = vm.addDrawnPart(triangle)

    assertEquals("", vm.drawEditor.addRow("other", geometry = triangle))
    vm.drawEditor.updateGeometry("other", key, triangle.take(1))
    assertEquals(listOf(triangle), vm.uiState.value.partsDataset.rows.map { it.geometry })

    val moved = triangle.map { LatLng(it.latitude + 1, it.longitude) }
    vm.drawEditor.updateGeometry(datasetKey, key, moved)
    assertEquals(listOf(moved), vm.uiState.value.partsDataset.rows.map { it.geometry })
    vm.deleteDrawnPart(0)
    assertTrue(vm.uiState.value.partsDataset.rows.isEmpty())
  }

  @Test
  fun drawTab_doesNotLoadAreasTooDetailedToEditByHand() {
    val detailed =
      List(MAX_DRAW_EDIT_VERTICES + 1) { i ->
        val a = 2 * kotlin.math.PI * i / (MAX_DRAW_EDIT_VERTICES + 1)
        LatLng(kotlin.math.sin(a), kotlin.math.cos(a))
      }
    val area = SurveyArea(name = "Coast", parts = listOf(detailed), source = SurveyAreaSource.Drawn)

    assertTrue(SurveyAreaEditorViewModel(area).uiState.value.drawnParts.isEmpty())
  }
}
