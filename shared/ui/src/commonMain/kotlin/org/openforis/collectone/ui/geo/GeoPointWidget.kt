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
package org.openforis.collectone.ui.geo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import openforis.collectone.v1.forms.GeoPoint
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.ui.BadgeTone
import org.openforis.collectone.ui.LocalGeoLocationSource
import org.openforis.collectone.ui.TonalBadge
import org.openforis.collectone.ui.controls.OutlinedIconButton
import org.openforis.collectone.ui.geoCapturePoint
import org.openforis.collectone.ui.resources.Res
import org.openforis.collectone.ui.resources.forms_accuracy_required
import org.openforis.collectone.ui.resources.forms_add_point
import org.openforis.collectone.ui.resources.forms_capture_location
import org.openforis.collectone.ui.resources.forms_geo_capture_hint
import org.openforis.collectone.ui.resources.forms_geo_location_captured
import org.openforis.collectone.ui.resources.forms_geo_map_panned_hint
import org.openforis.collectone.ui.resources.forms_geo_saved_point
import org.openforis.collectone.ui.resources.forms_geo_status_captured
import org.openforis.collectone.ui.resources.forms_geo_waiting_for_location
import org.openforis.collectone.ui.resources.forms_gps_locked
import org.openforis.collectone.ui.resources.forms_recenter_on_gps

/**
 * Returns the primary action trigger label for a `geopoint` question:
 * - `"Add point"` when the map has been panned away from the user's GPS position ([isPanned] is
 *   `true`)
 * - `"Capture location"` when centered on the user's GPS position ([isPanned] is `false`)
 */
fun geoPointPrimaryTriggerLabel(isPanned: Boolean): StringResource =
  if (isPanned) Res.string.forms_add_point else Res.string.forms_capture_location

/** Formats a decimal degree value to 6 decimal places. */
private fun formatDecimal6(value: Double): String {
  val rounded = roundGeoCoord6(abs(value))
  val whole = rounded.toInt()
  val frac = ((rounded - whole) * 1_000_000.0).roundToInt().toString().padStart(6, '0')
  return "$whole.$frac"
}

/**
 * Formats [latitude] and [longitude] into a cardinal degree string (e.g. `"1.292066° S, 36.821946°
 * E"`).
 */
fun formatGeoPointCoordinates(latitude: Double, longitude: Double): String {
  val latHemisphere = if (latitude < 0.0) "S" else "N"
  val lonHemisphere = if (longitude < 0.0) "W" else "E"
  return "${formatDecimal6(latitude)}° $latHemisphere, ${formatDecimal6(longitude)}° $lonHemisphere"
}

/** Tells the collector that location capture is waiting for a fix from [LocalGeoLocationSource]. */
@Composable
internal fun GeoLocationWaitingText() {
  Text(
    text = stringResource(Res.string.forms_geo_waiting_for_location),
    style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.error),
  )
}

/**
 * Map-based input for a `geopoint` question answered with [point]. Captures the GPS fix, or the
 * crosshair when [panAllowed] and the collector panned the map; [editState] holds the map's pan,
 * zoom, and undo / redo history. Reports every new answer (`null` when cleared) to [onPointChange].
 *
 * A question holds one point: once it has one, the capture button is disabled until the point is
 * undone. [accuracyThreshold] is the GPS accuracy the question asks for; it doesn't apply when
 * [panAllowed], since a point the collector may place by hand isn't bound to the GPS fix.
 */
@Composable
internal fun GeoPointInputWidget(
  path: String,
  point: GeoPoint?,
  panAllowed: Boolean,
  accuracyThreshold: Double?,
  editState: GeoEditState,
  onPointChange: (GeoPoint?) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val vertices = listOfNotNull(point)
  fun applyVertices(newVertices: List<GeoPoint>) = onPointChange(newVertices.lastOrNull())

  val locationSource = LocalGeoLocationSource.current
  val liveFix by locationSource.currentFix.collectAsState()
  val isPanned = editState.isPanned(panAllowed)
  val viewportState =
    buildGeoPointViewportState(
      path = path,
      point = point,
      liveFix = liveFix,
      panAllowed = panAllowed,
      isPanned = isPanned,
      editState = editState,
    )
  val capturePoint =
    if (isPanned) {
      GeoPoint(
        latitude = viewportState.targetLatitude,
        longitude = viewportState.targetLongitude,
        altitude_meters = liveFix?.altitudeMeters,
        accuracy_meters = liveFix?.accuracyMeters,
      )
    } else {
      geoCapturePoint(liveFix)
    }
  val requiredAccuracy = accuracyThreshold.takeIf { !panAllowed }
  val liveAccuracy = liveFix?.accuracyMeters
  val meetsAccuracy =
    requiredAccuracy == null || (liveAccuracy != null && liveAccuracy <= requiredAccuracy)
  val triggerLabel = stringResource(geoPointPrimaryTriggerLabel(isPanned))

  Column(
    modifier = geoQuestionModifier(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (requiredAccuracy != null || point != null) {
      GeoPointStatusBadges(
        requiredAccuracy = requiredAccuracy,
        meetsAccuracy = meetsAccuracy,
        hasCapturedPoint = point != null,
      )
    }

    // Interactive Map Viewport for Add Point / Capture Location
    GeoPointInteractiveMapBox(viewportState = viewportState)

    if (liveFix == null) GeoLocationWaitingText()

    GeoPointStatusHint(point = point, isPanned = isPanned, triggerLabel = triggerLabel)

    GeoPointActionRow(
      vertices = vertices,
      point = point,
      isPanned = isPanned,
      meetsAccuracy = meetsAccuracy,
      requiredAccuracy = requiredAccuracy,
      triggerLabel = triggerLabel,
      capturePoint = capturePoint,
      latestLiveFix = { locationSource.currentFix.value },
      editState = editState,
      onApplyVertices = ::applyVertices,
      onPointChange = onPointChange,
      onRecenterGps = viewportState.onRecenterGps,
    )
  }
}

@Composable
private fun GeoPointActionRow(
  vertices: List<GeoPoint>,
  point: GeoPoint?,
  isPanned: Boolean,
  meetsAccuracy: Boolean,
  requiredAccuracy: Double?,
  triggerLabel: String,
  capturePoint: GeoPoint?,
  latestLiveFix: () -> org.openforis.collectone.ui.GeoLocationFix?,
  editState: GeoEditState,
  onApplyVertices: (List<GeoPoint>) -> Unit,
  onPointChange: (GeoPoint?) -> Unit,
  onRecenterGps: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    GeoUndoRedoButtons(
      canUndo = editState.canUndo(vertices),
      canRedo = editState.canRedo,
      onUndo = { editState.undo(vertices)?.let(onApplyVertices) },
      onRedo = { editState.redo(vertices)?.let(onApplyVertices) },
    )

    GeoCaptureButton(
      label = triggerLabel,
      isPanned = isPanned,
      enabled = capturePoint != null && point == null && meetsAccuracy,
      onClick = {
        val captured =
          if (isPanned) {
            capturePoint ?: return@GeoCaptureButton
          } else {
            val freshFix = latestLiveFix()
            val freshPoint = geoCapturePoint(freshFix) ?: return@GeoCaptureButton
            val accuracy = freshPoint.accuracy_meters
            if (requiredAccuracy != null && (accuracy == null || accuracy > requiredAccuracy)) {
              return@GeoCaptureButton
            }
            freshPoint
          }
        editState.recordEdit(vertices)
        onPointChange(captured)
      },
      modifier = Modifier.weight(1f),
    )

    if (isPanned) {
      OutlinedIconButton(onClick = onRecenterGps) {
        Icon(
          imageVector = Icons.Default.Refresh,
          contentDescription = stringResource(Res.string.forms_recenter_on_gps),
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

private fun buildGeoPointViewportState(
  path: String,
  point: GeoPoint?,
  liveFix: org.openforis.collectone.ui.GeoLocationFix?,
  panAllowed: Boolean,
  isPanned: Boolean,
  editState: GeoEditState,
): GeoPointMapViewportState {
  val currentAnchorLat = liveFix?.latitude ?: point?.latitude ?: 0.0
  val currentAnchorLon = liveFix?.longitude ?: point?.longitude ?: 0.0
  val (anchorLat, anchorLon) =
    resolvedPanAnchor(isPanned, editState, currentAnchorLat, currentAnchorLon)
  val effectivePanLat = if (panAllowed) editState.panOffsetLat else 0.0
  val effectivePanLon = if (panAllowed) editState.panOffsetLon else 0.0
  val displayAcc =
    if (isPanned) liveFix?.accuracyMeters else (point?.accuracy_meters ?: liveFix?.accuracyMeters)
  return GeoPointMapViewportState(
    path = path,
    panAllowed = panAllowed,
    isPanned = isPanned,
    liveGpsLatitude = liveFix?.latitude,
    liveGpsLongitude = liveFix?.longitude,
    targetLatitude = roundGeoCoord6(anchorLat + effectivePanLat),
    targetLongitude = roundGeoCoord6(anchorLon + effectivePanLon),
    accuracyMeters = displayAcc,
    capturedPoint = point,
    panOffsetLat = editState.panOffsetLat,
    panOffsetLon = editState.panOffsetLon,
    pannedAnchorLatitude = editState.pannedAnchorLat,
    pannedAnchorLongitude = editState.pannedAnchorLon,
    zoomLevel = editState.zoomLevel,
    onPanDeltaPixels = { dxPx, dyPx, widthPx, heightPx ->
      if (panAllowed && (liveFix != null || point != null)) {
        editState.anchorPanIfNeeded(currentAnchorLat, currentAnchorLon)
      }
      editState.panByPixels(dxPx, dyPx, widthPx, heightPx, panAllowed)
    },
    onZoomDelta = editState::zoomBy,
    onRecenterGps = editState::recenter,
  )
}

private fun resolvedPanAnchor(
  isPanned: Boolean,
  editState: GeoEditState,
  currentAnchorLat: Double,
  currentAnchorLon: Double,
): Pair<Double, Double> {
  if (!isPanned) return currentAnchorLat to currentAnchorLon
  return (editState.pannedAnchorLat ?: currentAnchorLat) to
    (editState.pannedAnchorLon ?: currentAnchorLon)
}

@Composable
private fun GeoPointStatusBadges(
  requiredAccuracy: Double?,
  meetsAccuracy: Boolean,
  hasCapturedPoint: Boolean,
) {
  @OptIn(ExperimentalLayoutApi::class)
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    if (requiredAccuracy != null) {
      TonalBadge(
        text = stringResource(Res.string.forms_accuracy_required, requiredAccuracy.toString()),
        icon = Icons.Default.Info,
        tone = if (meetsAccuracy) BadgeTone.SECONDARY else BadgeTone.ERROR,
      )
    }
    if (hasCapturedPoint) {
      TonalBadge(
        text = stringResource(Res.string.forms_geo_status_captured),
        icon = Icons.Default.Check,
        tone = BadgeTone.SECONDARY,
      )
    }
  }
}

@Composable
private fun GeoPointStatusHint(point: GeoPoint?, isPanned: Boolean, triggerLabel: String) {
  val colors = MaterialTheme.colorScheme
  if (isPanned && point != null) {
    Text(
      text =
        stringResource(
          Res.string.forms_geo_saved_point,
          point.latitude.toString(),
          point.longitude.toString(),
          formatGeoPointAccuracy(point.accuracy_meters),
          stringResource(Res.string.forms_add_point),
        ),
      style = MaterialTheme.typography.labelSmall,
      color = colors.primary,
    )
  } else if (point != null) {
    Text(
      text =
        stringResource(
          Res.string.forms_geo_location_captured,
          point.latitude.toString(),
          point.longitude.toString(),
          formatGeoPointAccuracy(point.accuracy_meters),
        ),
      style = MaterialTheme.typography.labelSmall,
      color = colors.primary,
    )
  } else {
    Text(
      text =
        if (isPanned) {
          stringResource(Res.string.forms_geo_map_panned_hint, triggerLabel)
        } else {
          stringResource(Res.string.forms_geo_capture_hint, triggerLabel)
        },
      style = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant),
    )
  }
}

/**
 * Interactive map viewport rendered inside [GeoPointInputWidget] for `TYPE_GEOPOINT` questions.
 *
 * Delegates basemap rendering to [LocalGeoPointMapViewport] when provided by the host (e.g., live
 * Mapbox GL JS basemap in the mobile app and the web console), or renders a built-in interactive
 * satellite and topographic Compose `Canvas` basemap with drag-to-pan gestures, GPS blue dot +
 * accuracy halo, center target crosshair reticle, captured pin marker, zoom controls, and the
 * status chip ([GeoMapStatusChip]).
 */
@Composable
private fun ColumnScope.GeoPointInteractiveMapBox(viewportState: GeoPointMapViewportState) {
  val hostMapViewport = LocalGeoPointMapViewport.current

  GeoMapFrame(height = 216.dp) {
    if (hostMapViewport != null) {
      hostMapViewport(viewportState)
    } else {
      GeoMapBasemap(
        panOffsetLat = viewportState.panOffsetLat,
        panOffsetLon = viewportState.panOffsetLon,
        zoomLevel = viewportState.zoomLevel,
        panAllowed = viewportState.panAllowed,
        hasLiveFix = viewportState.liveGpsLatitude != null,
        accuracyMeters = viewportState.accuracyMeters,
        showStream = true,
        gestureKey = viewportState.path,
        onPanDeltaPixels = viewportState.onPanDeltaPixels,
      )
    }

    // Under the crosshair reticle, the captured pin relative to the current map center. A host map
    // draws the pin itself, as a feature of the map, so it stays on its location while the map
    // moves.
    Canvas(modifier = Modifier.fillMaxSize()) {
      val captured = viewportState.capturedPoint.takeIf { hostMapViewport == null }
      if (captured != null) {
        val saved =
          geoMapOffset(
            point = captured,
            centerLat = viewportState.targetLatitude,
            centerLon = viewportState.targetLongitude,
            zoomLevel = viewportState.zoomLevel,
          )
        if (saved.x in 0f..size.width && saved.y in 0f..size.height) {
          drawCircle(
            color = GeoMapColors.SavedPointHalo.copy(alpha = 0.28f),
            radius = 14.dp.toPx(),
            center = saved,
          )
          drawCircle(color = Color.White, radius = 7.dp.toPx(), center = saved)
          drawCircle(color = GeoMapColors.SavedPoint, radius = 5.dp.toPx(), center = saved)
        }
      }
      drawGeoReticle(isPanned = viewportState.isPanned)
    }

    GeoMapStatusChip(
      isPanned = viewportState.isPanned,
      accuracyMeters = viewportState.accuracyMeters,
      zoomLevel = viewportState.zoomLevel,
      onRecenter = viewportState.onRecenterGps,
      lockedDescription =
        if (viewportState.panAllowed) null else stringResource(Res.string.forms_gps_locked),
    )
    GeoMapZoomButtons(onZoomDelta = viewportState.onZoomDelta)
  }
}
