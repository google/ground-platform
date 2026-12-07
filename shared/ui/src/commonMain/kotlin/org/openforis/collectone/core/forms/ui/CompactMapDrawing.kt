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
package org.openforis.collectone.core.forms.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import openforis.collectone.v1.forms.DataType
import openforis.collectone.v1.forms.GeoPoint
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.model.ComponentState
import org.openforis.collectone.core.forms.model.FieldState
import org.openforis.collectone.core.forms.ui.controls.Button
import org.openforis.collectone.core.forms.ui.controls.FilledTonalButton
import org.openforis.collectone.core.forms.ui.controls.IconButton
import org.openforis.collectone.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.controls.TextButton
import org.openforis.collectone.core.forms.ui.geo.formatGeoPointCoordinates
import org.openforis.collectone.core.forms.ui.resources.Res
import org.openforis.collectone.core.forms.ui.resources.forms_cancel
import org.openforis.collectone.core.forms.ui.resources.forms_clear
import org.openforis.collectone.core.forms.ui.resources.forms_done
import org.openforis.collectone.core.forms.ui.resources.forms_draw_on_map
import org.openforis.collectone.core.forms.ui.resources.forms_drawing_on_map
import org.openforis.collectone.core.forms.ui.resources.forms_map_instruction_line
import org.openforis.collectone.core.forms.ui.resources.forms_map_instruction_point
import org.openforis.collectone.core.forms.ui.resources.forms_map_instruction_polygon
import org.openforis.collectone.core.forms.ui.resources.forms_map_no_point
import org.openforis.collectone.core.forms.ui.resources.forms_map_point_placed
import org.openforis.collectone.core.forms.ui.resources.forms_map_unfinished_line
import org.openforis.collectone.core.forms.ui.resources.forms_map_unfinished_point
import org.openforis.collectone.core.forms.ui.resources.forms_map_unfinished_polygon
import org.openforis.collectone.core.forms.ui.resources.forms_redraw
import org.openforis.collectone.core.forms.ui.resources.forms_undo
import org.openforis.collectone.core.forms.ui.resources.forms_vertex_count
import org.openforis.collectone.core.forms.ui.resources.forms_zoom_to_fit

/**
 * Geometry a compact-layout question can ask the collector to draw on the host's map, with the
 * number of vertices needed for a complete answer.
 */
enum class MapDrawingKind(val minVertices: Int) {
  POINT(1),
  LINE(2),
  POLYGON(3),
}

/** Returns the [MapDrawingKind] for [dataType], or `null` when it isn't a geometry type. */
fun mapDrawingKindOf(dataType: DataType): MapDrawingKind? =
  when (dataType) {
    DataType.TYPE_GEOPOINT -> MapDrawingKind.POINT
    DataType.TYPE_GEOTRACE -> MapDrawingKind.LINE
    DataType.TYPE_GEOSHAPE -> MapDrawingKind.POLYGON
    else -> null
  }

/**
 * Host hooks for "draw on the map" geometry input (see [CompactGeometryInput.MapDrawing]).
 *
 * The compact layout tells the host which question is being drawn; the host turns its map clicks
 * into vertices with [addMapDrawingVertex] and renders the in-progress geometry. The web dashboard
 * implements this with its main map.
 */
interface CompactMapDrawingHost {
  /** Canonical path of the question whose geometry is being drawn on the map, or `null`. */
  val activeDrawingPath: String?

  /** Starts routing map clicks to the geometry question at [path]. */
  fun startDrawing(path: String, kind: MapDrawingKind)

  /**
   * Stops routing map clicks to the active question, keeping what was drawn. Hosts that track
   * whether a polygon's ring was closed ([canFinishDrawing]) don't keep one that was left open;
   * they hold back submitting instead ([blocksSubmitWhileUnfinished]).
   */
  fun stopDrawing()

  /**
   * Stops routing map clicks to the active question and puts back what it held before
   * [startDrawing]. Hosts that don't keep the earlier answer just stop, which is the default.
   */
  fun cancelDrawing() = stopDrawing()

  /**
   * Whether the [vertices] drawn so far for the active question of [kind] make a finished shape, so
   * the collector may end the drawing and keep it. A polygon must have its ring closed; hosts that
   * don't track ring closing (the default) accept any polygon with enough distinct vertices.
   */
  fun canFinishDrawing(kind: MapDrawingKind, vertices: List<GeoPoint>): Boolean =
    isMapDrawingComplete(kind, distinctMapDrawingVertexCount(vertices), isRingClosed = true)

  /**
   * Undoes the last drawing step when it wasn't a vertex (closing a polygon's ring), and returns
   * whether it did; on `false` the caller removes the last vertex instead ([undoMapDrawingVertex]).
   */
  fun undoDrawingStep(): Boolean = false

  /**
   * Whether submitting the form waits for a drawing the collector hasn't finished
   * ([unfinishedMapDrawing]) instead of ending it. Hosts whose [stopDrawing] would drop an
   * unfinished shape turn this on, so submitting never loses what was drawn; the default keeps
   * ending the drawing on submit.
   */
  val blocksSubmitWhileUnfinished: Boolean
    get() = false

  /** True when the host can centre a question's geometry in its map ([frameGeometry]). */
  val canFrameGeometry: Boolean
    get() = false

  /**
   * Frames the geometry currently stored for the question at [path] in the host's map ("Zoom to
   * fit"). Only offered when [canFrameGeometry] is `true`; the default does nothing.
   */
  fun frameGeometry(path: String, kind: MapDrawingKind) {}
}

/**
 * How geometry questions (`geopoint`, `geotrace`, `geoshape`) take input in the compact layout.
 *
 * - [Device]: the mobile widgets, which capture the device's GPS fix and offer a pannable mini-map
 *   when the question's appearance allows it.
 * - [MapDrawing]: a request to draw on the host's map ([MapDrawingRequestWidget]). This is the only
 *   input the web dashboard offers, since a browser has no field GPS trace to follow: "GPS only"
 *   questions are presented as map drawing too. A `null` [MapDrawing.host] renders the request
 *   without any map wiring, for read-only previews. [MapDrawing.submitHeldBackPath] is the
 *   canonical path of the question whose unfinished drawing held back the last submit
 *   ([unfinishedMapDrawing]), which shows [MapDrawingUnfinishedError]; the form runner sets it,
 *   hosts leave it `null`.
 */
sealed interface CompactGeometryInput {
  data object Device : CompactGeometryInput

  data class MapDrawing(
    val host: CompactMapDrawingHost? = null,
    val submitHeldBackPath: String? = null,
  ) : CompactGeometryInput
}

/** The vertices currently stored for a geometry question of [kind]. */
fun mapDrawingVertices(fieldState: FieldState, kind: MapDrawingKind): List<GeoPoint> {
  val scalar = fieldState.value?.scalar_value ?: return emptyList()
  return when (kind) {
    MapDrawingKind.POINT -> listOfNotNull(scalar.geopoint_value)
    MapDrawingKind.LINE -> scalar.geotrace_value?.points.orEmpty()
    MapDrawingKind.POLYGON -> scalar.geoshape_value?.points.orEmpty()
  }
}

/** Writes [points] as the answer of the geometry question at [path]; empty clears it. */
fun FormRunnerViewModel.setMapDrawingVertices(
  path: String,
  kind: MapDrawingKind,
  points: List<GeoPoint>,
) {
  when (kind) {
    MapDrawingKind.POINT -> {
      val point = points.lastOrNull()
      if (point == null) clearField(path)
      else {
        updateGeoPoint(
          path = path,
          latitude = point.latitude,
          longitude = point.longitude,
          altitudeMeters = point.altitude_meters,
          accuracyMeters = point.accuracy_meters,
        )
      }
    }
    MapDrawingKind.LINE -> updateGeoTrace(path, points)
    MapDrawingKind.POLYGON -> updateGeoShape(path, points)
  }
}

/**
 * Adds a map click at [latitude] / [longitude] to the geometry question at [path]: a point is
 * replaced, a line or polygon gets a new vertex. Returns the vertices after the change, so hosts
 * can finish drawing once a [MapDrawingKind.POINT] is placed.
 */
fun FormRunnerViewModel.addMapDrawingVertex(
  path: String,
  kind: MapDrawingKind,
  latitude: Double,
  longitude: Double,
): List<GeoPoint> {
  val current = formState.fieldStates[path]?.let { mapDrawingVertices(it, kind) }.orEmpty()
  val vertex = GeoPoint(latitude = latitude, longitude = longitude, accuracy_meters = 0.0)
  val updated = if (kind == MapDrawingKind.POINT) listOf(vertex) else current + vertex
  setMapDrawingVertices(path, kind, updated)
  return updated
}

/** Removes the last vertex of the geometry question at [path]. */
fun FormRunnerViewModel.undoMapDrawingVertex(path: String, kind: MapDrawingKind) {
  val current = formState.fieldStates[path]?.let { mapDrawingVertices(it, kind) }.orEmpty()
  setMapDrawingVertices(path, kind, current.dropLast(1))
}

/** How many different positions [vertices] hold; a repeated position counts once. */
fun distinctMapDrawingVertexCount(vertices: List<GeoPoint>): Int =
  vertices.distinctBy { it.latitude to it.longitude }.size

/**
 * Whether a shape of [kind] drawn on the map is finished: it has enough distinct vertices
 * ([MapDrawingKind.minVertices]) and, for a polygon, its ring was closed back on the first vertex
 * ([isRingClosed]). An open polygon outline is never complete, however many vertices it has.
 */
fun isMapDrawingComplete(
  kind: MapDrawingKind,
  distinctVertexCount: Int,
  isRingClosed: Boolean,
): Boolean =
  distinctVertexCount >= kind.minVertices && (kind != MapDrawingKind.POLYGON || isRingClosed)

/**
 * Whether a map click at [latitude] / [longitude] closes the ring of the polygon drawn as
 * [vertices]: it lands exactly on the first vertex (hosts snap a click on that vertex to it) and
 * the polygon has at least 3 distinct vertices. Lines and points have no ring to close.
 */
fun closesMapDrawingRing(
  kind: MapDrawingKind,
  vertices: List<GeoPoint>,
  latitude: Double,
  longitude: Double,
): Boolean {
  val first = vertices.firstOrNull() ?: return false
  return kind == MapDrawingKind.POLYGON &&
    first.latitude == latitude &&
    first.longitude == longitude &&
    distinctMapDrawingVertexCount(vertices) >= kind.minVertices
}

/** The question at [path] whose geometry of [kind] is being drawn and isn't finished yet. */
data class UnfinishedMapDrawing(val path: String, val kind: MapDrawingKind)

/**
 * The drawing that keeps the form from being submitted, or `null` when submitting may go ahead.
 *
 * Submitting is held back while [host] is drawing a question's geometry that it doesn't accept as
 * finished ([CompactMapDrawingHost.canFinishDrawing]: an open polygon, or too few distinct
 * vertices), so the collector closes or cancels the shape rather than losing it. A drawing that is
 * already finished doesn't block: submitting ends it like **Done** does. Only hosts that ask for
 * this ([CompactMapDrawingHost.blocksSubmitWhileUnfinished]) block; [fieldStates] are the form's
 * current field states by canonical path.
 */
fun unfinishedMapDrawing(
  host: CompactMapDrawingHost?,
  fieldStates: Map<String, FieldState>,
): UnfinishedMapDrawing? {
  if (host == null || !host.blocksSubmitWhileUnfinished) return null
  val path = host.activeDrawingPath ?: return null
  val fieldState = fieldStates[path] ?: return null
  val kind = mapDrawingKindOf(fieldState.dataType) ?: return null
  val isFinished = host.canFinishDrawing(kind, mapDrawingVertices(fieldState, kind))
  return if (isFinished) null else UnfinishedMapDrawing(path, kind)
}

/** The collector-facing error for a submit held back by an unfinished drawing of [kind]. */
fun unfinishedMapDrawingMessage(kind: MapDrawingKind): StringResource =
  when (kind) {
    MapDrawingKind.POINT -> Res.string.forms_map_unfinished_point
    MapDrawingKind.LINE -> Res.string.forms_map_unfinished_line
    MapDrawingKind.POLYGON -> Res.string.forms_map_unfinished_polygon
  }

/** Collector-facing instruction for drawing a geometry of [kind] on the map. */
fun mapDrawingInstruction(kind: MapDrawingKind): StringResource =
  when (kind) {
    MapDrawingKind.POINT -> Res.string.forms_map_instruction_point
    MapDrawingKind.LINE -> Res.string.forms_map_instruction_line
    MapDrawingKind.POLYGON -> Res.string.forms_map_instruction_polygon
  }

/** One-line summary of what has been drawn so far, e.g. `"3 vertices"` or `"No point yet"`. */
fun mapDrawingSummary(kind: MapDrawingKind, vertexCount: Int): FormUiText =
  when {
    kind == MapDrawingKind.POINT && vertexCount == 0 ->
      FormUiText.Resource(Res.string.forms_map_no_point)
    kind == MapDrawingKind.POINT -> FormUiText.Resource(Res.string.forms_map_point_placed)
    else -> FormUiText.Plural(Res.plurals.forms_vertex_count, vertexCount)
  }

/**
 * The compact layout's input for a geometry question when the host provides map drawing
 * ([CompactGeometryInput.MapDrawing]): the drawing status, an instruction to click the map while
 * drawing, and **Draw on map** / **Done** / **Undo** / **Cancel** / **Clear** actions. Vertices
 * themselves arrive through the host ([CompactMapDrawingHost]), which calls [addMapDrawingVertex]
 * for each map click. Hosts that can frame geometry ([CompactMapDrawingHost.canFrameGeometry]) also
 * get a **Zoom to fit** button once something is drawn.
 *
 * With a `null` [host] or [readOnly], the actions are disabled: the card documents the interaction
 * for the Form designer's web preview without a live map.
 */
@Composable
fun MapDrawingRequestWidget(
  control: ComponentState.ControlState,
  controller: FormRunnerViewModel,
  host: CompactMapDrawingHost?,
  readOnly: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val path = control.canonicalPath
  val fieldState = control.fieldState
  val kind = mapDrawingKindOf(fieldState.dataType) ?: return
  val vertices = mapDrawingVertices(fieldState, kind)
  val isDrawing = host?.activeDrawingPath == path
  // While drawing, the host decides when the shape is finished (a polygon must be closed); a stored
  // answer only needs enough vertices, as its ring is closed by definition.
  val isComplete =
    if (isDrawing) host.canFinishDrawing(kind, vertices) else vertices.size >= kind.minVertices
  val interactive = host != null && !readOnly

  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    // Shown only while drawing: before that, the Draw on map button below says all there is to say.
    if (isDrawing) {
      MapDrawingInstructionBanner(kind)
    }
    MapDrawingStatusBadges(
      kind = kind,
      vertices = vertices,
      isComplete = isComplete,
      isDrawing = isDrawing,
    )
    MapDrawingActionRow(
      path = path,
      kind = kind,
      vertices = vertices,
      isDrawing = isDrawing,
      isComplete = isComplete,
      interactive = interactive,
      host = host,
      controller = controller,
    )
  }
}

@Composable
private fun MapDrawingInstructionBanner(kind: MapDrawingKind) {
  val colors = MaterialTheme.colorScheme
  Surface(
    shape = MaterialTheme.shapes.small,
    color = colors.primaryContainer,
    contentColor = colors.onPrimaryContainer,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Default.Place,
        contentDescription = null,
        modifier = Modifier.size(20.dp),
      )
      Text(
        text = stringResource(mapDrawingInstruction(kind)),
        style = MaterialTheme.typography.bodySmall,
      )
    }
  }
}

@Composable
private fun MapDrawingStatusBadges(
  kind: MapDrawingKind,
  vertices: List<GeoPoint>,
  isComplete: Boolean,
  isDrawing: Boolean,
) {
  @OptIn(ExperimentalLayoutApi::class)
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    TonalBadge(
      text = mapDrawingSummary(kind, vertices.size).resolve(),
      icon = if (isComplete) Icons.Default.Check else null,
      tone =
        when {
          isComplete -> BadgeTone.PRIMARY
          vertices.isNotEmpty() -> BadgeTone.WARNING
          else -> BadgeTone.NEUTRAL
        },
    )
    if (isDrawing) {
      TonalBadge(
        text = stringResource(Res.string.forms_drawing_on_map),
        icon = Icons.Outlined.Edit,
        tone = BadgeTone.TERTIARY,
      )
    }
    if (kind == MapDrawingKind.POINT && vertices.isNotEmpty()) {
      val point = vertices.first()
      TonalBadge(
        text = formatGeoPointCoordinates(point.latitude, point.longitude),
        tone = BadgeTone.NEUTRAL,
        monospace = true,
      )
    }
  }
}

@Composable
private fun MapDrawingActionRow(
  path: String,
  kind: MapDrawingKind,
  vertices: List<GeoPoint>,
  isDrawing: Boolean,
  isComplete: Boolean,
  interactive: Boolean,
  host: CompactMapDrawingHost?,
  controller: FormRunnerViewModel,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (isDrawing && host != null) {
      Button(onClick = { host.stopDrawing() }, enabled = interactive && isComplete) {
        Text(stringResource(Res.string.forms_done))
      }
      OutlinedButton(
        onClick = { if (!host.undoDrawingStep()) controller.undoMapDrawingVertex(path, kind) },
        enabled = interactive && vertices.isNotEmpty(),
      ) {
        Text(stringResource(Res.string.forms_undo))
      }
      // The only way out of drawing a point before it is placed, and of a shape begun by mistake.
      TextButton(onClick = { host.cancelDrawing() }, enabled = interactive) {
        Text(stringResource(Res.string.forms_cancel))
      }
    } else {
      FilledTonalButton(onClick = { host?.startDrawing(path, kind) }, enabled = interactive) {
        Icon(
          imageVector = Icons.Outlined.Edit,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text =
            stringResource(
              if (vertices.isEmpty()) Res.string.forms_draw_on_map else Res.string.forms_redraw
            ),
          modifier = Modifier.padding(start = 6.dp),
        )
      }
    }
    if (vertices.isNotEmpty()) {
      TextButton(
        onClick = { controller.setMapDrawingVertices(path, kind, emptyList()) },
        enabled = interactive,
      ) {
        Text(stringResource(Res.string.forms_clear))
      }
    }
    // Zoom to fit: centre whatever has been drawn in the host's map, for any geometry kind (a
    // point or line can be off-screen just as easily as a polygon).
    val zoomHost = host?.takeIf { interactive && it.canFrameGeometry }
    if (zoomHost != null && vertices.isNotEmpty()) {
      Spacer(modifier = Modifier.weight(1f))
      MapDrawingZoomToFitButton(onClick = { zoomHost.frameGeometry(path, kind) })
    }
  }
}

@Composable
private fun MapDrawingZoomToFitButton(onClick: () -> Unit) {
  @OptIn(ExperimentalMaterial3Api::class)
  TooltipBox(
    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
    tooltip = { PlainTooltip { Text(stringResource(Res.string.forms_zoom_to_fit)) } },
    state = rememberTooltipState(),
  ) {
    IconButton(onClick = onClick) {
      Icon(
        imageVector = FitScreenIcon,
        contentDescription = stringResource(Res.string.forms_zoom_to_fit),
      )
    }
  }
}

/**
 * The error shown under a question's [MapDrawingRequestWidget] after its unfinished drawing held
 * back a submit ([unfinishedMapDrawing]): it asks the collector to finish or cancel the drawing.
 * Nothing is shown unless [host] is still drawing this question and doesn't accept the shape as
 * finished, so the error goes as soon as the drawing is finished or cancelled.
 */
@Composable
fun MapDrawingUnfinishedError(
  control: ComponentState.ControlState,
  host: CompactMapDrawingHost?,
  modifier: Modifier = Modifier,
) {
  val fieldState = control.fieldState
  val kind = mapDrawingKindOf(fieldState.dataType) ?: return
  if (host?.activeDrawingPath != control.canonicalPath) return
  if (host.canFinishDrawing(kind, mapDrawingVertices(fieldState, kind))) return
  Row(
    modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Icon(
      imageVector = Icons.Default.Warning,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.error,
      modifier = Modifier.size(14.dp),
    )
    Text(
      text = stringResource(unfinishedMapDrawingMessage(kind)),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.error,
    )
  }
}

/**
 * Material Symbols `center_focus_strong` (Apache 2.0): a filled disc inside four corner brackets,
 * used for the **Zoom to fit** action. Built by hand because `shared/ui` ships only the core
 * Material icon set.
 */
val FitScreenIcon: ImageVector by lazy {
  ImageVector.Builder(
      name = "FitScreen",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    )
    .apply {
      path(fill = SolidColor(Color.Black)) {
        moveTo(12f, 8f)
        curveToRelative(-2.21f, 0f, -4f, 1.79f, -4f, 4f)
        reflectiveCurveToRelative(1.79f, 4f, 4f, 4f)
        reflectiveCurveToRelative(4f, -1.79f, 4f, -4f)
        reflectiveCurveToRelative(-1.79f, -4f, -4f, -4f)
        close()
        moveTo(5f, 15f)
        horizontalLineTo(3f)
        verticalLineToRelative(4f)
        curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
        horizontalLineToRelative(4f)
        verticalLineToRelative(-2f)
        horizontalLineTo(5f)
        verticalLineToRelative(-4f)
        close()
        moveTo(5f, 5f)
        horizontalLineToRelative(4f)
        verticalLineTo(3f)
        horizontalLineTo(5f)
        curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
        verticalLineToRelative(4f)
        horizontalLineToRelative(2f)
        verticalLineTo(5f)
        close()
        moveTo(19f, 3f)
        horizontalLineToRelative(-4f)
        verticalLineToRelative(2f)
        horizontalLineToRelative(4f)
        verticalLineToRelative(4f)
        horizontalLineToRelative(2f)
        verticalLineTo(5f)
        curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
        close()
        moveTo(19f, 19f)
        horizontalLineToRelative(-4f)
        verticalLineToRelative(2f)
        horizontalLineToRelative(4f)
        curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
        verticalLineToRelative(-4f)
        horizontalLineToRelative(-2f)
        verticalLineToRelative(4f)
        close()
      }
    }
    .build()
}
