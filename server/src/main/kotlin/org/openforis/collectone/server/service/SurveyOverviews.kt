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
package org.openforis.collectone.server.service

import com.squareup.wire.Instant
import org.openforis.collectone.core.geo.GeometryProtos
import org.openforis.collectone.core.geo.io.GeoGeometry
import org.openforis.collectone.core.geo.io.GeoJsonReader
import org.openforis.collectone.core.mutation.SurveyMutations
import org.openforis.collectone.proto.common.Geometry
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.survey.EntityType
import org.openforis.collectone.proto.survey.PeerDataVisibility
import org.openforis.collectone.proto.survey.Role
import org.openforis.collectone.proto.survey.SharingPolicy
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyOverview
import org.openforis.collectone.proto.survey.SurveyState
import org.openforis.collectone.proto.survey.SurveyThumbnailFeature
import org.openforis.collectone.server.data.CollectOneStoreReader

private val instantComparator =
  Comparator<Instant?> { a, b ->
    when {
      a == null && b == null -> 0
      a == null -> -1
      b == null -> 1
      a.epochSecond != b.epochSecond -> a.epochSecond.compareTo(b.epochSecond)
      else -> a.nano.compareTo(b.nano)
    }
  }

/**
 * Builds the catalog overview of [surveyDef]. Its `commit_timestamp` is the later of the survey's
 * and [acl]'s, so access changes also reach `ListSurveyOverviews` delta polls. A trashed survey's
 * overview is a tombstone (`state == DELETED`) carrying `trash_time`, so lists drop it.
 */
internal fun CollectOneStoreReader.overviewOf(surveyDef: SurveyDef): SurveyOverview {
  val acl = acl(surveyDef.survey_id)
  val workingDef = workingCopy(surveyDef.survey_id)
  val effectiveFeatureDef =
    if (
      surveyDef.entity_datasets.isEmpty() &&
        workingDef != null &&
        workingDef.entity_datasets.isNotEmpty()
    ) {
      workingDef
    } else {
      surveyDef
    }
  val liveEntities = entities(surveyDef.survey_id, includeDeleted = false)
  val liveGeoCount = liveEntities.count(GeometryProtos::hasGeometry)
  val datasetGeoCount =
    effectiveFeatureDef.entity_datasets
      .filter { it.type == EntityType.GEOSPATIAL }
      .sumOf { it.rows.size }
  val resolvedEntityCount = maxOf(surveyDef.entity_count, liveGeoCount, datasetGeoCount)
  return SurveyOverview(
    survey_id = surveyDef.survey_id,
    title = surveyDef.title,
    description = surveyDef.description,
    organization_id = surveyDef.organization_id,
    owner_id = surveyDef.owner_id,
    state = if (surveyDef.trash_time != null) SurveyState.DELETED else surveyDef.state,
    trash_time = surveyDef.trash_time,
    version = surveyDef.version,
    saved_revision_number = surveyDef.saved_revision_number,
    location_label = surveyDef.location_label,
    is_downloaded = surveyDef.is_downloaded,
    thumbnail_theme = surveyDef.thumbnail_theme,
    entity_count = resolvedEntityCount,
    survey_area = surveyDef.map_config?.survey_area ?: workingDef?.map_config?.survey_area,
    outcome = surveyDef.outcome,
    closed_at = surveyDef.closed_at,
    commit_timestamp =
      listOfNotNull(surveyDef.commit_timestamp, acl?.commit_timestamp)
        .maxWithOrNull(instantComparator),
    record_version = maxOf(surveyDef.record_version, acl?.record_version ?: 0L),
    has_working_copy = workingDef != null,
    sharing_policy = acl?.sharing_policy ?: SharingPolicy.SHARING_POLICY_UNSPECIFIED,
    peer_data_visibility =
      acl?.peer_data_visibility ?: PeerDataVisibility.PEER_DATA_VISIBILITY_UNSPECIFIED,
    collector_consent_required = acl?.collector_consent_required ?: false,
    collector_consent_text = acl?.collector_consent_text.orEmpty(),
    default_role =
      acl?.default_role?.takeIf { it in SurveyMutations.SHARING_ROLES } ?: Role.DATA_COLLECTOR,
    quota_limits = surveyDef.quota_limits,
    thumbnail_features =
      if (surveyDef.trash_time != null) {
        emptyList()
      } else {
        thumbnailFeaturesOf(effectiveFeatureDef, liveEntities)
      },
  )
}

private fun thumbnailFeaturesOf(
  surveyDef: SurveyDef,
  liveEntities: List<EntityRecord>,
): List<SurveyThumbnailFeature> {
  val layers = surveyDef.map_config?.layers.orEmpty()
  val layersById = layers.associateBy { it.id }
  val layersByDatasetId =
    layers
      .mapNotNull { layer ->
        layer.entity_dataset_id?.takeIf { it.isNotBlank() }?.let { it to layer }
      }
      .toMap()
  val visibleLayerIds = layers.filter { it.visible_by_default }.map { it.id }.toSet()
  val visibleDatasetIds =
    layers
      .filter { it.visible_by_default }
      .mapNotNull { it.entity_dataset_id?.takeIf(String::isNotBlank) }
      .toSet()

  if (liveEntities.isEmpty()) {
    return thumbnailFeaturesFromDatasets(
      surveyDef = surveyDef,
      layersById = layersById,
      layersByDatasetId = layersByDatasetId,
      visibleLayerIds = visibleLayerIds,
      visibleDatasetIds = visibleDatasetIds,
    )
  }

  val sourceEntities =
    if (visibleLayerIds.isEmpty() && visibleDatasetIds.isEmpty()) {
      liveEntities
    } else {
      liveEntities
        .filter { entity ->
          entity.layer_id in visibleLayerIds ||
            (entity.dataset_id.isNotBlank() && entity.dataset_id in visibleDatasetIds)
        }
        .ifEmpty { liveEntities }
    }

  return sourceEntities
    .mapNotNull { entity ->
      val geometry = GeometryProtos.of(entity) ?: return@mapNotNull null
      val layer = layersById[entity.layer_id] ?: layersByDatasetId[entity.dataset_id]
      val resolvedColor =
        parseCssHexColor(layer?.default_style?.color)
          ?: entity.color_hex.takeIf { it != 0L }
          ?: SurveyServiceImpl.DEFAULT_THUMBNAIL_COLOR_HEX
      SurveyThumbnailFeature(
        entity_id = entity.entity_id,
        geometry = geometry,
        color_hex = 0xFF000000L or (resolvedColor and 0xFFFFFFL),
      )
    }
    .sampleEvenly(SurveyServiceImpl.MAX_OVERVIEW_THUMBNAIL_FEATURES)
}

private fun thumbnailFeaturesFromDatasets(
  surveyDef: SurveyDef,
  layersById: Map<String, org.openforis.collectone.proto.survey.LayerDef>,
  layersByDatasetId: Map<String, org.openforis.collectone.proto.survey.LayerDef>,
  visibleLayerIds: Set<String>,
  visibleDatasetIds: Set<String>,
): List<SurveyThumbnailFeature> {
  val geoDatasets =
    surveyDef.entity_datasets.filter {
      it.type == EntityType.GEOSPATIAL && it.rows.isNotEmpty()
    }
  if (geoDatasets.isEmpty()) return emptyList()
  val sourceDatasets =
    if (visibleLayerIds.isEmpty() && visibleDatasetIds.isEmpty()) {
      geoDatasets
    } else {
      geoDatasets
        .filter { ds -> ds.id in visibleDatasetIds || ds.id in visibleLayerIds }
        .ifEmpty { geoDatasets }
    }
  val candidateRows = sourceDatasets.flatMap { dataset ->
    val layer = layersByDatasetId[dataset.id] ?: layersById[dataset.id]
    val resolvedColor =
      parseCssHexColor(layer?.default_style?.color)
        ?: parseCssHexColor(dataset.default_style?.color)
        ?: SurveyServiceImpl.DEFAULT_THUMBNAIL_COLOR_HEX
    val opaqueColor = 0xFF000000L or (resolvedColor and 0xFFFFFFL)
    dataset.rows.mapIndexedNotNull { index, row ->
      val entityId = row.row_key.ifBlank { "${dataset.id}_$index" }
      val rowGeom = row.geometry?.takeIf { GeometryProtos.typeOf(it) != null }
      if (rowGeom != null) {
        SurveyThumbnailFeature(
          entity_id = entityId,
          geometry = rowGeom,
          color_hex = opaqueColor,
        )
      } else {
        val geoJson =
          row.values["geometry"]?.takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
        val parsed =
          GeoJsonReader.read(geoJson).features.firstOrNull()?.geometry
            ?: return@mapIndexedNotNull null
        SurveyThumbnailFeature(
          entity_id = entityId,
          geometry = parsed.toProtoGeometry(),
          color_hex = opaqueColor,
        )
      }
    }
  }
  return candidateRows.sampleEvenly(SurveyServiceImpl.MAX_OVERVIEW_THUMBNAIL_FEATURES)
}

private fun GeoGeometry.toProtoGeometry(): Geometry =
  when (this) {
    is GeoGeometry.Point -> GeometryProtos.point(latitude = coord.lat, longitude = coord.lng)
    is GeoGeometry.LineString ->
      GeometryProtos.lineString(coords.map { GeometryProtos.position(it.lat, it.lng) })
    is GeoGeometry.Polygon ->
      GeometryProtos.polygon(listOf(ring.map { GeometryProtos.position(it.lat, it.lng) }))
  }

private fun <T> List<T>.sampleEvenly(maxCount: Int): List<T> {
  if (maxCount <= 0) return emptyList()
  if (size <= maxCount) return this
  if (maxCount == 1) return listOf(first())
  return List(maxCount) { index ->
    val sourceIndex = ((index.toLong() * (size - 1)) / (maxCount - 1)).toInt()
    this[sourceIndex]
  }
}

private fun parseCssHexColor(raw: String?): Long? {
  val hex = raw?.trim()?.removePrefix("#")?.takeIf { it.length == 6 || it.length == 8 }
  val parsed = hex?.toLongOrNull(16) ?: return null
  return 0xFF000000L or (parsed and 0xFFFFFFL)
}
