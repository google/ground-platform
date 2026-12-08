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

import kotlin.math.PI
import kotlin.math.cos
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.web.ui.surveyeditor.MapFeatureEditor

internal const val VERTEX_HIT_PX = 12.0

internal const val MIDPOINT_HIT_PX = 10.0

internal enum class MapTool {
  SELECT,
  DRAW,
}

/** A noun the map toolbar uses for new features instead of the geometry type. */
enum class MapFeatureNoun {
  /** A part of a multi-part survey area. */
  PART
}

/** Semantic hint shown in the map overlay for the current tool, selection, and editability. */
internal enum class LayerMapHint {
  EXAMPLE_PREVIEW,
  LOCKED,
  PLACE_POINT,
  START_LINE,
  CONTINUE_LINE,
  START_POLYGON,
  CONTINUE_POLYGON,
  MOVE_POINT,
  RESHAPE,
  SELECT,
}

/** Projects between geographic coordinates and screen-space dp coordinates. */
internal interface MapProjection {
  fun project(latLng: LatLng): ScreenPoint

  fun unproject(point: ScreenPoint): LatLng
}

/** Active drag gesture claimed by [LayerMapStateMachine.pickDrag]. */
internal fun interface LayerMapDragSession {
  fun onDrag(position: ScreenPoint)
}

/** Immutable interaction state of an interactive layer map. */
internal data class LayerMapInteractionState(
  val tool: MapTool = MapTool.SELECT,
  val draft: List<LatLng> = emptyList(),
  val basemap: EditorBasemap = EditorBasemap.TERRAIN,
  val hover: ScreenPoint? = null,
) {
  val isDrawing: Boolean
    get() = tool == MapTool.DRAW

  val draftVertexCount: Int
    get() = draft.size

  /** Derives the semantic hint for this interaction state and layer context. */
  fun deriveHint(
    geometryType: GeometryType,
    hasSelection: Boolean,
    geometryEditable: Boolean,
    isExamplePreview: Boolean = false,
  ): LayerMapHint =
    when {
      isExamplePreview -> LayerMapHint.EXAMPLE_PREVIEW
      !geometryEditable -> LayerMapHint.LOCKED
      tool == MapTool.DRAW && geometryType == GeometryType.POINT -> LayerMapHint.PLACE_POINT
      tool == MapTool.DRAW && geometryType == GeometryType.LINE_STRING ->
        if (draft.isEmpty()) LayerMapHint.START_LINE else LayerMapHint.CONTINUE_LINE
      tool == MapTool.DRAW ->
        if (draft.isEmpty()) LayerMapHint.START_POLYGON else LayerMapHint.CONTINUE_POLYGON
      hasSelection && geometryType == GeometryType.POINT -> LayerMapHint.MOVE_POINT
      hasSelection -> LayerMapHint.RESHAPE
      else -> LayerMapHint.SELECT
    }
}

/**
 * Plain, Compose-free state machine driving interactive layer map editing: drawing mode, vertex
 * append/undo/close/cancel, feature selection, vertex dragging, midpoint insertion, feature
 * translation, hover tracking, and basemap selection.
 */
internal class LayerMapStateMachine(
  private val editor: MapFeatureEditor,
  private val projection: MapProjection,
  private val dataset: () -> EntityDataset,
  private val selectedRow: () -> String?,
  private val editable: () -> Boolean,
  private val onSelect: (String?) -> Unit,
  startInDrawMode: Boolean = false,
  initialBasemap: EditorBasemap = EditorBasemap.TERRAIN,
) {
  private val _state =
    MutableStateFlow(
      LayerMapInteractionState(
        tool = if (startInDrawMode && editable()) MapTool.DRAW else MapTool.SELECT,
        basemap = initialBasemap,
      )
    )

  val state: StateFlow<LayerMapInteractionState> = _state.asStateFlow()

  fun startDrawing() {
    if (!editable()) return
    _state.update { it.copy(tool = MapTool.DRAW, draft = emptyList()) }
    onSelect(null)
  }

  fun cancelDrawing() {
    _state.update { it.copy(tool = MapTool.SELECT, draft = emptyList()) }
  }

  fun clearDraft() {
    if (_state.value.draft.isEmpty()) return
    _state.update { it.copy(draft = emptyList()) }
  }

  fun undoVertex() {
    if (_state.value.draft.isEmpty()) return
    _state.update { it.copy(draft = it.draft.dropLast(1)) }
  }

  fun setBasemap(basemap: EditorBasemap) {
    _state.update { it.copy(basemap = basemap) }
  }

  fun updateHover(point: ScreenPoint?) {
    _state.update { it.copy(hover = point) }
  }

  fun hoverLatLng(): LatLng? = _state.value.hover?.let(projection::unproject)

  /** Exits draw mode if the layer becomes read-only while drawing. */
  fun onEditableChanged(isEditable: Boolean) {
    if (!isEditable && _state.value.isDrawing) {
      cancelDrawing()
    }
  }

  /** Discards in-progress draft vertices when the layer's geometry type changes. */
  fun onGeometryTypeChanged() {
    clearDraft()
  }

  /**
   * Commits [points] as a new feature row when editable and [points] satisfies the layer's minimum
   * vertex count, selects the created row, and exits draw mode. Returns the new row key, or `null`
   * if not committed.
   */
  fun finishDraft(points: List<LatLng> = _state.value.draft): String? {
    if (!editable()) {
      cancelDrawing()
      return null
    }
    val ds = dataset()
    if (points.size < ds.geometryType.minVertices) return null
    val createdKey = editor.addRow(ds.key, geometry = points)
    onSelect(createdKey)
    cancelDrawing()
    return createdKey
  }

  fun handleTapAt(latLng: LatLng) {
    handleTap(projection.project(latLng))
  }

  fun handleTap(point: ScreenPoint) {
    val ds = dataset()
    when (_state.value.tool) {
      MapTool.DRAW -> {
        if (!editable()) {
          cancelDrawing()
          return
        }
        handleDrawTap(ds.geometryType, point)
      }
      MapTool.SELECT -> {
        if (tryInsertMidpointOnSelected(ds, point)) return
        onSelect(hitTestFeature(ds, projection::project, point))
      }
    }
  }

  private fun handleDrawTap(kind: GeometryType, point: ScreenPoint) {
    val currentDraft = _state.value.draft
    val canFinish = currentDraft.size >= kind.minVertices
    when {
      kind == GeometryType.POINT -> finishDraft(listOf(projection.unproject(point)))
      canFinish && projection.project(currentDraft.last()).isNear(point, VERTEX_HIT_PX) ->
        finishDraft(currentDraft)
      canFinish &&
        kind == GeometryType.POLYGON &&
        projection.project(currentDraft.first()).isNear(point, VERTEX_HIT_PX) ->
        finishDraft(currentDraft)
      else -> _state.update { it.copy(draft = currentDraft + projection.unproject(point)) }
    }
  }

  /** Claims drags on the selected feature's handles or body; anything else pans the map. */
  fun pickDrag(point: ScreenPoint): LayerMapDragSession? {
    val ds = dataset()
    val sel =
      selectedRow()?.takeIf { editable() && _state.value.tool == MapTool.SELECT } ?: return null
    val row =
      ds.rows.firstOrNull { it.key == sel }?.takeIf { it.geometry.isNotEmpty() } ?: return null
    val pts = row.geometry.map(projection::project)
    val vertex = pts.indexOfFirst { it.isNear(point, VERTEX_HIT_PX) }
    return if (vertex >= 0) {
      vertexDrag(sel, vertex, row.geometry)
    } else {
      insertMidpointIfHit(ds, sel, row.geometry, pts, point)?.let { (index, inserted) ->
        vertexDrag(sel, index, inserted)
      }
        ?: if (hitTestFeature(ds, projection::project, point) == sel) {
          featureDrag(sel, projection.unproject(point), row.geometry)
        } else {
          null
        }
    }
  }

  private fun insertMidpointIfHit(
    ds: EntityDataset,
    rowKey: String,
    geometry: List<LatLng>,
    pts: List<ScreenPoint>,
    point: ScreenPoint,
  ): Pair<Int, List<LatLng>>? {
    if (ds.geometryType == GeometryType.POINT) return null
    val mids = midpoints(pts, closed = ds.geometryType == GeometryType.POLYGON)
    val mid = mids.indexOfFirst { it.isNear(point, MIDPOINT_HIT_PX) }
    if (mid < 0) return null
    val inserted = geometry.toMutableList().apply { add(mid + 1, projection.unproject(mids[mid])) }
    editor.updateGeometry(ds.key, rowKey, inserted)
    return (mid + 1) to inserted
  }

  private fun tryInsertMidpointOnSelected(ds: EntityDataset, point: ScreenPoint): Boolean {
    val sel = selectedRow()?.takeIf { editable() } ?: return false
    val row =
      ds.rows.firstOrNull { it.key == sel }?.takeIf { it.geometry.isNotEmpty() } ?: return false
    val pts = row.geometry.map(projection::project)
    return pts.none { it.isNear(point, VERTEX_HIT_PX) } &&
      insertMidpointIfHit(ds, sel, row.geometry, pts, point) != null
  }

  private fun vertexDrag(
    rowKey: String,
    index: Int,
    initialGeometry: List<LatLng>? = null,
  ): LayerMapDragSession {
    var latestGeometry: List<LatLng>? = initialGeometry
    return LayerMapDragSession { position ->
      val ds = dataset()
      val baseGeometry =
        latestGeometry
          ?: ds.rows.firstOrNull { it.key == rowKey }?.geometry
          ?: return@LayerMapDragSession
      if (index !in baseGeometry.indices) return@LayerMapDragSession
      val moved = baseGeometry.toMutableList()
      moved[index] = projection.unproject(position)
      latestGeometry = moved
      editor.updateGeometry(ds.key, rowKey, moved)
    }
  }

  private fun featureDrag(
    rowKey: String,
    start: LatLng,
    original: List<LatLng>,
  ): LayerMapDragSession = LayerMapDragSession { position ->
    val now = projection.unproject(position)
    val dLat = now.latitude - start.latitude
    val dLng = now.longitude - start.longitude
    editor.updateGeometry(
      dataset().key,
      rowKey,
      original.map { LatLng.coerced(it.latitude + dLat, it.longitude + dLng) },
    )
  }
}

internal fun zoomInFocusPoint(
  dataset: EntityDataset,
  selectedRow: String?,
  cameraCenter: LatLng,
): LatLng? {
  val selectedCenter = selectedRow?.let { sel ->
    dataset.rows.firstOrNull { it.key == sel }?.geometry?.centroidOrNull()
  }
  return when {
    selectedCenter != null -> selectedCenter
    dataset.isGenerated && dataset.rows.isNotEmpty() ->
      dataset.rows
        .mapNotNull { it.geometry.centroidOrNull() }
        .minByOrNull { c ->
          val dLat = c.latitude - cameraCenter.latitude
          val dLng =
            (c.longitude - cameraCenter.longitude) * cos(cameraCenter.latitude * PI / 180.0)
          dLat * dLat + dLng * dLng
        }
    else -> null
  }
}

private fun ScreenPoint.isNear(other: ScreenPoint, tolerance: Double): Boolean {
  val dx = x - other.x
  val dy = y - other.y
  return dx * dx + dy * dy <= tolerance * tolerance
}
