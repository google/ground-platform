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
package org.openforis.collectone.v2.app.domain.model

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.EntityRow
import org.openforis.collectone.v2.app.domain.model.editor.SurveyArea
import org.openforis.collectone.v2.app.domain.model.editor.SurveyAreaGeometry
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDerivation
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.editor.parseHexColor
import org.openforis.collectone.v2.map.GeometryType
import org.openforis.collectone.v2.map.LatLng
import org.openforis.collectone.v2.map.LngLatBounds

/**
 * Generates [SurveyThumbnail] instances client-side from a survey's selected [SurveyArea], map
 * layers, and map features (either from an editor [SurveyEditorDraft] or from runtime collections).
 */
object SurveyThumbnailGenerator {
  /** Cap stored thumbnail features so large layers keep thumbnails lightweight. */
  const val MAX_THUMBNAIL_FEATURES: Int = 150

  /** Max vertices per simplified area-of-interest polygon ring stored on the thumbnail. */
  const val MAX_AREA_RING_VERTICES: Int = 120

  /** Max place labels rendered on an offline fallback survey thumbnail. */
  const val MAX_PLACE_LABELS: Int = 2

  /** Minimum geographic span (~1.3 km) when framing map features so small clusters stay legible. */
  const val MIN_FEATURE_FRAME_SPAN_DEG: Double = 0.012

  internal const val MIN_BOUNDS_SPAN_DEG: Double = 0.0035
  const val MAX_THUMBNAIL_LAT: Double = 85.0
  private const val BOUNDS_PADDING_FRACTION: Double = 0.14
  private const val FEATURE_BOUNDS_PADDING_FRACTION: Double = 0.18
  private const val DEFAULT_SURVEY_AREA_ZOOM: Double = 12.5
  private const val HERO_ASPECT_HEIGHT_OVER_WIDTH: Double = 280.0 / 640.0
  private const val DEFAULT_LAYER_COLOR_HEX: Long = 0xFF2E7D32L

  /**
   * Seeded gazetteer coordinates used for client-side thumbnail place labeling when rendering the
   * offline Canvas fallback without a live Mapbox token.
   */
  private val MAPBOX_GAZETTEER_PLACES: List<SurveyThumbnailPlaceLabel> =
    listOf(
      SurveyThumbnailPlaceLabel("Othaya", LatLng(-0.4192, 36.9498)),
      SurveyThumbnailPlaceLabel("Karima Forest", LatLng(-0.4160, 36.9465)),
      SurveyThumbnailPlaceLabel("Iriaini", LatLng(-0.4238, 36.9478)),
      SurveyThumbnailPlaceLabel("Gura River", LatLng(-0.4215, 36.9535)),
      SurveyThumbnailPlaceLabel("Chinga Dam", LatLng(-0.4258, 36.9574)),
      SurveyThumbnailPlaceLabel("Nyeri", LatLng(-0.4148, 36.9510)),
      SurveyThumbnailPlaceLabel("Arusha", LatLng(-3.3869, 36.6830)),
      SurveyThumbnailPlaceLabel("Kumasi", LatLng(6.6885, -1.6244)),
      SurveyThumbnailPlaceLabel("Kakamega", LatLng(0.2827, 34.7519)),
      SurveyThumbnailPlaceLabel("Serengeti", LatLng(-2.3333, 34.8328)),
      SurveyThumbnailPlaceLabel("Pará", LatLng(-3.4653, -62.2159)),
      SurveyThumbnailPlaceLabel("Cần Thơ", LatLng(9.8249, 106.3422)),
      SurveyThumbnailPlaceLabel("Palangka Raya", LatLng(-2.2136, 113.9213)),
      SurveyThumbnailPlaceLabel("Sebangau", LatLng(-2.2185, 113.9160)),
    )

  /**
   * Generates a default [SurveyThumbnail] for a newly created survey before any custom survey area
   * or map features have been added.
   */
  fun forNewSurvey(
    surveyId: String,
    tileUrlTemplate: String = SurveyThumbnail.DEFAULT_SATELLITE_TILE_URL,
  ): SurveyThumbnail =
    fromRuntime(
      surveyId = surveyId,
      surveyArea = null,
      mapLayers = emptyList(),
      entities = emptyList(),
      tileUrlTemplate = tileUrlTemplate,
    )

  /**
   * Generates a [SurveyThumbnail] from a [SurveyEditorDraft] alone (used when previewing or saving
   * from the Survey Creation Wizard or Survey Editor).
   */
  fun fromDraft(
    surveyId: String,
    draft: SurveyEditorDraft,
    tileUrlTemplate: String = SurveyThumbnail.DEFAULT_SATELLITE_TILE_URL,
  ): SurveyThumbnail {
    val anchor = SurveyMapAnchor.forSurvey(surveyId)
    val features = extractFeaturesFromDraft(draft)
    return buildThumbnail(
      anchor = anchor,
      surveyArea = draft.details.surveyArea,
      features = features,
      tileUrlTemplate = tileUrlTemplate,
    )
  }

  /**
   * Generates a [SurveyThumbnail] combining the editor [draft]'s [SurveyArea] and custom-drawn row
   * geometries with the projected runtime [mapLayers] and [entities].
   */
  fun fromDraftAndRuntime(
    surveyId: String,
    draft: SurveyEditorDraft,
    mapLayers: List<MapLayerItem>,
    entities: List<GeospatialEntityItem>,
    tileUrlTemplate: String = SurveyThumbnail.DEFAULT_SATELLITE_TILE_URL,
  ): SurveyThumbnail {
    val anchor = SurveyMapAnchor.forSurvey(surveyId)
    val draftRowGeometriesById = mutableMapOf<String, List<LatLng>>()
    draft.datasets
      .filter { it.kind == DatasetKind.MAP_LAYER }
      .forEach { dataset ->
        dataset.rows.forEach { row ->
          if (row.geometry.isNotEmpty()) {
            val entityId = SurveyEditorDerivation.entityIdOf(dataset, row, surveyId)
            draftRowGeometriesById[entityId] = row.geometry
          }
        }
      }

    val features =
      if (entities.isNotEmpty()) {
        extractFeaturesFromRuntime(
            mapLayers = mapLayers,
            entities = entities,
            customGeometriesById = draftRowGeometriesById,
          )
          .ifEmpty { extractFeaturesFromDraft(draft) }
      } else {
        extractFeaturesFromDraft(draft)
      }

    return buildThumbnail(
      anchor = anchor,
      surveyArea = draft.details.surveyArea,
      features = features,
      tileUrlTemplate = tileUrlTemplate,
    )
  }

  /**
   * Generates a [SurveyThumbnail] from runtime survey collections ([surveyArea], [mapLayers], and
   * [entities]).
   */
  fun fromRuntime(
    surveyId: String,
    surveyArea: SurveyArea?,
    mapLayers: List<MapLayerItem>,
    entities: List<GeospatialEntityItem>,
    tileUrlTemplate: String = SurveyThumbnail.DEFAULT_SATELLITE_TILE_URL,
  ): SurveyThumbnail {
    val anchor = SurveyMapAnchor.forSurvey(surveyId)
    val features =
      extractFeaturesFromRuntime(
        mapLayers = mapLayers,
        entities = entities,
        customGeometriesById = emptyMap(),
      )
    return buildThumbnail(
      anchor = anchor,
      surveyArea = surveyArea,
      features = features,
      tileUrlTemplate = tileUrlTemplate,
    )
  }

  /**
   * Generates a [SurveyThumbnail] from a catalog overview's [surveyArea] and pre-extracted
   * [features] before full entity datasets are downloaded.
   */
  fun fromOverviewFeatures(
    surveyId: String,
    surveyArea: SurveyArea?,
    features: List<SurveyThumbnailFeature>,
    tileUrlTemplate: String = SurveyThumbnail.DEFAULT_SATELLITE_TILE_URL,
  ): SurveyThumbnail {
    val anchor = SurveyMapAnchor.forSurvey(surveyId)
    return buildThumbnail(
      anchor = anchor,
      surveyArea = surveyArea,
      features = features.sampleEvenly(MAX_THUMBNAIL_FEATURES),
      tileUrlTemplate = tileUrlTemplate,
    )
  }

  /**
   * Refreshes the map features on an [existing] [SurveyThumbnail] when runtime [entities] change
   * (for example after field form submissions or random site generation), preserving any survey
   * area already stored on [existing].
   */
  fun updateFeatures(
    existing: SurveyThumbnail,
    surveyId: String,
    mapLayers: List<MapLayerItem>,
    entities: List<GeospatialEntityItem>,
  ): SurveyThumbnail {
    val preservedArea =
      if (existing.areaParts.isNotEmpty() || existing.areaName.isNotBlank()) {
        SurveyArea(
          name = existing.areaName,
          center = existing.center,
          zoom = existing.zoom,
          parts = existing.areaParts,
        )
      } else {
        null
      }
    return fromRuntime(
      surveyId = surveyId,
      surveyArea = preservedArea,
      mapLayers = mapLayers,
      entities = entities,
      tileUrlTemplate = existing.tileUrlTemplate,
    )
  }

  private fun extractFeaturesFromDraft(draft: SurveyEditorDraft): List<SurveyThumbnailFeature> {
    val allMapDatasets = draft.datasets.filter { it.kind == DatasetKind.MAP_LAYER }
    val datasetsToUse =
      allMapDatasets.filter { it.style.visibleByDefault }.ifEmpty { allMapDatasets }
    return datasetsToUse
      .flatMap { dataset ->
        val layerColor = resolveLayerColorHex(dataset)
        dataset.rows.mapNotNull { row -> draftRowFeature(dataset, row, layerColor) }
      }
      .sampleEvenly(MAX_THUMBNAIL_FEATURES)
  }

  private fun resolveLayerColorHex(dataset: EntityDataset): Long =
    0xFF000000L or
      ((parseHexColor(dataset.style.colorHex) ?: DEFAULT_LAYER_COLOR_HEX) and 0xFFFFFFL)

  private fun draftRowFeature(
    dataset: EntityDataset,
    row: EntityRow,
    layerColor: Long,
  ): SurveyThumbnailFeature? {
    val validVertices =
      when (dataset.geometryType) {
        GeometryType.POLYGON -> row.geometry.takeIf { it.size >= 3 }
        GeometryType.LINE_STRING -> row.geometry.takeIf { it.size >= 2 }
        GeometryType.POINT -> row.geometry.firstOrNull()?.let(::listOf)
      } ?: return null
    return SurveyThumbnailFeature(
      id = SurveyEditorDerivation.entityIdOf(dataset, row),
      type = dataset.geometryType,
      vertices = validVertices,
      colorHex = layerColor,
    )
  }

  private fun extractFeaturesFromRuntime(
    mapLayers: List<MapLayerItem>,
    entities: List<GeospatialEntityItem>,
    customGeometriesById: Map<String, List<LatLng>>,
  ): List<SurveyThumbnailFeature> {
    val layersById = mapLayers.associateBy { it.id }
    val visibleLayerIds = mapLayers.filter { it.isVisible }.map { it.id }.toSet()
    val filteredEntities = entities.filter {
      visibleLayerIds.isEmpty() || it.layerId in visibleLayerIds
    }
    val sourceEntities = filteredEntities.ifEmpty { entities }

    return sourceEntities
      .flatMap { entity -> runtimeEntityFeatures(entity, layersById, customGeometriesById) }
      .sampleEvenly(MAX_THUMBNAIL_FEATURES)
  }

  private fun runtimeEntityFeatures(
    entity: GeospatialEntityItem,
    layersById: Map<String, MapLayerItem>,
    customGeometriesById: Map<String, List<LatLng>>,
  ): Sequence<SurveyThumbnailFeature> {
    val geometry = entity.geometry ?: return emptySequence()
    val outlines =
      customGeometriesById[entity.id]?.takeIf { it.isNotEmpty() }?.let(::listOf)
        ?: geometry.parts.map { it.outline }
    val colorHex = entity.mapColorHex(layersById[entity.layerId])
    return outlines.asSequence().map { vertices ->
      SurveyThumbnailFeature(
        id = entity.id,
        type = geometry.type,
        vertices = vertices,
        colorHex = colorHex,
      )
    }
  }

  /**
   * Frames the thumbnail around in-area map [features] (with [FEATURE_BOUNDS_PADDING_FRACTION] and
   * [MIN_FEATURE_FRAME_SPAN_DEG]) when present so plots, lines, and points render at a legible
   * neighborhood zoom. Filters [features] against [surveyArea] bounds first so cross-region
   * placeholder entities never distort another survey's viewport, and falls back to [surveyArea]
   * bounds or [anchor] when no in-area features exist.
   */
  private data class FramedViewport(
    val areaParts: List<List<LatLng>>,
    val bounds: LngLatBounds,
    val center: LatLng,
    val zoom: Double,
    val features: List<SurveyThumbnailFeature>,
  )

  private fun buildThumbnail(
    anchor: SurveyMapAnchor,
    surveyArea: SurveyArea?,
    features: List<SurveyThumbnailFeature>,
    tileUrlTemplate: String,
  ): SurveyThumbnail {
    val explicitParts =
      surveyArea
        ?.parts
        ?.map(::stripClosingVertex)
        ?.let { SurveyAreaGeometry.displayParts(it, maxVerticesPerPart = MAX_AREA_RING_VERTICES) }
        ?.filter { it.size >= 3 }
        .orEmpty()

    val framed =
      if (surveyArea != null) {
        frameWithSurveyArea(surveyArea, explicitParts, features)
      } else {
        frameWithoutSurveyArea(anchor, features)
      }

    val placeLabels =
      resolvePlaceLabels(
        anchor = anchor,
        surveyArea = surveyArea,
        bounds = framed.bounds,
        center = framed.center,
      )

    return SurveyThumbnail(
      areaName = surveyArea?.name?.trim().orEmpty(),
      areaParts = framed.areaParts,
      features = framed.features,
      placeLabels = placeLabels,
      center = framed.center,
      bounds = framed.bounds,
      zoom = framed.zoom,
      tileUrlTemplate = tileUrlTemplate,
    )
  }

  private fun frameWithSurveyArea(
    surveyArea: SurveyArea,
    explicitParts: List<List<LatLng>>,
    features: List<SurveyThumbnailFeature>,
  ): FramedViewport {
    val effectiveZoom =
      (if (surveyArea.zoom.isFinite() && surveyArea.zoom > 0.0) surveyArea.zoom
        else DEFAULT_SURVEY_AREA_ZOOM)
        .coerceIn(2.0, 18.0)
    val areaBounds =
      if (explicitParts.isNotEmpty()) {
        rectangularBoundsOf(
          points = explicitParts.flatten(),
          paddingFraction = BOUNDS_PADDING_FRACTION,
          minSpanDeg = MIN_BOUNDS_SPAN_DEG,
        )
      } else {
        boundsAroundCenterAndZoom(surveyArea.center, effectiveZoom)
      }
    val inAreaFeatures = filterFeaturesInBounds(features, areaBounds)
    if (inAreaFeatures.isNotEmpty()) {
      val bounds =
        rectangularBoundsOf(
          points = inAreaFeatures.flatMap { it.vertices },
          paddingFraction = FEATURE_BOUNDS_PADDING_FRACTION,
          minSpanDeg = MIN_FEATURE_FRAME_SPAN_DEG,
        )
      return FramedViewport(
        areaParts = explicitParts,
        bounds = bounds,
        center = roundedCenterOf(bounds),
        zoom = WebMercatorThumbnailProjection.continuousZoomForBounds(bounds),
        features = inAreaFeatures,
      )
    }
    val center =
      if (explicitParts.isNotEmpty()) {
        roundedCenterOf(areaBounds)
      } else {
        LatLng(
          latitude =
            surveyArea.center.latitude.coerceIn(-MAX_THUMBNAIL_LAT, MAX_THUMBNAIL_LAT).roundTo(6),
          longitude = surveyArea.center.longitude.coerceIn(-180.0, 180.0).roundTo(6),
        )
      }
    val zoom =
      if (explicitParts.isNotEmpty()) {
        WebMercatorThumbnailProjection.continuousZoomForBounds(areaBounds)
      } else {
        (effectiveZoom * 100.0).roundToInt() / 100.0
      }
    return FramedViewport(
      areaParts = explicitParts,
      bounds = areaBounds,
      center = center,
      zoom = zoom,
      features = emptyList(),
    )
  }

  private fun frameWithoutSurveyArea(
    anchor: SurveyMapAnchor,
    features: List<SurveyThumbnailFeature>,
  ): FramedViewport {
    val featureVertices = features.flatMap { it.vertices }
    val bounds =
      if (featureVertices.isNotEmpty()) {
        rectangularBoundsOf(
          points = featureVertices,
          paddingFraction = FEATURE_BOUNDS_PADDING_FRACTION,
          minSpanDeg = MIN_FEATURE_FRAME_SPAN_DEG,
        )
      } else {
        rectangularBoundsOf(
          points = listOf(anchor.toLatLng(0.05, 0.14), anchor.toLatLng(0.95, 0.88)),
          paddingFraction = BOUNDS_PADDING_FRACTION,
          minSpanDeg = MIN_BOUNDS_SPAN_DEG,
        )
      }
    return FramedViewport(
      areaParts = emptyList(),
      bounds = bounds,
      center = roundedCenterOf(bounds),
      zoom = WebMercatorThumbnailProjection.continuousZoomForBounds(bounds),
      features = if (featureVertices.isNotEmpty()) features else emptyList(),
    )
  }

  private fun filterFeaturesInBounds(
    features: List<SurveyThumbnailFeature>,
    bounds: LngLatBounds,
  ): List<SurveyThumbnailFeature> = features.filter { feature ->
    feature.vertices.any { vertex -> vertex in bounds }
  }

  private fun rectangularBoundsOf(
    points: List<LatLng>,
    paddingFraction: Double,
    minSpanDeg: Double = MIN_BOUNDS_SPAN_DEG,
  ): LngLatBounds {
    val rawMinLat = points.minOf { it.latitude }
    val rawMaxLat = points.maxOf { it.latitude }
    val rawMinLng = points.minOf { it.longitude }
    val rawMaxLng = points.maxOf { it.longitude }

    val centerLat = (rawMinLat + rawMaxLat) / 2.0
    val centerLng = (rawMinLng + rawMaxLng) / 2.0
    val latSpan = max(rawMaxLat - rawMinLat, minSpanDeg)
    val lngSpan = max(rawMaxLng - rawMinLng, minSpanDeg)
    val halfLat = latSpan * (0.5 + paddingFraction)
    val halfLng = lngSpan * (0.5 + paddingFraction)

    return sanitizeThumbnailBounds(
      LngLatBounds(
        west = centerLng - halfLng,
        south = centerLat - halfLat,
        east = centerLng + halfLng,
        north = centerLat + halfLat,
      )
    )
  }

  private fun boundsAroundCenterAndZoom(center: LatLng, zoom: Double): LngLatBounds {
    val clampedLat = center.latitude.coerceIn(-MAX_THUMBNAIL_LAT, MAX_THUMBNAIL_LAT)
    val clampedLng = center.longitude.coerceIn(-180.0, 180.0)
    val lngSpan = max(450.0 / 2.0.pow(zoom), MIN_BOUNDS_SPAN_DEG)
    val cosLat = cos(clampedLat * PI / 180.0).coerceAtLeast(0.2)
    val latSpan = max(lngSpan * HERO_ASPECT_HEIGHT_OVER_WIDTH * cosLat, MIN_BOUNDS_SPAN_DEG)
    return sanitizeThumbnailBounds(
      LngLatBounds(
        west = clampedLng - lngSpan / 2.0,
        south = clampedLat - latSpan / 2.0,
        east = clampedLng + lngSpan / 2.0,
        north = clampedLat + latSpan / 2.0,
      )
    )
  }

  private fun roundedCenterOf(bounds: LngLatBounds): LatLng =
    LatLng(
      latitude = bounds.center.latitude.coerceIn(-MAX_THUMBNAIL_LAT, MAX_THUMBNAIL_LAT).roundTo(6),
      longitude = bounds.center.longitude.coerceIn(-180.0, 180.0).roundTo(6),
    )

  /**
   * Resolves 1–2 concise place labels (`mapbox.places` gazetteer + survey area name) inside
   * [bounds] for rendering on the offline Canvas fallback.
   */
  internal fun resolvePlaceLabels(
    anchor: SurveyMapAnchor,
    surveyArea: SurveyArea?,
    bounds: LngLatBounds,
    center: LatLng,
  ): List<SurveyThumbnailPlaceLabel> {
    val inBounds = MAPBOX_GAZETTEER_PLACES.filter { place -> place.position in bounds }
    val chosen = mutableListOf<SurveyThumbnailPlaceLabel>()
    val areaShortName = surveyArea?.name?.substringBefore(',')?.trim()?.takeIf { it.isNotBlank() }
    if (areaShortName != null) {
      val matchingGazetteer = inBounds.firstOrNull {
        areaShortName.contains(it.name, ignoreCase = true) ||
          it.name.contains(areaShortName, ignoreCase = true)
      }
      if (matchingGazetteer != null) {
        chosen.add(matchingGazetteer)
      } else {
        val labelPos = if (surveyArea.center in bounds) surveyArea.center else center
        chosen.add(SurveyThumbnailPlaceLabel(name = areaShortName, position = labelPos))
      }
    }

    for (candidate in inBounds) {
      if (chosen.size >= MAX_PLACE_LABELS) break
      if (chosen.none { it.name.equals(candidate.name, ignoreCase = true) }) {
        chosen.add(candidate)
      }
    }

    if (chosen.isEmpty()) {
      val anchorName =
        anchor.label
          .substringBefore(" 0.")
          .substringBefore(" 1")
          .substringBefore(" 2")
          .substringBefore(" 3")
          .substringBefore(" 9")
          .trim()
          .ifBlank { "Survey Area" }
      chosen.add(SurveyThumbnailPlaceLabel(name = anchorName, position = center))
    }
    return chosen.take(MAX_PLACE_LABELS)
  }
}

private fun stripClosingVertex(ring: List<LatLng>): List<LatLng> =
  if (ring.size >= 2 && ring.first() == ring.last()) ring.dropLast(1) else ring

/**
 * Clamps [raw] into Mapbox Static Images bounds (`[-180, 180]` × `[-85, 85]`) and guarantees `west
 * < east` and `south < north` with at least [SurveyThumbnailGenerator.MIN_BOUNDS_SPAN_DEG].
 */
fun sanitizeThumbnailBounds(raw: LngLatBounds): LngLatBounds {
  val minSpan = SurveyThumbnailGenerator.MIN_BOUNDS_SPAN_DEG
  val maxLat = SurveyThumbnailGenerator.MAX_THUMBNAIL_LAT
  val (west, east) =
    sanitizeAxisRange(raw.west, raw.east, minVal = -180.0, maxVal = 180.0, minSpan = minSpan)
  val (south, north) =
    sanitizeAxisRange(raw.south, raw.north, minVal = -maxLat, maxVal = maxLat, minSpan = minSpan)
  return LngLatBounds(
    west = west.roundTo(6),
    south = south.roundTo(6),
    east = east.roundTo(6),
    north = north.roundTo(6),
  )
}

private fun sanitizeAxisRange(
  rawLo: Double,
  rawHi: Double,
  minVal: Double,
  maxVal: Double,
  minSpan: Double,
): Pair<Double, Double> {
  val finiteLo = if (rawLo.isFinite()) rawLo else 0.0
  val finiteHi = if (rawHi.isFinite()) rawHi else 0.0
  val clampedLo = finiteLo.coerceIn(minVal, maxVal)
  val clampedHi = finiteHi.coerceIn(minVal, maxVal)
  var lo = if (clampedLo <= clampedHi) clampedLo else clampedHi
  var hi = if (clampedLo <= clampedHi) clampedHi else clampedLo
  if (hi - lo < minSpan) {
    val mid = (lo + hi) / 2.0
    lo = mid - minSpan / 2.0
    hi = mid + minSpan / 2.0
    if (lo < minVal) {
      lo = minVal
      hi = (minVal + minSpan).coerceAtMost(maxVal)
    } else if (hi > maxVal) {
      hi = maxVal
      lo = (maxVal - minSpan).coerceAtLeast(minVal)
    }
  }
  return lo to hi
}

/**
 * Returns at most [maxCount] elements sampled evenly across this list (always including the first
 * and last elements when [maxCount] `>= 2`) so spatial distributions and bounding boxes are
 * preserved when subsampling large datasets.
 */
fun <T> List<T>.sampleEvenly(maxCount: Int): List<T> {
  if (maxCount <= 0) return emptyList()
  if (size <= maxCount) return this
  if (maxCount == 1) return listOf(first())
  val lastIndex = size - 1
  val step = lastIndex.toDouble() / (maxCount - 1).toDouble()
  return List(maxCount) { i -> this[(i * step).roundToInt().coerceIn(0, lastIndex)] }
}
