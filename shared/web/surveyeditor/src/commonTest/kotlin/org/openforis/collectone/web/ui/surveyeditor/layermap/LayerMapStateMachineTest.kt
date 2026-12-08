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
package org.openforis.collectone.web.ui.surveyeditor.layermap

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.EntityRow
import org.openforis.collectone.app.domain.model.editor.SampleDesignConfig
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.web.ui.surveyeditor.MapFeatureEditor

class LayerMapStateMachineTest {
  /** Linear 1:1 projection: 1 degree = 100 dp, north is negative y. */
  private class TestProjection : MapProjection {
    override fun project(latLng: LatLng): ScreenPoint =
      ScreenPoint(latLng.longitude * 100.0, -latLng.latitude * 100.0)

    override fun unproject(point: ScreenPoint): LatLng = LatLng(-point.y / 100.0, point.x / 100.0)
  }

  private class FakeFeatureEditor(
    private val onDatasetChange: (EntityDataset) -> Unit,
    private var current: EntityDataset,
  ) : MapFeatureEditor {
    val addedGeometries = mutableListOf<List<LatLng>>()
    val updatedGeometries = mutableListOf<Pair<String, List<LatLng>>>()
    private var nextId = 1

    fun syncDataset(dataset: EntityDataset) {
      current = dataset
    }

    override fun addRow(key: String, at: LatLng?, geometry: List<LatLng>?): String {
      val rowKey = "new-${nextId++}"
      val pts = geometry.orEmpty()
      addedGeometries += pts
      current = current.copy(rows = current.rows + EntityRow(key = rowKey, geometry = pts))
      onDatasetChange(current)
      return rowKey
    }

    override fun updateGeometry(key: String, rowKey: String, geometry: List<LatLng>) {
      updatedGeometries += rowKey to geometry
      current =
        current.copy(
          rows = current.rows.map { if (it.key == rowKey) it.copy(geometry = geometry) else it }
        )
      onDatasetChange(current)
    }
  }

  private class TestHarness(
    initialDataset: EntityDataset,
    initialSelected: String? = null,
    initialEditable: Boolean = true,
    startInDrawMode: Boolean = false,
  ) {
    val projection = TestProjection()
    var dataset: EntityDataset = initialDataset
    var selectedRow: String? = initialSelected
    var editable: Boolean = initialEditable
    val selectionHistory = mutableListOf<String?>()

    val editor: FakeFeatureEditor =
      FakeFeatureEditor(
        onDatasetChange = { dataset = it },
        current = initialDataset,
      )

    val machine =
      LayerMapStateMachine(
        editor = editor,
        projection = projection,
        dataset = { dataset },
        selectedRow = { selectedRow },
        editable = { editable },
        onSelect = { key ->
          selectedRow = key
          selectionHistory += key
        },
        startInDrawMode = startInDrawMode,
      )

    fun updateDataset(transform: (EntityDataset) -> EntityDataset) {
      dataset = transform(dataset)
      editor.syncDataset(dataset)
    }
  }

  private fun datasetOf(
    geometryType: GeometryType,
    rows: List<EntityRow> = emptyList(),
    generator: SampleDesignConfig? = null,
  ): EntityDataset =
    EntityDataset(
      key = "layer-1",
      kind = DatasetKind.MAP_LAYER,
      id = "layer_1",
      displayName = "Test Layer",
      geometryType = geometryType,
      keyProperty = "id",
      labelProperty = "name",
      properties = emptyList(),
      rows = rows,
      generator = generator,
    )

  // --- Point placement ---

  @Test
  fun pointPlacement_commitsImmediatelyOnFirstTapAndSelectsCreatedRow() {
    val harness =
      TestHarness(
        initialDataset = datasetOf(GeometryType.POINT),
        initialSelected = "existing-1",
      )

    harness.machine.startDrawing()
    assertTrue(harness.machine.state.value.isDrawing)
    assertNull(harness.selectedRow)

    val target = LatLng(1.0, 2.0)
    harness.machine.handleTapAt(target)

    assertFalse(harness.machine.state.value.isDrawing)
    assertTrue(harness.machine.state.value.draft.isEmpty())
    assertEquals("new-1", harness.selectedRow)
    assertEquals(listOf(listOf(target)), harness.editor.addedGeometries)
  }

  // --- Line drawing & closing ---

  @Test
  fun lineDrawing_requiresMinVerticesAndClosesOnLastVertexTap() {
    val harness = TestHarness(initialDataset = datasetOf(GeometryType.LINE_STRING))
    val p1 = LatLng(0.0, 0.0)
    val p2 = LatLng(0.0, 2.0)

    harness.machine.startDrawing()
    harness.machine.handleTapAt(p1)
    assertEquals(listOf(p1), harness.machine.state.value.draft)
    // Cannot finish a line with only 1 vertex.
    assertNull(harness.machine.finishDraft())
    assertTrue(harness.machine.state.value.isDrawing)

    // Tapping a second distinct vertex appends it.
    harness.machine.handleTapAt(p2)
    assertEquals(listOf(p1, p2), harness.machine.state.value.draft)

    // Tapping near the first vertex does NOT close a line (polygon-only behavior).
    val nearFirst = ScreenPoint(harness.projection.project(p1).x + 2.0, 0.0)
    harness.machine.handleTap(nearFirst)
    assertTrue(harness.machine.state.value.isDrawing)
    assertEquals(3, harness.machine.state.value.draftVertexCount)

    // Undo that extra vertex, then tap near the last vertex (p2) to finish.
    harness.machine.undoVertex()
    assertEquals(listOf(p1, p2), harness.machine.state.value.draft)

    val nearLast =
      ScreenPoint(
        harness.projection.project(p2).x + 3.0,
        harness.projection.project(p2).y - 3.0,
      )
    harness.machine.handleTap(nearLast)

    assertFalse(harness.machine.state.value.isDrawing)
    assertTrue(harness.machine.state.value.draft.isEmpty())
    assertEquals("new-1", harness.selectedRow)
    assertEquals(listOf(listOf(p1, p2)), harness.editor.addedGeometries)
  }

  @Test
  fun lineDrawing_finishDraftCommitsExplicitly() {
    val harness = TestHarness(initialDataset = datasetOf(GeometryType.LINE_STRING))
    val p1 = LatLng(0.0, 0.0)
    val p2 = LatLng(1.0, 1.0)

    harness.machine.startDrawing()
    harness.machine.handleTapAt(p1)
    harness.machine.handleTapAt(p2)

    val createdKey = harness.machine.finishDraft()
    assertEquals("new-1", createdKey)
    assertEquals("new-1", harness.selectedRow)
    assertFalse(harness.machine.state.value.isDrawing)
    assertEquals(listOf(listOf(p1, p2)), harness.editor.addedGeometries)
  }

  // --- Polygon drawing & closing ---

  @Test
  fun polygonDrawing_closesByTappingFirstVertexOnceThreeVerticesExist() {
    val harness = TestHarness(initialDataset = datasetOf(GeometryType.POLYGON))
    val p1 = LatLng(0.0, 0.0)
    val p2 = LatLng(0.0, 2.0)
    val p3 = LatLng(2.0, 2.0)

    harness.machine.startDrawing()
    harness.machine.handleTapAt(p1)
    harness.machine.handleTapAt(p2)
    // Two vertices are not enough to finish a polygon.
    assertNull(harness.machine.finishDraft())
    assertEquals(2, harness.machine.state.value.draftVertexCount)

    harness.machine.handleTapAt(p3)
    assertEquals(3, harness.machine.state.value.draftVertexCount)

    // Clicking near the first vertex closes and commits the polygon.
    val nearFirst = ScreenPoint(harness.projection.project(p1).x + 4.0, 0.0)
    harness.machine.handleTap(nearFirst)

    assertFalse(harness.machine.state.value.isDrawing)
    assertTrue(harness.machine.state.value.draft.isEmpty())
    assertEquals("new-1", harness.selectedRow)
    assertEquals(listOf(listOf(p1, p2, p3)), harness.editor.addedGeometries)
  }

  @Test
  fun polygonDrawing_alsoClosesByTappingLastVertex() {
    val harness = TestHarness(initialDataset = datasetOf(GeometryType.POLYGON))
    val p1 = LatLng(0.0, 0.0)
    val p2 = LatLng(0.0, 2.0)
    val p3 = LatLng(2.0, 2.0)

    harness.machine.startDrawing()
    harness.machine.handleTapAt(p1)
    harness.machine.handleTapAt(p2)
    harness.machine.handleTapAt(p3)
    harness.machine.handleTapAt(p3)

    assertFalse(harness.machine.state.value.isDrawing)
    assertEquals("new-1", harness.selectedRow)
    assertEquals(listOf(listOf(p1, p2, p3)), harness.editor.addedGeometries)
  }

  // --- Vertex undo & cancel ---

  @Test
  fun vertexUndoAndCancel_updateDraftWithoutCommitting() {
    val harness = TestHarness(initialDataset = datasetOf(GeometryType.POLYGON))
    val p1 = LatLng(0.0, 0.0)
    val p2 = LatLng(0.0, 1.0)

    harness.machine.startDrawing()
    // Undo on empty draft is a safe no-op.
    harness.machine.undoVertex()
    assertTrue(harness.machine.state.value.draft.isEmpty())

    harness.machine.handleTapAt(p1)
    harness.machine.handleTapAt(p2)
    harness.machine.undoVertex()
    assertEquals(listOf(p1), harness.machine.state.value.draft)

    harness.machine.cancelDrawing()
    assertFalse(harness.machine.state.value.isDrawing)
    assertTrue(harness.machine.state.value.draft.isEmpty())
    assertTrue(harness.editor.addedGeometries.isEmpty())
  }

  // --- Feature selection & editing ---

  @Test
  fun selection_selectsFeatureOnHitAndClearsOnBackgroundTap() {
    val square = listOf(LatLng(0.0, 0.0), LatLng(0.0, 2.0), LatLng(2.0, 2.0), LatLng(2.0, 0.0))
    val harness =
      TestHarness(
        initialDataset =
          datasetOf(GeometryType.POLYGON, rows = listOf(EntityRow("poly-1", geometry = square)))
      )

    // Tap inside polygon selects it.
    harness.machine.handleTapAt(LatLng(1.0, 1.0))
    assertEquals("poly-1", harness.selectedRow)

    // Tap far away clears selection.
    harness.machine.handleTapAt(LatLng(10.0, 10.0))
    assertNull(harness.selectedRow)
  }

  @Test
  fun vertexDrag_movesSelectedVertexContinuously() {
    val line = listOf(LatLng(0.0, 0.0), LatLng(0.0, 2.0))
    val harness =
      TestHarness(
        initialDataset =
          datasetOf(GeometryType.LINE_STRING, rows = listOf(EntityRow("line-1", geometry = line))),
        initialSelected = "line-1",
      )

    val drag = harness.machine.pickDrag(harness.projection.project(LatLng(0.0, 2.0)))
    assertNotNull(drag)

    drag.onDrag(harness.projection.project(LatLng(1.0, 2.5)))
    drag.onDrag(harness.projection.project(LatLng(1.5, 3.0)))

    assertEquals(2, harness.editor.updatedGeometries.size)
    assertEquals(
      listOf(LatLng(0.0, 0.0), LatLng(1.5, 3.0)),
      harness.dataset.rows.single().geometry,
    )
  }

  @Test
  fun midpointTap_insertsVertexIntoSelectedPolygon() {
    val square = listOf(LatLng(0.0, 0.0), LatLng(0.0, 2.0), LatLng(2.0, 2.0), LatLng(2.0, 0.0))
    val harness =
      TestHarness(
        initialDataset =
          datasetOf(GeometryType.POLYGON, rows = listOf(EntityRow("poly-1", geometry = square))),
        initialSelected = "poly-1",
      )

    // Midpoint of first segment (0,0)-(0,2) is (0,1).
    harness.machine.handleTapAt(LatLng(0.0, 1.0))

    assertEquals("poly-1", harness.selectedRow)
    assertEquals(
      listOf(
        LatLng(0.0, 0.0),
        LatLng(0.0, 1.0),
        LatLng(0.0, 2.0),
        LatLng(2.0, 2.0),
        LatLng(2.0, 0.0),
      ),
      harness.dataset.rows.single().geometry,
    )
  }

  @Test
  fun midpointDrag_insertsVertexAndDragsItImmediately() {
    val line = listOf(LatLng(0.0, 0.0), LatLng(0.0, 2.0))
    val harness =
      TestHarness(
        initialDataset =
          datasetOf(GeometryType.LINE_STRING, rows = listOf(EntityRow("line-1", geometry = line))),
        initialSelected = "line-1",
      )

    // Start drag on midpoint (0, 1).
    val drag = harness.machine.pickDrag(harness.projection.project(LatLng(0.0, 1.0)))
    assertNotNull(drag)
    assertEquals(
      listOf(LatLng(0.0, 0.0), LatLng(0.0, 1.0), LatLng(0.0, 2.0)),
      harness.dataset.rows.single().geometry,
    )

    // Drag the newly inserted vertex to (1, 1).
    drag.onDrag(harness.projection.project(LatLng(1.0, 1.0)))
    assertEquals(
      listOf(LatLng(0.0, 0.0), LatLng(1.0, 1.0), LatLng(0.0, 2.0)),
      harness.dataset.rows.single().geometry,
    )
  }

  @Test
  fun featureBodyDrag_translatesAllVerticesAndIgnoresBackground() {
    val square = listOf(LatLng(0.0, 0.0), LatLng(0.0, 2.0), LatLng(2.0, 2.0), LatLng(2.0, 0.0))
    val harness =
      TestHarness(
        initialDataset =
          datasetOf(GeometryType.POLYGON, rows = listOf(EntityRow("poly-1", geometry = square))),
        initialSelected = "poly-1",
      )

    // Background drag returns null so the map pans instead.
    assertNull(harness.machine.pickDrag(harness.projection.project(LatLng(10.0, 10.0))))

    // Drag from polygon center (1,1) to (2,3) -> delta (+1, +2).
    val drag = harness.machine.pickDrag(harness.projection.project(LatLng(1.0, 1.0)))
    assertNotNull(drag)
    drag.onDrag(harness.projection.project(LatLng(2.0, 3.0)))

    assertEquals(
      listOf(LatLng(1.0, 2.0), LatLng(1.0, 4.0), LatLng(3.0, 4.0), LatLng(3.0, 2.0)),
      harness.dataset.rows.single().geometry,
    )
  }

  @Test
  fun pickDrag_returnsNullWhileDrawing() {
    val square = listOf(LatLng(0.0, 0.0), LatLng(0.0, 2.0), LatLng(2.0, 2.0), LatLng(2.0, 0.0))
    val harness =
      TestHarness(
        initialDataset =
          datasetOf(GeometryType.POLYGON, rows = listOf(EntityRow("poly-1", geometry = square))),
        initialSelected = "poly-1",
      )

    harness.machine.startDrawing()
    assertNull(harness.machine.pickDrag(harness.projection.project(LatLng(0.0, 0.0))))
  }

  // --- Switching geometry modes ---

  @Test
  fun switchingGeometryModes_clearsStaleDraftAndAppliesNewModeRules() {
    val harness = TestHarness(initialDataset = datasetOf(GeometryType.POLYGON))
    harness.machine.startDrawing()
    harness.machine.handleTapAt(LatLng(0.0, 0.0))
    harness.machine.handleTapAt(LatLng(0.0, 1.0))
    assertEquals(2, harness.machine.state.value.draftVertexCount)

    // Switch dataset from POLYGON to LINE_STRING.
    harness.updateDataset { it.copy(geometryType = GeometryType.LINE_STRING) }
    harness.machine.onGeometryTypeChanged()

    assertTrue(harness.machine.state.value.isDrawing)
    assertTrue(harness.machine.state.value.draft.isEmpty())

    // Switch to POINT: next single tap commits a point immediately.
    harness.updateDataset { it.copy(geometryType = GeometryType.POINT) }
    harness.machine.onGeometryTypeChanged()
    val pt = LatLng(3.0, 4.0)
    harness.machine.handleTapAt(pt)

    assertFalse(harness.machine.state.value.isDrawing)
    assertEquals(listOf(listOf(pt)), harness.editor.addedGeometries)
  }

  // --- Read-only guards ---

  @Test
  fun readOnly_blocksDrawingMidpointInsertAndDragsButAllowsSelection() {
    val square = listOf(LatLng(0.0, 0.0), LatLng(0.0, 2.0), LatLng(2.0, 2.0), LatLng(2.0, 0.0))
    val harness =
      TestHarness(
        initialDataset =
          datasetOf(GeometryType.POLYGON, rows = listOf(EntityRow("poly-1", geometry = square))),
        initialSelected = "poly-1",
        initialEditable = false,
        startInDrawMode = true,
      )

    // Even with startInDrawMode = true, read-only starts in SELECT mode.
    assertFalse(harness.machine.state.value.isDrawing)

    // startDrawing() is ignored and preserves selection.
    harness.machine.startDrawing()
    assertFalse(harness.machine.state.value.isDrawing)
    assertEquals("poly-1", harness.selectedRow)

    // finishDraft() is rejected when read-only.
    assertNull(harness.machine.finishDraft(square))
    assertTrue(harness.editor.addedGeometries.isEmpty())

    // Vertex drag, midpoint drag, and body drag are all blocked.
    assertNull(harness.machine.pickDrag(harness.projection.project(LatLng(0.0, 0.0))))
    assertNull(harness.machine.pickDrag(harness.projection.project(LatLng(0.0, 1.0))))
    assertNull(harness.machine.pickDrag(harness.projection.project(LatLng(1.0, 1.0))))

    // Tapping a midpoint does NOT insert a vertex when read-only.
    harness.machine.handleTapAt(LatLng(0.0, 1.0))
    assertTrue(harness.editor.updatedGeometries.isEmpty())

    // Selection still works when read-only.
    harness.machine.handleTapAt(LatLng(10.0, 10.0))
    assertNull(harness.selectedRow)
    harness.machine.handleTapAt(LatLng(1.0, 1.0))
    assertEquals("poly-1", harness.selectedRow)
  }

  @Test
  fun becomingReadOnlyWhileDrawing_cancelsActiveDrawAndDiscardsDraft() {
    val harness = TestHarness(initialDataset = datasetOf(GeometryType.POLYGON))
    harness.machine.startDrawing()
    harness.machine.handleTapAt(LatLng(0.0, 0.0))
    assertTrue(harness.machine.state.value.isDrawing)
    assertEquals(1, harness.machine.state.value.draftVertexCount)

    harness.editable = false
    harness.machine.onEditableChanged(false)

    assertFalse(harness.machine.state.value.isDrawing)
    assertTrue(harness.machine.state.value.draft.isEmpty())
    assertTrue(harness.editor.addedGeometries.isEmpty())
  }

  // --- Hover, basemap, hints, and zoom focus ---

  @Test
  fun hoverAndBasemap_updateStateAndUnprojectCoordinates() {
    val harness = TestHarness(initialDataset = datasetOf(GeometryType.POINT))

    assertEquals(EditorBasemap.TERRAIN, harness.machine.state.value.basemap)
    harness.machine.setBasemap(EditorBasemap.SATELLITE)
    assertEquals(EditorBasemap.SATELLITE, harness.machine.state.value.basemap)

    assertNull(harness.machine.hoverLatLng())
    harness.machine.updateHover(ScreenPoint(200.0, -100.0))
    assertEquals(ScreenPoint(200.0, -100.0), harness.machine.state.value.hover)
    assertEquals(LatLng(1.0, 2.0), harness.machine.hoverLatLng())

    harness.machine.updateHover(null)
    assertNull(harness.machine.state.value.hover)
    assertNull(harness.machine.hoverLatLng())
  }

  @Test
  fun deriveHint_coversAllToolGeometrySelectionAndReadOnlyStates() {
    val selectState = LayerMapInteractionState(tool = MapTool.SELECT)
    val drawEmpty = LayerMapInteractionState(tool = MapTool.DRAW, draft = emptyList())
    val drawWithVertex =
      LayerMapInteractionState(tool = MapTool.DRAW, draft = listOf(LatLng(0.0, 0.0)))

    assertEquals(
      LayerMapHint.EXAMPLE_PREVIEW,
      drawEmpty.deriveHint(
        GeometryType.POLYGON,
        hasSelection = false,
        geometryEditable = true,
        isExamplePreview = true,
      ),
    )
    assertEquals(
      LayerMapHint.LOCKED,
      selectState.deriveHint(GeometryType.POLYGON, hasSelection = true, geometryEditable = false),
    )
    assertEquals(
      LayerMapHint.PLACE_POINT,
      drawEmpty.deriveHint(GeometryType.POINT, hasSelection = false, geometryEditable = true),
    )
    assertEquals(
      LayerMapHint.START_LINE,
      drawEmpty.deriveHint(GeometryType.LINE_STRING, hasSelection = false, geometryEditable = true),
    )
    assertEquals(
      LayerMapHint.CONTINUE_LINE,
      drawWithVertex.deriveHint(
        GeometryType.LINE_STRING,
        hasSelection = false,
        geometryEditable = true,
      ),
    )
    assertEquals(
      LayerMapHint.START_POLYGON,
      drawEmpty.deriveHint(GeometryType.POLYGON, hasSelection = false, geometryEditable = true),
    )
    assertEquals(
      LayerMapHint.CONTINUE_POLYGON,
      drawWithVertex.deriveHint(
        GeometryType.POLYGON,
        hasSelection = false,
        geometryEditable = true,
      ),
    )
    assertEquals(
      LayerMapHint.MOVE_POINT,
      selectState.deriveHint(GeometryType.POINT, hasSelection = true, geometryEditable = true),
    )
    assertEquals(
      LayerMapHint.RESHAPE,
      selectState.deriveHint(GeometryType.POLYGON, hasSelection = true, geometryEditable = true),
    )
    assertEquals(
      LayerMapHint.SELECT,
      selectState.deriveHint(GeometryType.POLYGON, hasSelection = false, geometryEditable = true),
    )
  }

  @Test
  fun zoomInFocusPoint_prefersSelectedCentroidThenNearestGeneratedRow() {
    val nearRow = EntityRow("near", geometry = listOf(LatLng(0.1, 0.1)))
    val farRow = EntityRow("far", geometry = listOf(LatLng(5.0, 5.0)))
    val generatedDataset =
      datasetOf(
        GeometryType.POINT,
        rows = listOf(farRow, nearRow),
        generator = SampleDesignConfig(),
      )

    // Selected row wins over proximity.
    assertEquals(
      LatLng(5.0, 5.0),
      zoomInFocusPoint(generatedDataset, selectedRow = "far", cameraCenter = LatLng(0.0, 0.0)),
    )
    // Generated layer without selection focuses on nearest row to camera center.
    assertEquals(
      LatLng(0.1, 0.1),
      zoomInFocusPoint(generatedDataset, selectedRow = null, cameraCenter = LatLng(0.0, 0.0)),
    )
    // Non-generated layer without selection returns null (zoom around current center).
    val manualDataset = datasetOf(GeometryType.POINT, rows = listOf(nearRow))
    assertNull(zoomInFocusPoint(manualDataset, selectedRow = null, cameraCenter = LatLng(0.0, 0.0)))
  }
}
