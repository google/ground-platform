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
package org.openforis.collectone.map

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import kotlin.math.abs
import kotlin.math.log2
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** How long the camera must be still before [MapEvent.CameraIdle] is reported. */
private const val IDLE_DELAY_MS = 250L

internal const val MIN_ZOOM = 0.0
internal const val MAX_ZOOM = 22.0

/** Zoom levels per wheel notch. */
private const val WHEEL_ZOOM_STEP = 0.35

/**
 * How much [androidx.compose.ui.input.pointer.PointerInputChange.scrollDelta] one mouse wheel notch
 * reports. Desktop and Android report notches, but the browser passes `WheelEvent.deltaY` through
 * as CSS px, where a notch is about 100 px and a trackpad sends many small deltas.
 */
internal expect val SCROLL_DELTA_PER_WHEEL_NOTCH: Float

/** Zoom levels added by a double tap or double click. */
private const val DOUBLE_TAP_ZOOM_STEP = 1.0

/** Duration of the double-tap zoom animation. */
private const val DOUBLE_TAP_ZOOM_MS = 250

/**
 * Pan, pinch, wheel, and double-tap zoom that drive [cameraState] directly, plus taps reported to
 * [onTap].
 *
 * Used by renderers whose native map is display-only (web, Android) or absent (preview), so
 * gestures behave the same everywhere and [MapCameraState] stays the single source of truth for the
 * camera. One-finger drags go to [MapGestureOptions.dragHandler] first. [onTap] and the drag
 * handler are captured once per [cameraState], so they should read changing values through state.
 *
 * Renderers that can hit-test under a mouse pointer pass [onHover]; it is only used when the app
 * asked for hover reports ([MapGestureOptions.onFeatureHover]).
 */
internal fun Modifier.mapGestures(
  cameraState: MapCameraState,
  options: MapGestureOptions = MapGestureOptions(),
  onHover: ((DpOffset?) -> Unit)? = null,
  onTap: (DpOffset) -> Unit,
): Modifier {
  if (!options.enabled) return this
  val hover = if (onHover != null && options.onFeatureHover != null) mouseHover(onHover) else this
  return hover
    .panPinchAndDragGestures(cameraState, options.dragHandler, options.panEnabled)
    .wheelZoomGestures(cameraState, options.panEnabled)
    .tapAndDoubleTapGestures(cameraState, options.doubleTapZoom, options.panEnabled, onTap)
}

private fun Modifier.panPinchAndDragGestures(
  cameraState: MapCameraState,
  dragHandler: MapDragHandler?,
  panEnabled: Boolean,
): Modifier =
  pointerInput(cameraState, dragHandler, panEnabled) {
    // A detectTransformGestures loop that can hand a one-finger drag to the app instead.
    awaitEachGesture {
      val down = awaitFirstDown(requireUnconsumed = false)
      val tracker =
        TransformGestureTracker(
          down = down,
          slop = viewConfiguration.touchSlop,
          cameraState = cameraState,
          dragHandler = dragHandler,
          panEnabled = panEnabled,
        )
      var active = true
      while (active) {
        active = tracker.onEvent(awaitPointerEvent(), this)
      }
      tracker.finish()
    }
  }

private class TransformGestureTracker(
  private val down: PointerInputChange,
  private val slop: Float,
  private val cameraState: MapCameraState,
  private val dragHandler: MapDragHandler?,
  private val panEnabled: Boolean,
) {
  private var claimed: MapDrag? = null
  private var pastSlop = false
  private var totalPan = Offset.Zero
  private var totalZoom = 1f

  fun onEvent(event: PointerEvent, density: Density): Boolean {
    if (event.changes.any { it.isConsumed }) return false
    val drag = claimed
    if (drag != null) return handleClaimedDrag(drag, event, density)
    val zoomChange = event.calculateZoom()
    val panChange = event.calculatePan()
    if (!pastSlop && tryClaimAfterSlop(event, zoomChange, panChange, density)) return true
    if (pastSlop) applyTransform(event, zoomChange, panChange, density)
    return event.changes.any { it.pressed }
  }

  fun finish() {
    claimed?.onDragEnd()
  }

  private fun handleClaimedDrag(drag: MapDrag, event: PointerEvent, density: Density): Boolean {
    val change = event.changes.firstOrNull { it.id == down.id }
    if (change == null || !change.pressed) return false
    drag.onDrag(change.position.toDpOffset(density))
    change.consume()
    return true
  }

  private fun tryClaimAfterSlop(
    event: PointerEvent,
    zoomChange: Float,
    panChange: Offset,
    density: Density,
  ): Boolean {
    totalZoom *= zoomChange
    totalPan += panChange
    val zoomMotion = abs(1 - totalZoom) * event.calculateCentroidSize(useCurrent = false)
    if (zoomMotion <= slop && totalPan.getDistance() <= slop) return false
    pastSlop = true
    val started =
      if (dragHandler != null && event.changes.count { it.pressed } == 1) {
        dragHandler.onDragStart(down.position.toDpOffset(density))
      } else {
        null
      }
    if (started != null) {
      claimed = started
      event.changes
        .firstOrNull { it.id == down.id }
        ?.let {
          started.onDrag(it.position.toDpOffset(density))
          it.consume()
        }
    }
    return started != null
  }

  private fun applyTransform(
    event: PointerEvent,
    zoomChange: Float,
    panChange: Offset,
    density: Density,
  ) {
    val centroid = event.calculateCentroid(useCurrent = false)
    val effectivePan = if (panEnabled) panChange else Offset.Zero
    if (centroid != Offset.Unspecified && (zoomChange != 1f || effectivePan != Offset.Zero)) {
      density.transformCamera(
        cameraState,
        centroid.toDpOffset(density),
        effectivePan,
        zoomChange,
        zoomAroundCentroid = panEnabled,
      )
    }
    if (panEnabled || zoomChange != 1f) {
      event.changes.forEach { if (it.positionChanged()) it.consume() }
    }
  }
}

private fun Modifier.wheelZoomGestures(
  cameraState: MapCameraState,
  panEnabled: Boolean,
): Modifier =
  pointerInput(cameraState, panEnabled) {
    // Mouse wheel / trackpad scroll zoom for desktop and web, around the cursor.
    awaitPointerEventScope {
      while (true) {
        val event = awaitPointerEvent()
        if (event.type == PointerEventType.Scroll) {
          handleWheelScroll(event, cameraState, this, panEnabled)
        }
      }
    }
  }

private fun handleWheelScroll(
  event: PointerEvent,
  cameraState: MapCameraState,
  density: Density,
  panEnabled: Boolean,
) {
  val change = event.changes.firstOrNull() ?: return
  val dy = change.scrollDelta.y
  if (dy == 0f) return
  cameraState.stopAnimation()
  val c = cameraState.position
  val notches = dy / SCROLL_DELTA_PER_WHEEL_NOTCH
  val zoomed = c.copy(zoom = (c.zoom - notches * WHEEL_ZOOM_STEP).coerceIn(MIN_ZOOM, MAX_ZOOM))
  val nextPosition =
    if (panEnabled) zoomAround(cameraState, zoomed, change.position.toDpOffset(density)) else zoomed
  cameraState.updatePosition(nextPosition, byGesture = true)
  event.changes.forEach { it.consume() }
}

private fun Modifier.tapAndDoubleTapGestures(
  cameraState: MapCameraState,
  doubleTapZoom: Boolean,
  panEnabled: Boolean,
  onTap: (DpOffset) -> Unit,
): Modifier =
  pointerInput(cameraState, doubleTapZoom, panEnabled) {
    coroutineScope {
      detectTapGestures(
        onDoubleTap =
          if (doubleTapZoom) {
            { at ->
              // Zoom in one level around the tapped point, like Mapbox and Google Maps.
              val c = cameraState.position
              val zoomed =
                c.copy(zoom = (c.zoom + DOUBLE_TAP_ZOOM_STEP).coerceIn(MIN_ZOOM, MAX_ZOOM))
              val target =
                if (panEnabled) zoomAround(cameraState, zoomed, at.toDpOffset(this@pointerInput))
                else zoomed
              launch { cameraState.animateByGesture(target, DOUBLE_TAP_ZOOM_MS) }
            }
          } else {
            null
          },
        onTap = { onTap(it.toDpOffset(this@pointerInput)) },
      )
    }
  }

/**
 * Reports where the mouse pointer rests to [onHover], relative to the map's top-left corner, and
 * `null` once it leaves. Moves with a button held (a pan or a claimed drag) are skipped, so the
 * hover target stays put during a gesture. Touch and stylus input never hover.
 */
private fun Modifier.mouseHover(onHover: (DpOffset?) -> Unit): Modifier =
  pointerInput(onHover) {
    awaitPointerEventScope {
      while (true) {
        val event = awaitPointerEvent()
        when (event.type) {
          PointerEventType.Exit -> onHover(null)
          PointerEventType.Enter,
          PointerEventType.Move -> {
            val change = event.changes.firstOrNull()
            if (change != null && change.type == PointerType.Mouse && !change.pressed) {
              onHover(change.position.toDpOffset(this))
            }
          }
        }
      }
    }
  }

/** Applies one step of a pan/pinch gesture: zoom by [zoom] around [centroid], then pan by [pan]. */
private fun Density.transformCamera(
  cameraState: MapCameraState,
  centroid: DpOffset,
  pan: Offset,
  zoom: Float,
  zoomAroundCentroid: Boolean = true,
) {
  if (zoom <= 0f || !zoom.isFinite()) return
  cameraState.stopAnimation()
  val c = cameraState.position
  val zoomed = c.copy(zoom = (c.zoom + log2(zoom.toDouble())).coerceIn(MIN_ZOOM, MAX_ZOOM))
  val panned = if (zoomAroundCentroid) zoomAround(cameraState, zoomed, centroid) else zoomed
  if (pan == Offset.Zero) {
    cameraState.updatePosition(panned, byGesture = true)
    return
  }
  val viewportCenter =
    DpOffset(cameraState.viewportSize.width / 2, cameraState.viewportSize.height / 2)
  val newCenter =
    WebMercator.unproject(viewportCenter - pan.toDpOffset(this), panned, cameraState.viewportSize)
  cameraState.updatePosition(panned.copy(center = newCenter), byGesture = true)
}

/**
 * Reports [MapEvent.CameraIdle] once [cameraState] has been still for [IDLE_DELAY_MS], for
 * renderers without a native idle event.
 */
@Composable
internal fun ReportCameraIdle(cameraState: MapCameraState, onEvent: (MapEvent) -> Unit) {
  val currentOnEvent by rememberUpdatedState(onEvent)
  LaunchedEffect(cameraState) {
    snapshotFlow { cameraState.position }
      .drop(1)
      .collectLatest {
        delay(IDLE_DELAY_MS)
        currentOnEvent(MapEvent.CameraIdle(it, byGesture = cameraState.isMovingByGesture))
      }
  }
}

/** [zoomed] shifted so the point under [at] before zooming stays under it. */
private fun zoomAround(
  cameraState: MapCameraState,
  zoomed: CameraPosition,
  at: DpOffset,
): CameraPosition {
  val viewport = cameraState.viewportSize
  val anchor = WebMercator.unproject(at, cameraState.position, viewport)
  val anchorAfterZoom = WebMercator.project(anchor, zoomed, viewport)
  val viewportCenter = DpOffset(viewport.width / 2, viewport.height / 2)
  val center = WebMercator.unproject(viewportCenter + (anchorAfterZoom - at), zoomed, viewport)
  return zoomed.copy(center = center)
}

internal fun Offset.toDpOffset(density: Density) = with(density) { DpOffset(x.toDp(), y.toDp()) }
