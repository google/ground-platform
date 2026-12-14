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
package org.openforis.collectone.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.serialization.TextProtoSerializer
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.ui.resources.Res
import org.openforis.collectone.ui.resources.forms_map_no_point
import org.openforis.collectone.ui.resources.forms_map_point_placed
import org.openforis.collectone.ui.resources.forms_map_unfinished_line
import org.openforis.collectone.ui.resources.forms_map_unfinished_point
import org.openforis.collectone.ui.resources.forms_map_unfinished_polygon
import org.openforis.collectone.ui.resources.forms_vertex_count

class CompactMapDrawingTest {

  private val formTextProto =
    """
    form_id: "geometry_survey"
    title: "Geometry Survey"
    version: "1"
    model {
      primary_instance {
        record_schema {
          name: "data"
          title: "Geometry Survey"
          fields { name: "plot_center" type: TYPE_GEOPOINT }
          fields { name: "trail_path" type: TYPE_GEOTRACE }
          fields { name: "field_boundary" type: TYPE_GEOSHAPE }
        }
      }
      bindings { field_path: "plot_center" type: TYPE_GEOPOINT }
      bindings { field_path: "trail_path" type: TYPE_GEOTRACE }
      bindings { field_path: "field_boundary" type: TYPE_GEOSHAPE }
    }
    view {
      components {
        control { field_ref: "plot_center" type: CONTROL_INPUT label { text: "Plot Center" } }
      }
      components {
        control { field_ref: "trail_path" type: CONTROL_INPUT label { text: "Trail Path" } }
      }
      components {
        control { field_ref: "field_boundary" type: CONTROL_INPUT label { text: "Field Boundary" } }
      }
    }
    """
      .trimIndent()

  private val point = "/data/plot_center"
  private val line = "/data/trail_path"
  private val polygon = "/data/field_boundary"

  private fun controller() =
    FormRunnerViewModel(formDef = TextProtoSerializer.deserializeFormDef(formTextProto))

  private fun vertices(controller: FormRunnerViewModel, path: String, kind: MapDrawingKind) =
    mapDrawingVertices(controller.formState.fieldStates.getValue(path), kind).map {
      it.latitude to it.longitude
    }

  @Test
  fun mapDrawingKindOf_mapsGeometryTypesOnly() {
    assertEquals(MapDrawingKind.POINT, mapDrawingKindOf(DataType.TYPE_GEOPOINT))
    assertEquals(MapDrawingKind.LINE, mapDrawingKindOf(DataType.TYPE_GEOTRACE))
    assertEquals(MapDrawingKind.POLYGON, mapDrawingKindOf(DataType.TYPE_GEOSHAPE))
    assertNull(mapDrawingKindOf(DataType.TYPE_STRING))
    assertNull(mapDrawingKindOf(DataType.TYPE_INT32))
  }

  @Test
  fun addMapDrawingVertex_pointIsReplacedByEachClick() {
    val controller = controller()
    assertTrue(vertices(controller, point, MapDrawingKind.POINT).isEmpty())

    val first = controller.addMapDrawingVertex(point, MapDrawingKind.POINT, -1.29, 36.82)
    assertEquals(1, first.size)
    assertEquals(listOf(-1.29 to 36.82), vertices(controller, point, MapDrawingKind.POINT))

    val second = controller.addMapDrawingVertex(point, MapDrawingKind.POINT, -1.30, 36.83)
    assertEquals(1, second.size)
    assertEquals(listOf(-1.30 to 36.83), vertices(controller, point, MapDrawingKind.POINT))
  }

  @Test
  fun addMapDrawingVertex_lineAndPolygonAppendInOrder() {
    val controller = controller()

    controller.addMapDrawingVertex(line, MapDrawingKind.LINE, 0.0, 0.0)
    val afterSecond = controller.addMapDrawingVertex(line, MapDrawingKind.LINE, 1.0, 1.0)
    assertEquals(2, afterSecond.size)
    assertEquals(listOf(0.0 to 0.0, 1.0 to 1.0), vertices(controller, line, MapDrawingKind.LINE))

    controller.addMapDrawingVertex(polygon, MapDrawingKind.POLYGON, 0.0, 0.0)
    controller.addMapDrawingVertex(polygon, MapDrawingKind.POLYGON, 0.0, 1.0)
    val afterThird = controller.addMapDrawingVertex(polygon, MapDrawingKind.POLYGON, 1.0, 1.0)
    assertEquals(3, afterThird.size)
    assertEquals(
      listOf(0.0 to 0.0, 0.0 to 1.0, 1.0 to 1.0),
      vertices(controller, polygon, MapDrawingKind.POLYGON),
    )
    // Drawing one question leaves the others alone.
    assertEquals(2, vertices(controller, line, MapDrawingKind.LINE).size)
  }

  @Test
  fun undoMapDrawingVertex_removesLastVertex_andClearsWhenNoneLeft() {
    val controller = controller()
    controller.addMapDrawingVertex(line, MapDrawingKind.LINE, 0.0, 0.0)
    controller.addMapDrawingVertex(line, MapDrawingKind.LINE, 1.0, 1.0)
    controller.addMapDrawingVertex(line, MapDrawingKind.LINE, 2.0, 2.0)

    controller.undoMapDrawingVertex(line, MapDrawingKind.LINE)
    assertEquals(listOf(0.0 to 0.0, 1.0 to 1.0), vertices(controller, line, MapDrawingKind.LINE))

    controller.undoMapDrawingVertex(line, MapDrawingKind.LINE)
    controller.undoMapDrawingVertex(line, MapDrawingKind.LINE)
    assertTrue(vertices(controller, line, MapDrawingKind.LINE).isEmpty())

    // Undoing an empty question is a no-op.
    controller.undoMapDrawingVertex(line, MapDrawingKind.LINE)
    assertTrue(vertices(controller, line, MapDrawingKind.LINE).isEmpty())

    controller.addMapDrawingVertex(point, MapDrawingKind.POINT, -1.29, 36.82)
    controller.undoMapDrawingVertex(point, MapDrawingKind.POINT)
    assertTrue(vertices(controller, point, MapDrawingKind.POINT).isEmpty())
  }

  @Test
  fun setMapDrawingVertices_emptyClearsTheAnswer() {
    val controller = controller()
    controller.addMapDrawingVertex(polygon, MapDrawingKind.POLYGON, 0.0, 0.0)
    controller.addMapDrawingVertex(polygon, MapDrawingKind.POLYGON, 0.0, 1.0)
    controller.setMapDrawingVertices(polygon, MapDrawingKind.POLYGON, emptyList())
    assertTrue(vertices(controller, polygon, MapDrawingKind.POLYGON).isEmpty())
  }

  @Test
  fun mapDrawingSummary_describesProgressPerKind() {
    assertEquals(
      FormUiText.Resource(Res.string.forms_map_no_point),
      mapDrawingSummary(MapDrawingKind.POINT, 0),
    )
    assertEquals(
      FormUiText.Resource(Res.string.forms_map_point_placed),
      mapDrawingSummary(MapDrawingKind.POINT, 1),
    )
    assertEquals(
      FormUiText.Plural(Res.plurals.forms_vertex_count, 1),
      mapDrawingSummary(MapDrawingKind.LINE, 1),
    )
    assertEquals(
      FormUiText.Plural(Res.plurals.forms_vertex_count, 3),
      mapDrawingSummary(MapDrawingKind.POLYGON, 3),
    )
    assertEquals(
      FormUiText.Plural(Res.plurals.forms_vertex_count, 0),
      mapDrawingSummary(MapDrawingKind.POLYGON, 0),
    )
  }

  private fun at(latitude: Double, longitude: Double) =
    GeoPoint(latitude = latitude, longitude = longitude)

  @Test
  fun isMapDrawingComplete_requiresAPolygonToBeClosedWithThreeDistinctVertices() {
    val polygon = MapDrawingKind.POLYGON
    // An open outline is never a polygon, however many vertices it has.
    assertFalse(isMapDrawingComplete(polygon, distinctVertexCount = 3, isRingClosed = false))
    assertFalse(isMapDrawingComplete(polygon, distinctVertexCount = 12, isRingClosed = false))
    // Nor is a closed ring over fewer than 3 distinct vertices.
    assertFalse(isMapDrawingComplete(polygon, distinctVertexCount = 2, isRingClosed = true))
    assertTrue(isMapDrawingComplete(polygon, distinctVertexCount = 3, isRingClosed = true))

    // Lines and points have no ring: enough vertices complete them.
    assertFalse(isMapDrawingComplete(MapDrawingKind.LINE, 1, isRingClosed = false))
    assertTrue(isMapDrawingComplete(MapDrawingKind.LINE, 2, isRingClosed = false))
    assertFalse(isMapDrawingComplete(MapDrawingKind.POINT, 0, isRingClosed = false))
    assertTrue(isMapDrawingComplete(MapDrawingKind.POINT, 1, isRingClosed = false))
  }

  @Test
  fun distinctMapDrawingVertexCount_countsARepeatedPositionOnce() {
    assertEquals(0, distinctMapDrawingVertexCount(emptyList()))
    assertEquals(
      2,
      distinctMapDrawingVertexCount(listOf(at(0.0, 0.0), at(0.0, 1.0), at(0.0, 0.0))),
    )
  }

  @Test
  fun closesMapDrawingRing_onlyForAClickOnTheFirstVertexOfAPolygonWithThreeDistinctVertices() {
    val triangle = listOf(at(0.0, 0.0), at(0.0, 1.0), at(1.0, 1.0))
    val polygon = MapDrawingKind.POLYGON

    assertTrue(closesMapDrawingRing(polygon, triangle, 0.0, 0.0))
    // Any other position adds a vertex instead, the last vertex included.
    assertFalse(closesMapDrawingRing(polygon, triangle, 1.0, 1.0))
    assertFalse(closesMapDrawingRing(polygon, triangle, 0.5, 0.5))
    // Too few distinct vertices to close.
    assertFalse(closesMapDrawingRing(polygon, triangle.take(2), 0.0, 0.0))
    assertFalse(
      closesMapDrawingRing(polygon, listOf(at(0.0, 0.0), at(0.0, 1.0), at(0.0, 1.0)), 0.0, 0.0)
    )
    assertFalse(closesMapDrawingRing(polygon, emptyList(), 0.0, 0.0))
    // A line has no ring to close.
    assertFalse(closesMapDrawingRing(MapDrawingKind.LINE, triangle, 0.0, 0.0))
  }

  @Test
  fun host_byDefault_finishesAnyShapeWithEnoughDistinctVertices_andUndoesNoStepOfItsOwn() {
    val host =
      object : CompactMapDrawingHost {
        override val activeDrawingPath: String? = null

        override fun startDrawing(path: String, kind: MapDrawingKind) = Unit

        override fun stopDrawing() = Unit
      }
    val triangle = listOf(at(0.0, 0.0), at(0.0, 1.0), at(1.0, 1.0))

    assertTrue(host.canFinishDrawing(MapDrawingKind.POLYGON, triangle))
    assertFalse(host.canFinishDrawing(MapDrawingKind.POLYGON, triangle.take(2)))
    assertFalse(host.canFinishDrawing(MapDrawingKind.POLYGON, triangle.take(2) + triangle.first()))
    assertTrue(host.canFinishDrawing(MapDrawingKind.LINE, triangle.take(2)))
    assertFalse(host.undoDrawingStep())
  }

  /**
   * A host drawing [activeDrawingPath] that holds back submitting, with the default finish rule.
   */
  private class BlockingHost(
    override var activeDrawingPath: String?,
    override val blocksSubmitWhileUnfinished: Boolean = true,
    private val isRingClosed: Boolean = true,
  ) : CompactMapDrawingHost {
    override fun startDrawing(path: String, kind: MapDrawingKind) = Unit

    override fun stopDrawing() = Unit

    override fun canFinishDrawing(kind: MapDrawingKind, vertices: List<GeoPoint>): Boolean =
      isMapDrawingComplete(kind, distinctMapDrawingVertexCount(vertices), isRingClosed)
  }

  @Test
  fun unfinishedMapDrawing_isTheActiveDrawingTheHostDoesNotAcceptAsFinished() {
    val controller = controller()
    fun unfinished(host: CompactMapDrawingHost?) =
      unfinishedMapDrawing(host, controller.formState.fieldStates)

    // An open polygon, however many vertices it has.
    controller.addMapDrawingVertex(polygon, MapDrawingKind.POLYGON, 0.0, 0.0)
    controller.addMapDrawingVertex(polygon, MapDrawingKind.POLYGON, 0.0, 1.0)
    controller.addMapDrawingVertex(polygon, MapDrawingKind.POLYGON, 1.0, 1.0)
    assertEquals(
      UnfinishedMapDrawing(polygon, MapDrawingKind.POLYGON),
      unfinished(BlockingHost(polygon, isRingClosed = false)),
    )
    // Once closed it is finished, so submitting may end the drawing and go ahead.
    assertNull(unfinished(BlockingHost(polygon, isRingClosed = true)))

    // A line with too few vertices, then with enough.
    controller.addMapDrawingVertex(line, MapDrawingKind.LINE, 0.0, 0.0)
    assertEquals(UnfinishedMapDrawing(line, MapDrawingKind.LINE), unfinished(BlockingHost(line)))
    controller.addMapDrawingVertex(line, MapDrawingKind.LINE, 0.0, 0.0)
    assertEquals(
      UnfinishedMapDrawing(line, MapDrawingKind.LINE),
      unfinished(BlockingHost(line)),
      "a repeated position is not a second vertex",
    )
    controller.addMapDrawingVertex(line, MapDrawingKind.LINE, 1.0, 1.0)
    assertNull(unfinished(BlockingHost(line)))

    // A point that hasn't been placed yet.
    assertEquals(
      UnfinishedMapDrawing(point, MapDrawingKind.POINT),
      unfinished(BlockingHost(point)),
    )
  }

  @Test
  fun unfinishedMapDrawing_isNullWhenNothingHoldsBackSubmitting() {
    val controller = controller()
    controller.addMapDrawingVertex(polygon, MapDrawingKind.POLYGON, 0.0, 0.0)
    val fieldStates = controller.formState.fieldStates

    // No map drawing host, or nothing being drawn.
    assertNull(unfinishedMapDrawing(null, fieldStates))
    assertNull(unfinishedMapDrawing(BlockingHost(activeDrawingPath = null), fieldStates))
    // A host that doesn't ask to hold back submitting (the default) never blocks.
    assertNull(
      unfinishedMapDrawing(BlockingHost(polygon, blocksSubmitWhileUnfinished = false), fieldStates)
    )
    val defaultHost =
      object : CompactMapDrawingHost {
        override val activeDrawingPath: String = polygon

        override fun startDrawing(path: String, kind: MapDrawingKind) = Unit

        override fun stopDrawing() = Unit
      }
    assertFalse(defaultHost.blocksSubmitWhileUnfinished)
    assertNull(unfinishedMapDrawing(defaultHost, fieldStates))
    // A path that isn't a geometry question of the form.
    assertNull(unfinishedMapDrawing(BlockingHost("/data/missing"), fieldStates))
  }

  @Test
  fun unfinishedMapDrawingMessage_hasOneMessagePerKind() {
    assertEquals(
      Res.string.forms_map_unfinished_point,
      unfinishedMapDrawingMessage(MapDrawingKind.POINT),
    )
    assertEquals(
      Res.string.forms_map_unfinished_line,
      unfinishedMapDrawingMessage(MapDrawingKind.LINE),
    )
    assertEquals(
      Res.string.forms_map_unfinished_polygon,
      unfinishedMapDrawingMessage(MapDrawingKind.POLYGON),
    )
  }

  @Test
  fun minVertices_matchValidGeometrySizes() {
    assertEquals(1, MapDrawingKind.POINT.minVertices)
    assertEquals(2, MapDrawingKind.LINE.minVertices)
    assertEquals(3, MapDrawingKind.POLYGON.minVertices)
  }
}
