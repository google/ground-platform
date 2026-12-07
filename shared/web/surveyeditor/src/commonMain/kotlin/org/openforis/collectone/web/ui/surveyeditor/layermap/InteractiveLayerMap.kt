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
  val cameraState = remember(dataset.key) { MapCameraState(emptyCamera) }
  val drawState = remember(dataset.key) { LayerMapDrawState(startInDrawMode) }

  val currentDataset by rememberUpdatedState(dataset)
  val currentSelected by rememberUpdatedState(selectedRow)
  val currentOnSelect by rememberUpdatedState(onSelectRow)
  val currentEditable by rememberUpdatedState(geometryEditable)
  val currentOnDrawStateChange by rememberUpdatedState(onDrawStateChange)

  val interaction =
    remember(editor, cameraState, drawState) {
      LayerMapInteraction(
        editor = editor,
        cameraState = cameraState,
        drawState = drawState,
        dataset = { currentDataset },
        selectedRow = { currentSelected },
        editable = { currentEditable },
        onSelect = { currentOnSelect(it) },
      )
    }

  LayerMapDrawModeEffects(
    isEmpty = dataset.rows.isEmpty(),
    startInDrawMode = startInDrawMode,
    drawRequestToken = drawRequestToken,
    drawState = drawState,
    onClearSelection = { currentOnSelect(null) },
    onDrawStateChange = { isDrawing, count -> currentOnDrawStateChange?.invoke(isDrawing, count) },
  )
  LayerMapCameraEffects(
    dataset = dataset,
    selectedRow = selectedRow,
    cameraState = cameraState,
    emptyCamera = emptyCamera,
    backdropPolygons = backdropPolygons,
  )

  InteractiveLayerMapCardContent(
    dataset = dataset,
    selectedRow = selectedRow,
    geometryEditable = geometryEditable,
    featureNoun = featureNoun,
    showLabels = showLabels,
    emptyCamera = emptyCamera,
    showAddButtonInHeader = showAddButtonInHeader,
    backdropPolygons = backdropPolygons,
    isExamplePreview = isExamplePreview,
    cameraState = cameraState,
    drawState = drawState,
    interaction = interaction,
    onClearSelection = { currentOnSelect(null) },
    modifier = modifier,
  )
}

@Composable
private fun InteractiveLayerMapCardContent(
  dataset: EntityDataset,
  selectedRow: String?,
  geometryEditable: Boolean,
  featureNoun: MapFeatureNoun?,
  showLabels: Boolean,
  emptyCamera: CameraPosition,
  showAddButtonInHeader: Boolean,
  backdropPolygons: List<List<LatLng>>,
  isExamplePreview: Boolean,
  cameraState: MapCameraState,
  drawState: LayerMapDrawState,
  interaction: LayerMapInteraction,
  onClearSelection: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val scope = rememberCoroutineScope()
  var basemap by remember { mutableStateOf(EditorBasemap.TERRAIN) }
  var hover by remember { mutableStateOf<ScreenPoint?>(null) }
  val currentDataset by rememberUpdatedState(dataset)
  val currentSelected by rememberUpdatedState(selectedRow)
  val layerColor = parseHexColor(dataset.style.colorHex)?.let { Color(it) } ?: colors.primary
  val content =
    rememberLayerMapContent(
      dataset = dataset,
      selectedRow = selectedRow,
      layerColor = layerColor,
      basemap = basemap,
      backdropPolygons = backdropPolygons,
      isExamplePreview = isExamplePreview,
    )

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
        tool = drawState.tool,
        draftSize = drawState.draft.size,
        onStartDrawing = {
          drawState.startDrawing()
          onClearSelection()
        },
        onUndo = drawState::undoVertex,
        onFinish = { interaction.finishDraft(drawState.draft) },
        onCancel = drawState::cancelDrawing,
      )
      LayerMapViewport(
        content = content,
        cameraState = cameraState,
        dataset = dataset,
        selectedRow = selectedRow,
        geometryEditable = geometryEditable,
        showLabels = showLabels,
        layerColor = layerColor,
        basemap = basemap,
        onBasemap = { basemap = it },
        tool = drawState.tool,
        draft = drawState.draft,
        hover = hover,
        onHoverChange = { hover = it },
        isExamplePreview = isExamplePreview,
        interaction = interaction,
        onZoomIn = {
          scope.launch {
            val focus =
              zoomInFocusPoint(currentDataset, currentSelected, cameraState.position.center)
            cameraState.zoomBy(1.0, focus)
          }
        },
        onZoomOut = { scope.launch { cameraState.zoomBy(-1.0) } },
        onFit = {
          scope.launch {
            cameraState.fitLayerFeatures(currentDataset, backdropPolygons, emptyCamera)
          }
        },
      )
    }
  }
}

private class LayerMapDrawState(startInDrawMode: Boolean) {
  var tool by mutableStateOf(if (startInDrawMode) MapTool.DRAW else MapTool.SELECT)
  var draft by mutableStateOf(emptyList<LatLng>())

  fun startDrawing() {
    tool = MapTool.DRAW
    draft = emptyList()
  }

  fun cancelDrawing() {
    tool = MapTool.SELECT
    draft = emptyList()
  }

  fun undoVertex() {
    draft = draft.dropLast(1)
  }
}

@Composable
private fun LayerMapDrawModeEffects(
  isEmpty: Boolean,
  startInDrawMode: Boolean,
  drawRequestToken: Int,
  drawState: LayerMapDrawState,
  onClearSelection: () -> Unit,
  onDrawStateChange: (Boolean, Int) -> Unit,
) {
  LaunchedEffect(drawRequestToken) {
    if (drawRequestToken > 0) {
      drawState.startDrawing()
      onClearSelection()
    }
  }
  LaunchedEffect(startInDrawMode, isEmpty) {
    if (startInDrawMode && isEmpty && drawState.tool != MapTool.DRAW) {
      drawState.startDrawing()
      onClearSelection()
    }
  }
  LaunchedEffect(drawState.tool, drawState.draft.size) {
    onDrawStateChange(drawState.tool == MapTool.DRAW, drawState.draft.size)
  }
}

@Composable
private fun LayerMapCameraEffects(
  dataset: EntityDataset,
  selectedRow: String?,
  cameraState: MapCameraState,
  emptyCamera: CameraPosition,
  backdropPolygons: List<List<LatLng>>,
) {
  var fitted by remember(dataset.key) { mutableStateOf(false) }
  val viewport = cameraState.viewportSize
  val viewportReady = viewport.width > 4.dp && viewport.height > 4.dp
  val hasRows = dataset.rows.isNotEmpty()
  val lastRun = dataset.generator?.lastRun

  LaunchedEffect(dataset.key, viewportReady, hasRows, lastRun, backdropPolygons) {
    val shouldRefit = !fitted || (dataset.isGenerated && hasRows)
    if (viewportReady && shouldRefit) {
      cameraState.fitLayerFeatures(dataset, backdropPolygons, emptyCamera, durationMs = 0)
      fitted = true
    }
  }

  // Bring a feature selected from the table into view, zooming out only if it doesn't fit.
  LaunchedEffect(selectedRow) {
    if (!fitted) return@LaunchedEffect
    val row = dataset.rows.firstOrNull { it.key == selectedRow } ?: return@LaunchedEffect
    if (row.geometry.isEmpty()) return@LaunchedEffect
    if (!isGeometryOnScreen(cameraState, row.geometry)) {
      cameraState.fitBounds(
        LngLatBounds.of(row.geometry),
        padding = MapInsets(80.dp, 80.dp, 80.dp, 80.dp),
        maxZoom = cameraState.position.zoom,
      )
    }
  }
}

private fun isGeometryOnScreen(cameraState: MapCameraState, geometry: List<LatLng>): Boolean {
  val w = cameraState.viewportSize.width.value.toDouble()
  val h = cameraState.viewportSize.height.value.toDouble()
  return geometry.all {
    cameraState.project(it).toScreenPoint().let { s -> s.x in 0.0..w && s.y in 0.0..h }
  }
}

@Composable
private fun rememberLayerMapContent(
  dataset: EntityDataset,
  selectedRow: String?,
  layerColor: Color,
  basemap: EditorBasemap,
  backdropPolygons: List<List<LatLng>>,
  isExamplePreview: Boolean,
): org.openforis.collectone.map.MapContent {
  val colors = MaterialTheme.colorScheme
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
  val samplePoints =
    remember(dataset.rows, selectedRow) { visiblePlotSamples(dataset, selectedRow) }
  val sampleSizeM = dataset.generator?.let(::samplePointSizeM) ?: DEFAULT_SAMPLE_SIZE_M
  return remember(withBackdrop, samplePoints, layerColor, sampleSizeM) {
    withSamplePointsOverlay(withBackdrop, samplePoints, layerColor, sampleSizeM)
  }
}

@Composable
private fun LayerMapViewport(
  content: org.openforis.collectone.map.MapContent,
  cameraState: MapCameraState,
  dataset: EntityDataset,
  selectedRow: String?,
  geometryEditable: Boolean,
  showLabels: Boolean,
  layerColor: Color,
  basemap: EditorBasemap,
  onBasemap: (EditorBasemap) -> Unit,
  tool: MapTool,
  draft: List<LatLng>,
  hover: ScreenPoint?,
  onHoverChange: (ScreenPoint?) -> Unit,
  isExamplePreview: Boolean,
  interaction: LayerMapInteraction,
  onZoomIn: () -> Unit,
  onZoomOut: () -> Unit,
  onFit: () -> Unit,
) {
  val density = LocalDensity.current.density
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
                  onHoverChange(
                    event.changes.firstOrNull()?.position?.let {
                      ScreenPoint(it.x / density.toDouble(), it.y / density.toDouble())
                    }
                  )
                PointerEventType.Exit -> onHoverChange(null)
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
          is MapEvent.FeatureTapped -> interaction.handleTap(interaction.project(event.at))
          is MapEvent.BackgroundTapped -> interaction.handleTap(interaction.project(event.at))
          else -> Unit
        }
      },
      modifier = Modifier.fillMaxSize(),
      // Quick clicks place vertices while drawing, so they mustn't zoom.
      doubleTapZoomEnabled = tool != MapTool.DRAW,
      dragHandler = MapDragHandler { interaction.pickDrag(it.toScreenPoint()) },
    )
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
      onBasemap = onBasemap,
      hoverLatLng = hover?.let(interaction::unproject),
      hint =
        stringResource(
          when {
            isExamplePreview -> Res.string.surveyeditor_map_hint_example
            geometryEditable -> hintFor(tool, dataset.geometryType, selectedRow != null, draft.size)
            else -> Res.string.surveyeditor_map_hint_locked
          }
        ),
      onZoomIn = onZoomIn,
      onZoomOut = onZoomOut,
      onFit = onFit,
    )
  }
}

/** Handles tap, draft drawing, vertex dragging, midpoint insertion, and feature translation. */
private class LayerMapInteraction(
  private val editor: MapFeatureEditor,
  private val cameraState: MapCameraState,
  private val drawState: LayerMapDrawState,
  private val dataset: () -> EntityDataset,
  private val selectedRow: () -> String?,
  private val editable: () -> Boolean,
  private val onSelect: (String?) -> Unit,
) {
  fun project(p: LatLng): ScreenPoint = cameraState.project(p).toScreenPoint()

  fun unproject(p: ScreenPoint): LatLng =
    cameraState.unproject(DpOffset(p.x.toFloat().dp, p.y.toFloat().dp))

  fun finishDraft(points: List<LatLng>) {
    val ds = dataset()
    if (points.size < ds.geometryType.minVertices) return
    onSelect(editor.addRow(ds.key, geometry = points))
    drawState.cancelDrawing()
  }

  fun handleTap(p: ScreenPoint) {
    val ds = dataset()
    when (drawState.tool) {
      MapTool.DRAW -> handleDrawTap(ds.geometryType, p)
      MapTool.SELECT -> {
        if (tryInsertMidpointOnSelected(ds, p)) return
        onSelect(hitTestFeature(ds, ::project, p))
      }
    }
  }

  private fun handleDrawTap(kind: GeometryType, p: ScreenPoint) {
    val currentDraft = drawState.draft
    val canFinish = currentDraft.size >= kind.minVertices
    when {
      kind == GeometryType.POINT -> finishDraft(listOf(unproject(p)))
      canFinish && project(currentDraft.last()).isNear(p, VERTEX_HIT_PX) ->
        finishDraft(currentDraft)
      canFinish &&
        kind == GeometryType.POLYGON &&
        project(currentDraft.first()).isNear(p, VERTEX_HIT_PX) -> finishDraft(currentDraft)
      else -> drawState.draft = currentDraft + unproject(p)
    }
  }

  /** Claims drags on the selected feature's handles or body; anything else pans the map. */
  fun pickDrag(p: ScreenPoint): MapDrag? {
    val ds = dataset()
    val sel =
      selectedRow()?.takeIf { editable() && drawState.tool == MapTool.SELECT } ?: return null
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

  private fun insertMidpointIfHit(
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

  private fun tryInsertMidpointOnSelected(ds: EntityDataset, p: ScreenPoint): Boolean {
    val sel = selectedRow()?.takeIf { editable() } ?: return false
    val row =
      ds.rows.firstOrNull { it.key == sel }?.takeIf { it.geometry.isNotEmpty() } ?: return false
    val pts = row.geometry.map(::project)
    return pts.none { it.isNear(p, VERTEX_HIT_PX) } &&
      insertMidpointIfHit(ds, sel, row.geometry, pts, p) != null
  }

  private fun vertexDrag(
    rowKey: String,
    index: Int,
    initialGeometry: List<LatLng>? = null,
  ): MapDrag =
    object : MapDrag {
      private var latestGeometry: List<LatLng>? = initialGeometry

      override fun onDrag(position: DpOffset) {
        val ds = dataset()
        val baseGeometry =
          latestGeometry ?: ds.rows.firstOrNull { it.key == rowKey }?.geometry ?: return
        if (index !in baseGeometry.indices) return
        val moved = baseGeometry.toMutableList()
        moved[index] = unproject(position.toScreenPoint())
        latestGeometry = moved
        editor.updateGeometry(ds.key, rowKey, moved)
      }
    }

  private fun featureDrag(rowKey: String, start: LatLng, original: List<LatLng>): MapDrag =
    object : MapDrag {
      override fun onDrag(position: DpOffset) {
        val now = unproject(position.toScreenPoint())
        val dLat = now.latitude - start.latitude
        val dLng = now.longitude - start.longitude
        editor.updateGeometry(
          dataset().key,
          rowKey,
          original.map { LatLng.coerced(it.latitude + dLat, it.longitude + dLng) },
        )
      }
    }
}

private suspend fun MapCameraState.fitLayerFeatures(
  dataset: EntityDataset,
  backdropPolygons: List<List<LatLng>>,
  emptyCamera: CameraPosition,
  durationMs: Int = MapCameraState.DEFAULT_ANIMATION_MS,
) {
  val rowPoints = dataset.rows.flatMap { it.geometry }
  val points = rowPoints.ifEmpty { backdropPolygons.flatten() }
  when {
    points.isEmpty() -> animateTo(emptyCamera, durationMs)
    points.distinct().size == 1 -> animateTo(CameraPosition(points.first(), 16.0), durationMs)
    else ->
      fitBounds(
        LngLatBounds.of(points),
        padding = MapInsets(64.dp, 64.dp, 64.dp, 64.dp),
        maxZoom = 18.0,
        durationMs = durationMs,
      )
  }
}

private fun zoomInFocusPoint(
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
