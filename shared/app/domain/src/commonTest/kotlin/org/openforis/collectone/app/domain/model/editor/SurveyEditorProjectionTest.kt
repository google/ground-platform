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
package org.openforis.collectone.app.domain.model.editor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.FormAvailability
import org.openforis.collectone.core.geo.GeometryProtos
import org.openforis.collectone.core.geo.geoid.AgStackGeoId
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.map.LatLng

/** Projecting a published draft's Forms onto the runtime Forms list. */
class SurveyEditorProjectionTest {
  private val plots =
    EntityDataset(
      key = "d1",
      kind = DatasetKind.MAP_LAYER,
      id = "plots",
      displayName = "Plots",
      keyProperty = "plot_id",
      labelProperty = "plot_id",
      properties = listOf(EntityProperty("plot_id", "Plot ID")),
    )

  private fun project(form: EditorForm) =
    SurveyEditorProjection.project(
        draft =
          SurveyEditorDraft.blank("s")
            .copy(forms = listOf(SurveyEditorForm("f1", form)), datasets = listOf(plots)),
        previous = SurveyEditorDraft.blank("s"),
        surveyId = "s",
        forms = emptyList(),
        mapLayers = emptyList(),
        entities = emptyList(),
      )
      .forms
      .single()

  @Test
  fun newFormThatUpdatesTheSelectedFeature_isOfferedOnThatFeature() {
    val item =
      project(
        EditorFormTemplates.blank("form_check", "Check")
          .copy(
            saveTo = EditorSaveTo(mode = SaveToMode.UPDATE, targetDatasetId = plots.id),
            availability = FormAvailability.WEB,
          )
      )
    assertTrue(item.requiresEntity)
    assertEquals(plots.id, item.targetDatasetId)
    // The web dashboard only offers Forms with an entity selection on a selected feature.
    assertTrue(item.hasEntitySelectQuestion)
  }

  @Test
  fun formThatAddsFeatures_hasNoEntitySelection() {
    val item = project(EditorFormTemplates.blank("form_add", "Add"))
    assertFalse(item.requiresEntity)
    assertFalse(item.hasEntitySelectQuestion)
  }

  @Test
  fun editingRowGeometry_recomputesAgStackGeoId_whileUnchangedGeometryPreservesFallbackGeoId() {
    val surveyId = "00000099-56d7-5c1d-9457-7457267120a3"
    val ring1 =
      listOf(
        LatLng(30.311450431756946, 76.88855767250062),
        LatLng(30.310732833916543, 76.88841819763184),
        LatLng(30.31070505582999, 76.88945889472961),
        LatLng(30.311399505631794, 76.8894535303116),
      )
    val candidates1 =
      AgStackGeoId.forGeometry(
        GeometryProtos.polygon(
          listOf(ring1.map { GeometryProtos.position(it.latitude, it.longitude) })
        )
      )!!
    val layer =
      plots.copy(
        geometryType = GeometryType.POLYGON,
        rows =
          listOf(
            EntityRow(
              key = "r1",
              values = mapOf("plot_id" to "P001"),
              geometry = ring1,
            )
          ),
      )
    val draft = SurveyEditorDraft.blank(surveyId).copy(datasets = listOf(layer))
    val initial =
      SurveyEditorProjection.project(
        draft = draft,
        previous = SurveyEditorDraft.blank(surveyId),
        surveyId = surveyId,
        forms = emptyList(),
        mapLayers = emptyList(),
        entities = emptyList(),
      )
    assertEquals(candidates1.primary, initial.entities.single().geoId)

    // Simulate the server/AgStack confirming the level-20 fallback GeoID on sync.
    val syncedWithFallback = initial.entities.map { it.copy(geoId = candidates1.fallback) }
    val reprojectedUnchanged =
      SurveyEditorProjection.project(
        draft = draft,
        previous = draft,
        surveyId = surveyId,
        forms = initial.forms,
        mapLayers = initial.mapLayers,
        entities = syncedWithFallback,
      )
    assertEquals(candidates1.fallback, reprojectedUnchanged.entities.single().geoId)

    // Moving a vertex must invalidate the stale GeoID and compute the new geometry's candidate.
    val movedRing = ring1.dropLast(1) + LatLng(30.3130, 76.8910)
    val movedDraft =
      draft.copy(
        datasets = listOf(layer.copy(rows = listOf(layer.rows.single().copy(geometry = movedRing))))
      )
    val reprojectedMoved =
      SurveyEditorProjection.project(
        draft = movedDraft,
        previous = draft,
        surveyId = surveyId,
        forms = initial.forms,
        mapLayers = initial.mapLayers,
        entities = syncedWithFallback,
      )
    val movedGeoId = reprojectedMoved.entities.single().geoId
    assertTrue(AgStackGeoId.isValidFormat(movedGeoId))
    assertNotEquals(candidates1.fallback, movedGeoId)
    assertNotEquals(candidates1.primary, movedGeoId)
  }

  @Test
  fun project_computesPolygonMeasures_andUpdatesWhenVerticesMove() {
    val square =
      listOf(
        LatLng(0.0, 36.0),
        LatLng(0.0, 36.000898),
        LatLng(0.000904, 36.000898),
        LatLng(0.000904, 36.0),
      )
    val layer =
      EntityDataset(
        key = "d1",
        id = "plots",
        displayName = "Plots",
        kind = DatasetKind.MAP_LAYER,
        geometryType = GeometryType.POLYGON,
        keyProperty = "id",
        labelProperty = "id",
        properties = emptyList(),
        rows =
          listOf(
            EntityRow(key = "r1", values = mapOf("id" to "p1"), geometry = square),
            EntityRow(key = "r2", values = mapOf("id" to "p2"), geometry = emptyList()),
          ),
      )
    val draft = SurveyEditorDraft.blank(surveyId = "s-measures").copy(datasets = listOf(layer))

    val initial =
      SurveyEditorProjection.project(
        draft = draft,
        previous = SurveyEditorDraft.blank(surveyId = "s-measures"),
        surveyId = "s-measures",
        forms = emptyList(),
        mapLayers = emptyList(),
        entities = emptyList(),
      )
    val measured = initial.entities.first { it.label == "p1" }
    assertEquals(1.0, measured.areaHectares, 0.01)
    assertEquals(400, measured.perimeterMeters)
    // A row without vertices receives a fallback shape, so measures stay 0 / 0.
    val placeholder = initial.entities.first { it.label == "p2" }
    assertEquals(0.0, placeholder.areaHectares)
    assertEquals(0, placeholder.perimeterMeters)

    // Doubling the east-west edge doubles the area and changes the perimeter.
    val wider =
      listOf(
        LatLng(0.0, 36.0),
        LatLng(0.0, 36.001796),
        LatLng(0.000904, 36.001796),
        LatLng(0.000904, 36.0),
      )
    val updatedDraft =
      draft.copy(
        datasets =
          listOf(
            layer.copy(
              rows = listOf(EntityRow(key = "r1", values = mapOf("id" to "p1"), geometry = wider))
            )
          )
      )
    val updated =
      SurveyEditorProjection.project(
        draft = updatedDraft,
        previous = draft,
        surveyId = "s-measures",
        forms = initial.forms,
        mapLayers = initial.mapLayers,
        entities = initial.entities,
      )
    val resized = updated.entities.single()
    assertEquals(2.0, resized.areaHectares, 0.02)
    assertEquals(600, resized.perimeterMeters)
  }
}
