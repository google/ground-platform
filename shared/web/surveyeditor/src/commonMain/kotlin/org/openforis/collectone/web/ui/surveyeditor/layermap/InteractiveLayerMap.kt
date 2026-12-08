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
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import org.openforis.collectone.map.MapContent
import org.openforis.collectone.map.MapDrag
import org.openforis.collectone.map.MapDragHandler
import org.openforis.collectone.map.MapEvent
import org.openforis.collectone.map.MapInsets
import org.openforis.collectone.web.ui.surveyeditor.MapFeatureEditor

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
  var persistedBasemap by remember { mutableStateOf(EditorBasemap.TERRAIN) }

  val currentDataset by rememberUpdatedState(dataset)
  val currentSelected by rememberUpdatedState(selectedRow)
  val currentOnSelect by rememberUpdatedState(onSelectRow)
  val currentEditable by rememberUpdatedState(geometryEditable)
  val currentOnDrawStateChange by rememberUpdatedState(onDrawStateChange)

  val stateMachine =
    remember(dataset.key, editor, cameraState) {
      LayerMapStateMachine(
        editor = editor,
        projection = MapCameraProjection(cameraState),
        dataset = { currentDataset },
        selectedRow = { currentSelected },
        editable = { currentEditable },
        onSelect = { currentOnSelect(it) },
        startInDrawMode = startInDrawMode,
        initialBasemap = persistedBasemap,
      )
    }

  val interactionState by stateMachine.state.collectAsState()

  LayerMapDrawModeEffects(
    isEmpty = dataset.rows.isEmpty(),
    geometryType = dataset.geometryType,
    geometryEditable = geometryEditable,
    startInDrawMode = startInDrawMode,
    drawRequestToken = drawRequestToken,
    stateMachine = stateMachine,
    interactionState = interactionState,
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
    stateMachine = stateMachine,
    interactionState = interactionState,
    onBasemapChange = { basemap ->
      persistedBasemap = basemap
      stateMachine.setBasemap(basemap)
    },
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
  stateMachine: LayerMapStateMachine,
  interactionState: LayerMapInteractionState,
  onBasemapChange: (EditorBasemap) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val scope = rememberCoroutineScope()
  val currentDataset by rememberUpdatedState(dataset)
  val currentSelected by rememberUpdatedState(selectedRow)
  val layerColor = parseHexColor(dataset.style.colorHex)?.let { Color(it) } ?: colors.primary
  val content =
    rememberLayerMapContent(
      dataset = dataset,
      selectedRow = selectedRow,
      layerColor = layerColor,
      basemap = interactionState.basemap,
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
        tool = interactionState.tool,
        draftSize = interactionState.draftVertexCount,
        onStartDrawing = stateMachine::startDrawing,
        onUndo = stateMachine::undoVertex,
        onFinish = { stateMachine.finishDraft() },
        onCancel = stateMachine::cancelDrawing,
      )
      LayerMapViewport(
        content = content,
        cameraState = cameraState,
        dataset = dataset,
        selectedRow = selectedRow,
        geometryEditable = geometryEditable,
        showLabels = showLabels,
        layerColor = layerColor,
        interactionState = interactionState,
        onBasemap = onBasemapChange,
        isExamplePreview = isExamplePreview,
        stateMachine = stateMachine,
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

@Composable
private fun LayerMapDrawModeEffects(
  isEmpty: Boolean,
  geometryType: GeometryType,
  geometryEditable: Boolean,
  startInDrawMode: Boolean,
  drawRequestToken: Int,
  stateMachine: LayerMapStateMachine,
  interactionState: LayerMapInteractionState,
  onDrawStateChange: (Boolean, Int) -> Unit,
) {
  LaunchedEffect(drawRequestToken) {
    if (drawRequestToken > 0) {
      stateMachine.startDrawing()
    }
  }
  LaunchedEffect(startInDrawMode, isEmpty) {
    if (startInDrawMode && isEmpty && !interactionState.isDrawing) {
      stateMachine.startDrawing()
    }
  }
  LaunchedEffect(geometryEditable) { stateMachine.onEditableChanged(geometryEditable) }
  LaunchedEffect(geometryType) { stateMachine.onGeometryTypeChanged() }
  LaunchedEffect(interactionState.isDrawing, interactionState.draftVertexCount) {
    onDrawStateChange(interactionState.isDrawing, interactionState.draftVertexCount)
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
): MapContent {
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
  content: MapContent,
  cameraState: MapCameraState,
  dataset: EntityDataset,
  selectedRow: String?,
  geometryEditable: Boolean,
  showLabels: Boolean,
  layerColor: Color,
  interactionState: LayerMapInteractionState,
  onBasemap: (EditorBasemap) -> Unit,
  isExamplePreview: Boolean,
  stateMachine: LayerMapStateMachine,
  onZoomIn: () -> Unit,
  onZoomOut: () -> Unit,
  onFit: () -> Unit,
) {
  val density = LocalDensity.current.density
  val hint =
    interactionState.deriveHint(
      geometryType = dataset.geometryType,
      hasSelection = selectedRow != null,
      geometryEditable = geometryEditable,
      isExamplePreview = isExamplePreview,
    )
  Box(
    modifier =
      Modifier.fillMaxSize()
        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
        .clip(MaterialTheme.shapes.medium)
        // Observed here rather than on the map so hover never interferes with map gestures.
        .pointerInput(density, stateMachine) {
          awaitPointerEventScope {
            while (true) {
              val event = awaitPointerEvent()
              when (event.type) {
                PointerEventType.Move ->
                  stateMachine.updateHover(
                    event.changes.firstOrNull()?.position?.let {
                      ScreenPoint(it.x / density.toDouble(), it.y / density.toDouble())
                    }
                  )
                PointerEventType.Exit -> stateMachine.updateHover(null)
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
          is MapEvent.FeatureTapped -> stateMachine.handleTapAt(event.at)
          is MapEvent.BackgroundTapped -> stateMachine.handleTapAt(event.at)
          else -> Unit
        }
      },
      modifier = Modifier.fillMaxSize(),
      // Quick clicks place vertices while drawing, so they mustn't zoom.
      doubleTapZoomEnabled = !interactionState.isDrawing,
      dragHandler =
        MapDragHandler { start ->
          stateMachine.pickDrag(start.toScreenPoint())?.let { session ->
            object : MapDrag {
              override fun onDrag(position: DpOffset) {
                session.onDrag(position.toScreenPoint())
              }
            }
          }
        },
    )
    LayerMapEditingChrome(
      cameraState = cameraState,
      dataset = dataset,
      selectedRow = selectedRow,
      geometryEditable = geometryEditable,
      showLabels = showLabels,
      layerColor = layerColor,
      tool = interactionState.tool,
      draft = interactionState.draft,
      hover = interactionState.hover,
      isExamplePreview = isExamplePreview,
    )
    MapOverlays(
      camera = cameraState.position,
      basemap = interactionState.basemap,
      onBasemap = onBasemap,
      hoverLatLng = stateMachine.hoverLatLng(),
      hint = stringResource(hint.toStringResource()),
      onZoomIn = onZoomIn,
      onZoomOut = onZoomOut,
      onFit = onFit,
    )
  }
}

private class MapCameraProjection(private val cameraState: MapCameraState) : MapProjection {
  override fun project(latLng: LatLng): ScreenPoint = cameraState.project(latLng).toScreenPoint()

  override fun unproject(point: ScreenPoint): LatLng =
    cameraState.unproject(DpOffset(point.x.toFloat().dp, point.y.toFloat().dp))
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
