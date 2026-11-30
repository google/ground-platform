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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.v2.app.domain.model.editor.SurveyArea
import org.openforis.collectone.v2.app.domain.model.editor.SurveyAreaSource
import org.openforis.collectone.v2.app.ui.text.toUiText
import org.openforis.collectone.v2.map.LatLng
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.surveyeditor_area_shapefile_coming_soon
import org.openforis.collectone.v2.web.resources.web_file_read_failed
import org.openforis.collectone.v2.web.ui.common.TextFilePickResult

class SurveyAreaEditorViewModelTest {
  private val multiPolygon =
    """
    {"type": "Feature", "properties": {"name": "Twin lakes"},
     "geometry": {"type": "MultiPolygon", "coordinates": [
       [[[36.90,-0.40],[36.92,-0.40],[36.92,-0.42],[36.90,-0.40]]],
       [[[36.95,-0.40],[36.97,-0.40],[36.97,-0.42],[36.95,-0.42],[36.95,-0.40]],
        [[36.955,-0.405],[36.96,-0.405],[36.96,-0.41],[36.955,-0.405]]]
     ]}}
    """
      .trimIndent()

  @Test
  fun upload_geoJsonMultiPolygonBecomesParts() {
    val editor = SurveyAreaEditorViewModel(initial = null)
    editor.loadFile("lakes.geojson", multiPolygon)

    val uiState = editor.uiState.value
    val area = assertNotNull(uiState.uploadedArea())
    assertEquals("Twin lakes", area.name)
    assertEquals(2, area.parts.size)
    assertEquals(listOf(3, 4), area.parts.map { it.size })
    assertEquals(SurveyAreaSource.Uploaded("lakes.geojson"), area.source)
    // The hole in the second part is dropped with a warning.
    assertTrue(uiState.upload!!.result.warnings.isNotEmpty())
  }

  @Test
  fun upload_kmlPolygon() {
    val kml =
      """
      <kml xmlns="http://www.opengis.net/kml/2.2"><Document><Placemark><name>Block A</name>
        <Polygon><outerBoundaryIs><LinearRing><coordinates>
          36.90,-0.40,0 36.92,-0.40,0 36.92,-0.42,0 36.90,-0.40,0
        </coordinates></LinearRing></outerBoundaryIs></Polygon>
      </Placemark></Document></kml>
      """
        .trimIndent()
    val editor = SurveyAreaEditorViewModel(initial = null)
    editor.onFilePicked(TextFilePickResult.Picked("block.kml", kml))

    val area = assertNotNull(editor.uiState.value.uploadedArea())
    assertEquals("Block A", area.name)
    assertEquals(1, area.parts.size)
  }

  @Test
  fun upload_pointsAreIgnored() {
    val geojson =
      """
      {"type": "FeatureCollection", "features": [
        {"type": "Feature", "properties": {},
         "geometry": {"type": "Point", "coordinates": [36.9, -0.4]}}
      ]}
      """
        .trimIndent()
    val editor = SurveyAreaEditorViewModel(initial = null)
    editor.loadFile("wells.geojson", geojson)
    assertNull(editor.uiState.value.uploadedArea())
    assertEquals(1, editor.uiState.value.ignoredUploadFeatures)
  }

  @Test
  fun upload_invalidFileReportsErrors() {
    val editor = SurveyAreaEditorViewModel(initial = null)
    editor.loadFile("broken.geojson", "{not json")
    assertNull(editor.uiState.value.uploadedArea())
    assertTrue(editor.uiState.value.upload!!.result.errors.isNotEmpty())
  }

  @Test
  fun shapefile_explainsItIsComingSoon() {
    val editor = SurveyAreaEditorViewModel(initial = null)
    editor.chooseShapefile()
    assertEquals(
      Res.string.surveyeditor_area_shapefile_coming_soon.toUiText(),
      editor.uiState.value.uploadMessage,
    )
    assertNull(editor.uiState.value.upload)
  }

  @Test
  fun pickerFailure_isShownAndCancelIsIgnored() {
    val editor = SurveyAreaEditorViewModel(initial = null)
    editor.onFilePicked(TextFilePickResult.Cancelled)
    assertNull(editor.uiState.value.uploadMessage)
    val readFailed = Res.string.web_file_read_failed.toUiText("block.kml")
    editor.onFilePicked(TextFilePickResult.Failed(readFailed))
    assertEquals(readFailed, editor.uiState.value.uploadMessage)
  }

  @Test
  fun draw_addAndDeleteParts() {
    val editor = SurveyAreaEditorViewModel(initial = null)
    assertNull(editor.uiState.value.drawnArea())

    editor.addDrawnPart(listOf(LatLng(0.0, 0.0), LatLng(0.0, 1.0), LatLng(1.0, 1.0)))
    editor.addDrawnPart(listOf(LatLng(2.0, 2.0), LatLng(2.0, 3.0), LatLng(3.0, 3.0)))
    editor.updateDrawName("  Two fields ")

    val area = assertNotNull(editor.uiState.value.drawnArea())
    assertEquals("Two fields", area.name)
    assertEquals(2, area.parts.size)
    assertEquals(SurveyAreaSource.Drawn, area.source)

    editor.deleteDrawnPart(0)
    assertEquals(1, editor.uiState.value.drawnArea()?.parts?.size)
    editor.deleteDrawnPart(0)
    assertNull(editor.uiState.value.drawnArea())
  }

  @Test
  fun draw_startsFromTheCurrentArea() {
    val initial =
      SurveyArea(
        name = "Existing",
        parts = listOf(listOf(LatLng(0.0, 0.0), LatLng(0.0, 1.0), LatLng(1.0, 1.0))),
      )
    val editor = SurveyAreaEditorViewModel(initial)
    assertEquals(initial.parts, editor.uiState.value.drawnParts)
    assertEquals("Existing", editor.uiState.value.drawName)
  }

  @Test
  fun editUploadInDrawTab_copiesParts() {
    val editor = SurveyAreaEditorViewModel(initial = null)
    editor.loadFile("lakes.geojson", multiPolygon)
    editor.editUploadInDrawTab()
    val uiState = editor.uiState.value
    assertEquals(SurveyAreaEditorTab.DRAW, uiState.tab)
    assertEquals(2, uiState.drawnParts.size)
    assertEquals("Twin lakes", uiState.drawName)
  }
}
