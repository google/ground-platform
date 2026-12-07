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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.parseHexColor
import org.openforis.collectone.app.ui.map.SurveyBasemaps
import org.openforis.collectone.core.forms.ui.controls.ElevatedCard
import org.openforis.collectone.map.AppMap
import org.openforis.collectone.map.Basemap
import org.openforis.collectone.map.CameraPosition
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.map.LngLatBounds
import org.openforis.collectone.map.MapCameraState
import org.openforis.collectone.map.MapDrag
import org.openforis.collectone.map.MapDragHandler
import org.openforis.collectone.map.MapEvent
import org.openforis.collectone.map.MapInsets
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_map_hint_example
import org.openforis.collectone.web.resources.surveyeditor_map_hint_locked
import org.openforis.collectone.web.ui.formeditor.canvas.moved
import org.openforis.collectone.web.ui.surveyeditor.MapFeatureEditor

private const val VERTEX_HIT_PX = 12.0

private const val MIDPOINT_HIT_PX = 10.0

private const val MIN_ZOOM = 1.0

private const val MAX_ZOOM = 20.0

private const val ZOOM_BUTTON_MS = 250

/**
 * Interactive map for a Map layer: a [AppMap] with a satellite/terrain basemap and the layer's
 * features drawn in the layer style, plus Compose-drawn editing handles on top.
 * - Drag to pan, scroll or pinch to zoom, or use the zoom/fit buttons.
 * - Click a feature to select it (synced with the feature table).
 * - Drag vertices of the selected feature to reshape it, drag its midpoint handles to insert a
 *   vertex, or drag the feature itself to move it.
 * - "Add feature" draws a new point, line or polygon by clicking on the map; clicking the last (or,
 *   for polygons, the first) vertex again finishes it.
 *
 * When [geometryEditable] is false (generated sample plots), features can only be selected: the
 * drawing tool and vertex handles are hidden. The selected feature's sample points (its `samples`
 * property) are drawn on top.
 *
 * @param featureNoun what the toolbar calls a new feature (e.g. [MapFeatureNoun.PART]); defaults to
 *   the geometry type.
 * @param showLabels whether to draw feature labels when zoomed in.
 * @param emptyCamera where the map starts when the layer has no features yet.
 */
@Composable
fun InteractiveLayerMapCard(
  editor: MapFeatureEditor,
  dataset: EntityDataset,
  selectedRow: String?,
  onSelectRow: (String?) -> Unit,
  modifier: Modifier = Modifier,
  geometryEditable: Boolean = !dataset.isGenerated,
  featureNoun: MapFeatureNoun? = null,
  showLabels: Boolean = true,
  emptyCamera: CameraPosition = DEFAULT_EDITOR_CAMERA,
  startInDrawMode: Boolean = false,
  showAddButtonInHeader: Boolean = true,
  drawRequestToken: Int = 0,
  onDrawStateChange: ((isDrawing: Boolean, draftVertexCount: Int) -> Unit)? = null,
  backdropPolygons: List<List<LatLng>> = emptyList(),
  isExamplePreview: Boolean = false,
) {
  val colors = MaterialTheme.colorScheme
  val density = LocalDensity.current.density
  val scope = rememberCoroutineScope()

  val cameraState = remember(dataset.key) { MapCameraState(emptyCamera) }
  var fitted by remember(dataset.key) { mutableStateOf(false) }
  var basemap by remember { mutableStateOf(EditorBasemap.TERRAIN) }
  var tool by
    remember(dataset.key) { mutableStateOf(if (startInDrawMode) MapTool.DRAW else MapTool.SELECT) }
  var draft by remember(dataset.key) { mutableStateOf(emptyList<LatLng>()) }
  var hover by remember { mutableStateOf<ScreenPoint?>(null) }

  // Map callbacks outlive recompositions; always read the latest inputs.
  val currentDataset by rememberUpdatedState(dataset)
  val currentSelected by rememberUpdatedState(selectedRow)
  val currentOnSelect by rememberUpdatedState(onSelectRow)
  val currentEditable by rememberUpdatedState(geometryEditable)
  val currentOnDrawStateChange by rememberUpdatedState(onDrawStateChange)

  LaunchedEffect(drawRequestToken) {
    if (drawRequestToken > 0) {
      tool = MapTool.DRAW
      draft = emptyList()
      currentOnSelect(null)
    }
  }

  LaunchedEffect(startInDrawMode, dataset.rows.isEmpty()) {
    if (startInDrawMode && dataset.rows.isEmpty() && tool != MapTool.DRAW) {
      tool = MapTool.DRAW
      draft = emptyList()
      currentOnSelect(null)
    }
  }

  LaunchedEffect(tool, draft.size) {
    currentOnDrawStateChange?.invoke(tool == MapTool.DRAW, draft.size)
  }

  fun screenOf(p: LatLng): ScreenPoint = cameraState.project(p).toScreenPoint()

  fun project(p: LatLng): ScreenPoint = screenOf(p)

  fun unproject(p: ScreenPoint): LatLng =
    cameraState.unproject(DpOffset(p.x.toFloat().dp, p.y.toFloat().dp))

  suspend fun fitAll(durationMs: Int = MapCameraState.DEFAULT_ANIMATION_MS) {
    val rowPoints = currentDataset.rows.flatMap { it.geometry }.map { it }
    val points = rowPoints.ifEmpty { backdropPolygons.flatten().map { it } }
    when {
      points.isEmpty() -> cameraState.animateTo(emptyCamera, durationMs)
      points.distinct().size == 1 ->
        cameraState.animateTo(CameraPosition(points.first(), 16.0), durationMs)
      else ->
        cameraState.fitBounds(
          LngLatBounds.of(points),
          padding = MapInsets(64.dp, 64.dp, 64.dp, 64.dp),
          maxZoom = 18.0,
          durationMs = durationMs,
        )
    }
  }

  fun finishDraft(points: List<LatLng>) {
    val ds = currentDataset
    if (points.size < ds.geometryType.minVertices) return
    currentOnSelect(editor.addRow(ds.key, geometry = points))
    draft = emptyList()
    tool = MapTool.SELECT
  }

  fun insertMidpointIfHit(
    ds: EntityDataset,
    rowKey: String,
    geometry: List<LatLng>,
    pts: List<ScreenPoint>,
    p: ScreenPoint,
  ): Pair<Int, List<LatLng>>? {
    if (ds.geometryType == GeometryType.POINT) return null
    val mids = midpoints(pts, closed = ds.geometryType == GeometryType.POLYGON)
    val mid = mids.indexOfFirst { it.isNear(p, MIDPOINT_HIT_PX) }
    if (mid < 0) return null
    val inserted = geometry.toMutableList().apply { add(mid + 1, unproject(mids[mid])) }
    editor.updateGeometry(ds.key, rowKey, inserted)
    return (mid + 1) to inserted
  }

  fun tryInsertMidpointOnSelected(ds: EntityDataset, p: ScreenPoint): Boolean {
    val sel = currentSelected?.takeIf { currentEditable } ?: return false
    val row =
      ds.rows.firstOrNull { it.key == sel }?.takeIf { it.geometry.isNotEmpty() } ?: return false
    val pts = row.geometry.map(::project)
    return pts.none { it.isNear(p, VERTEX_HIT_PX) } &&
      insertMidpointIfHit(ds, sel, row.geometry, pts, p) != null
  }

  fun handleTap(p: ScreenPoint) {
    val ds = currentDataset
    val kind = ds.geometryType
    when (tool) {
      MapTool.DRAW -> {
        val canFinish = draft.size >= kind.minVertices
        when {
          kind == GeometryType.POINT -> finishDraft(listOf(unproject(p)))
          canFinish && project(draft.last()).isNear(p, VERTEX_HIT_PX) -> finishDraft(draft)
          canFinish &&
            kind == GeometryType.POLYGON &&
            project(draft.first()).isNear(p, VERTEX_HIT_PX) -> finishDraft(draft)
          else -> draft = draft + unproject(p)
        }
      }
      MapTool.SELECT -> {
        if (tryInsertMidpointOnSelected(ds, p)) return
        currentOnSelect(hitTestFeature(ds, ::project, p))
      }
    }
  }

  fun vertexDrag(
    rowKey: String,
    index: Int,
    initialGeometry: List<LatLng>? = null,
  ): MapDrag =
    object : MapDrag {
      private var latestGeometry: List<LatLng>? = initialGeometry

      override fun onDrag(position: DpOffset) {
        val ds = currentDataset
        val baseGeometry =
          latestGeometry ?: ds.rows.firstOrNull { it.key == rowKey }?.geometry ?: return
        if (index !in baseGeometry.indices) return
        val moved = baseGeometry.toMutableList()
        moved[index] = unproject(position.toScreenPoint())
        latestGeometry = moved
        editor.updateGeometry(ds.key, rowKey, moved)
      }
    }

  fun featureDrag(rowKey: String, start: LatLng, original: List<LatLng>): MapDrag =
    object : MapDrag {
      override fun onDrag(position: DpOffset) {
        val now = unproject(position.toScreenPoint())
        val dLat = now.latitude - start.latitude
        val dLng = now.longitude - start.longitude
        editor.updateGeometry(
          currentDataset.key,
          rowKey,
          original.map { LatLng.coerced(it.latitude + dLat, it.longitude + dLng) },
        )
      }
    }

  /** Claims drags on the selected feature's handles or body; anything else pans the map. */
  fun pickDrag(p: ScreenPoint): MapDrag? {
    val ds = currentDataset
    val sel = currentSelected?.takeIf { currentEditable && tool == MapTool.SELECT } ?: return null
    val row =
      ds.rows.firstOrNull { it.key == sel }?.takeIf { it.geometry.isNotEmpty() } ?: return null
    val pts = row.geometry.map(::project)
    val vertex = pts.indexOfFirst { it.isNear(p, VERTEX_HIT_PX) }
    return if (vertex >= 0) {
      vertexDrag(sel, vertex, row.geometry)
    } else {
      insertMidpointIfHit(ds, sel, row.geometry, pts, p)?.let { (index, inserted) ->
        vertexDrag(sel, index, inserted)
      }
        ?: if (hitTestFeature(ds, ::project, p) == sel) {
          featureDrag(sel, unproject(p), row.geometry)
        } else {
          null
        }
    }
  }

  // Fit to the layer's features once the viewport size is known (and when switching layers or
  // regenerating sample plots).
  val viewport = cameraState.viewportSize
  val viewportReady = viewport.width > 4.dp && viewport.height > 4.dp
  val hasRows = dataset.rows.isNotEmpty()
  val lastRun = dataset.generator?.lastRun
  LaunchedEffect(dataset.key, viewportReady, hasRows, lastRun, backdropPolygons) {
    val shouldRefit = !fitted || (dataset.isGenerated && hasRows)
    if (viewportReady && shouldRefit) {
      fitAll(durationMs = 0)
      fitted = true
    }
  }

  // Bring a feature selected from the table into view, zooming out only if it doesn't fit.
  LaunchedEffect(selectedRow) {
    if (!fitted) return@LaunchedEffect
    val row = dataset.rows.firstOrNull { it.key == selectedRow } ?: return@LaunchedEffect
    if (row.geometry.isEmpty()) return@LaunchedEffect
    val w = cameraState.viewportSize.width.value.toDouble()
    val h = cameraState.viewportSize.height.value.toDouble()
    val onScreen = row.geometry.all { project(it).let { s -> s.x in 0.0..w && s.y in 0.0..h } }
    if (!onScreen) {
      cameraState.fitBounds(
        LngLatBounds.of(row.geometry.map { it }),
        padding = MapInsets(80.dp, 80.dp, 80.dp, 80.dp),
        maxZoom = cameraState.position.zoom,
      )
    }
  }

  val layerColor = parseHexColor(dataset.style.colorHex)?.let { Color(it) } ?: colors.primary
  val mapBasemap =
    when (basemap) {
      EditorBasemap.SATELLITE -> SurveyBasemaps.Satellite
      EditorBasemap.TERRAIN -> SurveyBasemaps.Streets
      EditorBasemap.NONE -> Basemap.None(colors.surfaceContainerHigh)
    }
  val baseContent =
    remember(dataset, selectedRow, layerColor, mapBasemap, isExamplePreview) {
      layerEditorContent(
        dataset = dataset,
        selectedRow = selectedRow,
        layerColor = layerColor,
        basemap = mapBasemap,
        isExamplePreview = isExamplePreview,
      )
    }
  val withBackdrop =
    remember(baseContent, backdropPolygons, colors.primary) {
      withBackdropPolygons(baseContent, backdropPolygons, colors.primary)
    }
  // Sample points of generated plots (and any selected plot) go in an overlay source so sub-plot
  // layouts are visible immediately on the preview map.
  val samplePoints =
    remember(dataset.rows, selectedRow) { visiblePlotSamples(dataset, selectedRow) }
  val sampleSizeM = dataset.generator?.let(::samplePointSizeM) ?: DEFAULT_SAMPLE_SIZE_M
  val content =
    remember(withBackdrop, samplePoints, layerColor, sampleSizeM) {
      withSamplePointsOverlay(withBackdrop, samplePoints, layerColor, sampleSizeM)
    }

  ElevatedCard(
    modifier = modifier,
    colors = CardDefaults.elevatedCardColors(containerColor = colors.surface),
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      MapToolbar(
        dataset = dataset,
        editable = geometryEditable,
        isExamplePreview = isExamplePreview,
        featureNoun = featureNoun,
        showAddButtonInHeader = showAddButtonInHeader,
        tool = tool,
        draftSize = draft.size,
        onStartDrawing = {
          tool = MapTool.DRAW
          draft = emptyList()
          currentOnSelect(null)
        },
        onUndo = { draft = draft.dropLast(1) },
        onFinish = { finishDraft(draft) },
        onCancel = {
          tool = MapTool.SELECT
          draft = emptyList()
        },
      )
      Box(
        modifier =
          Modifier.fillMaxSize()
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
            .clip(MaterialTheme.shapes.medium)
            // Observed here rather than on the map so hover never interferes with map gestures.
            .pointerInput(density) {
              awaitPointerEventScope {
                while (true) {
                  val event = awaitPointerEvent()
                  when (event.type) {
                    PointerEventType.Move ->
                      hover =
                        event.changes.firstOrNull()?.position?.let {
                          ScreenPoint(it.x / density.toDouble(), it.y / density.toDouble())
                        }
                    PointerEventType.Exit -> hover = null
                    else -> Unit
                  }
                }
              }
            }
      ) {
        AppMap(
          content = content,
          cameraState = cameraState,
          onEvent = { event ->
            when (event) {
              is MapEvent.FeatureTapped -> handleTap(screenOf(event.at))
              is MapEvent.BackgroundTapped -> handleTap(screenOf(event.at))
              else -> Unit
            }
          },
          modifier = Modifier.fillMaxSize(),
          // Quick clicks place vertices while drawing, so they mustn't zoom.
          doubleTapZoomEnabled = tool != MapTool.DRAW,
          dragHandler = MapDragHandler { pickDrag(it.toScreenPoint()) },
        )

        // Editing chrome. Draw-only (no pointer input), so gestures reach the map below.
        LayerMapEditingChrome(
          cameraState = cameraState,
          dataset = dataset,
          selectedRow = selectedRow,
          geometryEditable = geometryEditable,
          showLabels = showLabels,
          layerColor = layerColor,
          tool = tool,
          draft = draft,
          hover = hover,
          isExamplePreview = isExamplePreview,
        )

        MapOverlays(
          camera = cameraState.position,
          basemap = basemap,
          onBasemap = { basemap = it },
          hoverLatLng = hover?.let(::unproject),
          hint =
            stringResource(
              when {
                isExamplePreview -> Res.string.surveyeditor_map_hint_example
                geometryEditable ->
                  hintFor(tool, dataset.geometryType, selectedRow != null, draft.size)
                else -> Res.string.surveyeditor_map_hint_locked
              }
            ),
          onZoomIn = {
            scope.launch {
              val ds = currentDataset
              val selectedCenter = currentSelected?.let { sel ->
                ds.rows.firstOrNull { it.key == sel }?.geometry?.centroidOrNull()
              }
              val focus =
                when {
                  selectedCenter != null -> selectedCenter
                  ds.isGenerated && ds.rows.isNotEmpty() -> {
                    val cam = cameraState.position.center
                    ds.rows
                      .mapNotNull { it.geometry.centroidOrNull() }
                      .minByOrNull { c ->
                        val dLat = c.latitude - cam.latitude
                        val dLng = (c.longitude - cam.longitude) * cos(cam.latitude * PI / 180.0)
                        dLat * dLat + dLng * dLng
                      }
                  }
                  else -> null
                }
              cameraState.zoomBy(1.0, focus)
            }
          },
          onZoomOut = { scope.launch { cameraState.zoomBy(-1.0) } },
          onFit = { scope.launch { fitAll() } },
        )
      }
    }
  }
}

private suspend fun MapCameraState.zoomBy(delta: Double, focus: LatLng? = null) {
  animateTo(
    position.copy(
      center = focus ?: position.center,
      zoom = (position.zoom + delta).coerceIn(MIN_ZOOM, MAX_ZOOM),
    ),
    ZOOM_BUTTON_MS,
  )
}

internal fun DpOffset.toScreenPoint() = ScreenPoint(x.value.toDouble(), y.value.toDouble())

private fun ScreenPoint.isNear(o: ScreenPoint, tolerance: Double): Boolean {
  val dx = x - o.x
  val dy = y - o.y
  return dx * dx + dy * dy <= tolerance * tolerance
}
