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

import org.openforis.collectone.v2.map.Geometry

/**
 * Represents a Collect One Geospatial Entity (`EntityRecord` in an `EntityDatasetDef` with
 * `EntityType.GEOSPATIAL`) displayed on the map and in the searchable list view.
 */
data class GeospatialEntityItem(
  val id: String,
  val label: String,
  val datasetId: String,
  val datasetName: String,
  val layerId: String,
  val geoId: String,
  /**
   * The feature's geometry in WGS 84 (`EntityRecord.geometry`), or `null` for a record without one
   * (a row of a Data table). Its type and coordinates are shown as derived, translated text.
   */
  val geometry: Geometry?,
  val areaHectares: Double,
  val perimeterMeters: Int,
  val colorHex: Long,
  val properties: Map<String, String>,
  val submissions: List<SubmissionPreviewItem>,
  /**
   * The survey author's singular noun for this feature's type (`EntityRecord.singular_type_label`,
   * e.g. `"Coffee Parcel"`), or blank when the author gave none; the UI then uses a generic noun in
   * the user's language.
   */
  val typeNoun: String = "",
  val syncStatus: SyncStatus = deriveEntitySyncStatus(submissions),
  val isFieldCreated: Boolean = false,
  val isGenerated: Boolean = false,
) {
  val isUploading: Boolean
    get() = syncStatus == SyncStatus.UPLOADING

  val isSynced: Boolean
    get() = syncStatus == SyncStatus.SYNCED

  val isFailed: Boolean
    get() = syncStatus == SyncStatus.FAILED

  /**
   * True while [geoId] is a locally computed candidate rather than the GeoID assigned by the
   * AgStack Asset Registry. A field's registered GeoID depends on what the registry already holds
   * (its level-13 hash, or the level-20 hash when that is taken), so it is only confirmed once the
   * record has synced.
   */
  val isGeoIdPendingSync: Boolean
    get() = !isSynced

  /** Total number of recorded form submissions linked to this map feature (`1:N`). */
  val submissionCount: Int
    get() = submissions.size

  /**
   * Display title for this entity header and list row, with trailing coordinate suffixes (such as
   * `" • -0.4182°, 36.9491°"`) omitted so coordinates appear only in the Details section.
   */
  val displayTitle: String
    get() = label.replace(Regex("""\s*•\s*-?\d+\.\d+°.*$"""), "").trim().ifEmpty { label }

  /**
   * Raw `simplestyle-spec` marker symbol (`properties["marker-symbol"]`), or `""` when no marker
   * symbol is configured on this entity.
   */
  val rawMarkerSymbol: String
    get() = properties["marker-symbol"]?.trim().orEmpty()

  /** True when this entity has a non-blank `simplestyle-spec` `marker-symbol` configured. */
  val hasMarkerSymbol: Boolean
    get() = rawMarkerSymbol.isNotEmpty()

  /**
   * Per-entity `simplestyle-spec` marker symbol (`properties["marker-symbol"]`), updated via
   * XLSForm `save_to` (`entity_saveto`) across workflow states (e.g. `"○"` -> `"◐"` -> `"✓"`), or
   * `""` when no marker symbol is configured.
   */
  val markerSymbol: String
    get() = rawMarkerSymbol

  /**
   * Per-entity `simplestyle-spec` marker color CSS string (`properties["marker-color"]`), falling
   * back to `stroke`, `fill`, or the layer default [colorHex]. Updated with the workflow status, so
   * it colors the status chip; map features use their layer's color instead ([mapColorHex]).
   */
  val markerColorCss: String
    get() =
      properties["marker-color"]
        ?: properties["stroke"]
        ?: properties["fill"]
        ?: formatHexColorCss(colorHex)

  /** Per-entity `simplestyle-spec` marker color parsed as a Compose ARGB `Long`. */
  val markerColorHex: Long
    get() =
      parseHexColorOrDefault(
        properties["marker-color"] ?: properties["stroke"] ?: properties["fill"],
        colorHex,
      )

  /** Per-entity `simplestyle-spec` stroke color CSS string (`properties["stroke"]`). */
  val strokeColorCss: String
    get() = properties["stroke"] ?: properties["marker-color"] ?: formatHexColorCss(colorHex)

  /** Per-entity `simplestyle-spec` stroke color parsed as a Compose ARGB `Long`. */
  val strokeColorHex: Long
    get() = parseHexColorOrDefault(properties["stroke"] ?: properties["marker-color"], colorHex)

  /** Per-entity `simplestyle-spec` fill color CSS string (`properties["fill"]`). */
  val fillColorCss: String
    get() = properties["fill"] ?: properties["marker-color"] ?: formatHexColorCss(colorHex)

  /** Per-entity `simplestyle-spec` fill color parsed as a Compose ARGB `Long`. */
  val fillColorHex: Long
    get() = parseHexColorOrDefault(properties["fill"] ?: properties["marker-color"], colorHex)

  /**
   * Color this feature is drawn with on the map and in list-row markers: the color of its map
   * [layer] (the layer that owns [layerId]), falling back to the entity's layer default [colorHex]
   * when the layer isn't known. Per-entity `marker-color` / `stroke` / `fill` properties reflect
   * workflow status and are only used by the status chip ([markerColorHex]).
   */
  fun mapColorHex(layer: MapLayerItem?): Long =
    0xFF000000L or ((layer?.takeIf { it.id == layerId }?.colorHex ?: colorHex) and 0xFFFFFFL)

  /**
   * Organizer-defined workflow status label stored in `properties["status"]` (updated via
   * `save_to`), e.g., `"Pending"`, `"In progress"`, or `"Completed"`. Falls back to the label of a
   * canonical [markerSymbol] (`"○"`, `"◐"`, `"✓"`), or `""` when neither is defined.
   */
  val workflowStatus: String
    get() =
      properties["status"]?.trim()?.takeIf { it.isNotEmpty() }
        ?: when (markerSymbol) {
          "✓" -> "Completed"
          "◐" -> "In progress"
          "○" -> "Pending"
          else -> ""
        }

  /**
   * True when this entity has a workflow status to show: a `marker-symbol` or a `status` label.
   * Entities without one show no status chip, balloon, or badge rather than a default.
   */
  val hasWorkflowStatus: Boolean
    get() = hasMarkerSymbol || workflowStatus.isNotEmpty()

  /**
   * True when `marker-symbol` (`"✓"`) or `status` (`"Completed"`) marks the final completed state.
   */
  val isCompleted: Boolean
    get() = markerSymbol == "✓" || workflowStatus.equals("Completed", ignoreCase = true)

  /**
   * True when `marker-symbol` is in the initial empty circle (`"○"`) workflow state. Unrelated to
   * upload state; see `UploadsUiState.pendingUploadEntityIds` for unsynced changes.
   */
  val isNotStarted: Boolean
    get() = markerSymbol == "○"

  /**
   * Compact map marker indicator badge showing the entity's `marker-symbol` (`"○"`, `"◐"`, `"✓"`).
   */
  val mapIndicatorBadge: String
    get() = markerSymbol

  /**
   * Descriptive badge label combining `marker-symbol` and `status` (e.g. `"○ Pending"`, `"◐ In
   * progress"`, or `"✓ Completed"`), or `""` when the entity has no workflow status.
   */
  val mapStatusSummaryBadge: String
    get() = listOf(markerSymbol, workflowStatus).filter { it.isNotEmpty() }.joinToString(" ")

  /**
   * Canonical key used when grouping or filtering entities by workflow status: [workflowStatus]
   * when present, falling back to [markerSymbol], or `""` when the entity has no workflow status.
   */
  val statusFilterKey: String
    get() = workflowStatus.ifEmpty { markerSymbol }

  /**
   * True when [status] is null/blank or matches this entity's workflow status ([statusFilterKey] or
   * [mapStatusSummaryBadge], case-insensitively).
   */
  fun matchesStatusFilter(status: String?): Boolean {
    val target = status?.trim().orEmpty()
    if (target.isEmpty()) return true
    if (!hasWorkflowStatus) return false
    return statusFilterKey.equals(target, ignoreCase = true) ||
      mapStatusSummaryBadge.equals(target, ignoreCase = true)
  }
}

/**
 * Grouping of [GeospatialEntityItem]s under an entity dataset (a [MapLayerItem] or a non-spatial
 * Data table) in the searchable list view, along with that dataset's status filter options and
 * active status filter when the dataset uses workflow status.
 */
data class EntityDatasetFeaturesGroup(
  val layer: MapLayerItem?,
  val datasetName: String,
  val entities: List<GeospatialEntityItem>,
  val datasetId: String = entities.firstOrNull()?.datasetId ?: layer?.datasetId ?: datasetName,
  val isMapLayer: Boolean = layer != null || entities.any { it.hasGeometry },
  val statusFilterOptions: List<EntityStatusFilterOption> = emptyList(),
  val selectedStatusFilter: String? = null,
)

/**
 * The author's type noun of the entity with [entityId] (e.g. `"Coffee Parcel"`), or blank when
 * [entityId] is `null` or unknown or its type has no noun.
 */
fun List<GeospatialEntityItem>.typeNounOf(entityId: String?): String =
  entityId?.let { id -> firstOrNull { it.id == id }?.typeNoun }.orEmpty()

/**
 * Resolves a property [value] of [entity] that references another record in this list (a foreign
 * key holding that record's ID or GeoID), or `null` when the value isn't a reference. Related
 * records are resolved regardless of whether they have geometry.
 */
fun List<GeospatialEntityItem>.relatedEntityForPropertyValue(
  entity: GeospatialEntityItem,
  value: String,
): GeospatialEntityItem? {
  val key = value.trim()
  if (key.isEmpty()) return null
  return firstOrNull {
    it.id != entity.id && (it.id == key || it.geoId.equals(key, ignoreCase = true))
  }
}

/**
 * The entity dataset layers ([LayerSourceType.ENTITY_DATASET]) among [layers] that own at least one
 * of these map features, or an empty list when there are no map features (so the map layers section
 * of the `Layers` sheet is hidden).
 */
fun List<GeospatialEntityItem>.entityDatasetLayersIn(
  layers: List<MapLayerItem>
): List<MapLayerItem> =
  if (isEmpty()) {
    emptyList()
  } else {
    layers.filter { layer ->
      layer.sourceType == LayerSourceType.ENTITY_DATASET && any { it.layerId == layer.id }
    }
  }

/**
 * `simplestyle-spec` presentation keys and the workflow `status`. They drive map styling and the
 * status icon, so they are left out of property listings and the map layer table.
 */
val EntityPresentationPropertyKeys =
  setOf(
    "marker-size",
    "marker-symbol",
    "marker-color",
    "stroke",
    "stroke-opacity",
    "stroke-width",
    "fill",
    "fill-opacity",
    "title",
    "description",
    "status",
  )

/** Organizer-defined properties of the entity, excluding presentation keys. */
val GeospatialEntityItem.displayProperties: List<Pair<String, String>>
  get() = properties.filterKeys { it !in EntityPresentationPropertyKeys }.toList()
