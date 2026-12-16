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
package org.openforis.collectone.app.data.mapper.survey

import com.squareup.wire.Instant
import org.openforis.collectone.app.data.mapper.GeometryMapper
import org.openforis.collectone.app.data.mapper.ProtoOrganizationMapper
import org.openforis.collectone.app.data.mapper.toKotlinInstant
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.domain.model.MapThumbnailTheme
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.editor.isoUtc
import org.openforis.collectone.app.domain.model.outline
import org.openforis.collectone.app.domain.model.thumbnail.SurveyThumbnailFeature
import org.openforis.collectone.app.domain.model.thumbnail.SurveyThumbnailGenerator
import org.openforis.collectone.app.domain.model.thumbnail.sampleEvenly
import org.openforis.collectone.core.mutation.SurveyMutations
import org.openforis.collectone.core.proto.ProtoColors.toArgb
import org.openforis.collectone.core.proto.ProtoColors.toProtoColor
import org.openforis.collectone.map.Geometry
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.proto.survey.EntityType
import org.openforis.collectone.proto.survey.PeerDataVisibility as PeerDataVisibilityProto
import org.openforis.collectone.proto.survey.Role
import org.openforis.collectone.proto.survey.SharingPolicy as SharingPolicyProto
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyOverview
import org.openforis.collectone.proto.survey.SurveyState
import org.openforis.collectone.proto.survey.SurveyThumbnailFeature as SurveyThumbnailFeatureProto

/**
 * Maps a survey's list entry: derives the `SurveyOverview` of a `SurveyDef` (with the features of
 * its thumbnail) and the domain preview of an overview.
 */
object SurveyOverviewMapper {
  private const val DEFAULT_THUMBNAIL_COLOR_ARGB: Long = 0xFF2E7D32L

  /**
   * Builds the catalog overview of [surveyDef]. Its `commit_timestamp` is the later of the survey's
   * and [acl]'s, so access changes also reach `ListSurveyOverviews` delta polls, and its
   * `record_version` is the higher of their record versions.
   */
  fun surveyOverviewFromDef(
    surveyDef: SurveyDef,
    acl: SurveyAcl? = null,
    hasWorkingCopy: Boolean = false,
    mapLayers: List<MapLayerItem> = emptyList(),
    entities: List<GeospatialEntityItem> = emptyList(),
  ): SurveyOverview {
    val geoEntitiesCount = entities.count { it.geometry != null }
    val geospatialRowsCount =
      surveyDef.entity_datasets
        .filter { it.type == EntityType.ENTITY_TYPE_GEOSPATIAL }
        .sumOf { it.rows.size }
    val resolvedEntityCount =
      when {
        surveyDef.entity_count > 0 -> surveyDef.entity_count
        geoEntitiesCount > 0 -> geoEntitiesCount
        else -> geospatialRowsCount
      }
    return SurveyOverview(
      survey_id = surveyDef.survey_id,
      title = surveyDef.title,
      description = surveyDef.description,
      organization_id = surveyDef.organization_id,
      owner_id = surveyDef.owner_id,
      // A trashed survey's overview is a tombstone, matching the server's survey list.
      state =
        if (surveyDef.trash_time != null) SurveyState.SURVEY_STATE_DELETED else surveyDef.state,
      trash_time = surveyDef.trash_time,
      version = surveyDef.version,
      saved_revision_number = surveyDef.saved_revision_number,
      location_label = surveyDef.location_label,
      is_downloaded = surveyDef.is_downloaded,
      thumbnail_theme = surveyDef.thumbnail_theme,
      entity_count = resolvedEntityCount,
      survey_area = surveyDef.map_config?.survey_area,
      outcome = surveyDef.outcome,
      closed_at = surveyDef.closed_at,
      commit_timestamp = latestOf(surveyDef.commit_timestamp, acl?.commit_timestamp),
      record_version = maxOf(surveyDef.record_version, acl?.record_version ?: 0L),
      has_working_copy = hasWorkingCopy,
      sharing_policy = acl?.sharing_policy ?: SharingPolicyProto.SHARING_POLICY_UNSPECIFIED,
      peer_data_visibility =
        acl?.peer_data_visibility ?: PeerDataVisibilityProto.PEER_DATA_VISIBILITY_UNSPECIFIED,
      collector_consent_required = acl?.collector_consent_required ?: false,
      collector_consent_text = acl?.collector_consent_text.orEmpty(),
      default_role =
        acl?.default_role?.takeIf { it in SurveyMutations.SHARING_ROLES } ?: Role.ROLE_VIEWER,
      quota_limits = surveyDef.quota_limits,
      thumbnail_features =
        if (surveyDef.trash_time != null) {
          emptyList()
        } else {
          thumbnailFeaturesToProto(surveyDef, mapLayers, entities)
        },
    )
  }

  private fun thumbnailFeaturesToProto(
    surveyDef: SurveyDef,
    mapLayers: List<MapLayerItem>,
    entities: List<GeospatialEntityItem>,
  ): List<SurveyThumbnailFeatureProto> {
    val effectiveLayers = mapLayers.ifEmpty { ProtoSurveyMapper.mapLayersFromProto(surveyDef) }
    val layersById = effectiveLayers.associateBy { it.id }
    val layersByDatasetId =
      effectiveLayers
        .mapNotNull { layer ->
          layer.datasetId?.takeIf { it.isNotBlank() }?.let { it to layer }
        }
        .toMap()

    if (entities.isEmpty()) {
      return datasetThumbnailFeaturesToProto(surveyDef, layersByDatasetId)
    }

    val sourceEntities = selectThumbnailSourceEntities(entities, effectiveLayers)
    return sourceEntities
      .mapNotNull { entity ->
        val geometry = entity.geometry ?: return@mapNotNull null
        val layer = layersById[entity.layerId] ?: layersByDatasetId[entity.datasetId]
        val rawColor =
          layer?.colorArgb ?: entity.colorArgb.takeIf { it != 0L } ?: DEFAULT_THUMBNAIL_COLOR_ARGB
        SurveyThumbnailFeatureProto(
          entity_id = entity.id,
          geometry = GeometryMapper.toProto(geometry),
          color = (0xFF000000L or (rawColor and 0xFFFFFFL)).toProtoColor(),
        )
      }
      .sampleEvenly(SurveyThumbnailGenerator.MAX_THUMBNAIL_FEATURES)
  }

  private fun datasetThumbnailFeaturesToProto(
    surveyDef: SurveyDef,
    layersByDatasetId: Map<String, MapLayerItem>,
  ): List<SurveyThumbnailFeatureProto> =
    surveyDef.entity_datasets
      .filter { it.type == EntityType.ENTITY_TYPE_GEOSPATIAL }
      .flatMap { ds ->
        val mappedDs = SurveyDatasetMapper.entityDatasetFromProto(ds)
        val layer = layersByDatasetId[ds.id]
        val rawColor =
          layer?.colorArgb ?: ds.default_style?.color?.toArgb() ?: DEFAULT_THUMBNAIL_COLOR_ARGB
        val colorArgb = 0xFF000000L or (rawColor and 0xFFFFFFL)
        val geomType = mappedDs.geometryType
        mappedDs.rows.mapNotNull { row ->
          val geom =
            when (geomType) {
              GeometryType.POLYGON ->
                row.geometry.takeIf { it.size >= 3 }?.let { Geometry.Polygon(listOf(it)) }
              GeometryType.LINE_STRING ->
                row.geometry.takeIf { it.size >= 2 }?.let { Geometry.LineString(it) }
              GeometryType.POINT -> row.geometry.firstOrNull()?.let { Geometry.Point(it) }
            } ?: return@mapNotNull null
          SurveyThumbnailFeatureProto(
            entity_id = row.key,
            geometry = GeometryMapper.toProto(geom),
            color = colorArgb.toProtoColor(),
          )
        }
      }
      .sampleEvenly(SurveyThumbnailGenerator.MAX_THUMBNAIL_FEATURES)

  private fun selectThumbnailSourceEntities(
    entities: List<GeospatialEntityItem>,
    effectiveLayers: List<MapLayerItem>,
  ): List<GeospatialEntityItem> {
    val visibleLayerIds = effectiveLayers.filter { it.isVisible }.map { it.id }.toSet()
    val visibleDatasetIds =
      effectiveLayers
        .filter { it.isVisible }
        .mapNotNull { it.datasetId?.takeIf(String::isNotBlank) }
        .toSet()
    return if (visibleLayerIds.isEmpty() && visibleDatasetIds.isEmpty()) {
      entities
    } else {
      entities
        .filter { entity ->
          entity.layerId in visibleLayerIds ||
            (entity.datasetId.isNotBlank() && entity.datasetId in visibleDatasetIds)
        }
        .ifEmpty { entities }
    }
  }

  private fun thumbnailFeaturesFromOverviewProto(
    features: List<SurveyThumbnailFeatureProto>
  ): List<SurveyThumbnailFeature> = features.flatMap { proto ->
    val geometry = proto.geometry?.let(GeometryMapper::fromProto) ?: return@flatMap emptyList()
    val colorArgb =
      0xFF000000L or ((proto.color?.toArgb() ?: DEFAULT_THUMBNAIL_COLOR_ARGB) and 0xFFFFFFL)
    geometry.parts.map { part ->
      SurveyThumbnailFeature(
        id = proto.entity_id,
        type = geometry.type,
        vertices = part.outline,
        colorArgb = colorArgb,
      )
    }
  }

  /** The later of two optional timestamps, comparing nanoseconds when the seconds tie. */
  private fun latestOf(a: Instant?, b: Instant?): Instant? =
    when {
      a == null -> b
      b == null -> a
      a.getEpochSecond() != b.getEpochSecond() ->
        if (a.getEpochSecond() > b.getEpochSecond()) a else b
      else -> if (a.getNano() >= b.getNano()) a else b
    }

  /**
   * The survey list entry of [overview], for surveys known only from the catalog as well as stored
   * ones. Uses [entities] when downloaded locally, falling back to [overview]'s pre-extracted
   * `thumbnail_features` for non-downloaded catalog previews. Unknown thumbnail themes fall back to
   * `SAVANNA`.
   */
  fun surveyPreviewFromOverviewProto(
    overview: SurveyOverview,
    mapLayers: List<MapLayerItem> = emptyList(),
    entities: List<GeospatialEntityItem> = emptyList(),
  ): SurveyPreviewItem {
    val surveyArea = overview.survey_area?.let(SurveyDatasetMapper::surveyAreaFromProto)
    val theme =
      MapThumbnailTheme.entries.firstOrNull { it.name == overview.thumbnail_theme }
        ?: MapThumbnailTheme.SAVANNA
    val thumbnail =
      if (entities.isEmpty() && overview.thumbnail_features.isNotEmpty()) {
        SurveyThumbnailGenerator.fromOverviewFeatures(
          surveyArea = surveyArea,
          features = thumbnailFeaturesFromOverviewProto(overview.thumbnail_features),
        )
      } else {
        SurveyThumbnailGenerator.fromRuntime(
          surveyArea = surveyArea,
          mapLayers = mapLayers,
          entities = entities,
        )
      }
    return SurveyPreviewItem(
      id = overview.survey_id,
      title = overview.title,
      description = overview.description,
      location = overview.location_label,
      isDownloaded = overview.is_downloaded,
      thumbnailTheme = theme,
      entityCount =
        if (overview.entity_count > 0) overview.entity_count
        else entities.count { it.geometry != null },
      surveyArea = surveyArea,
      thumbnail = thumbnail,
      ownerEmail = overview.owner_id,
      organizationId = overview.organization_id.takeIf { it.isNotBlank() },
      state = SurveyLifecycleMapper.surveyStateFromProto(overview.state),
      closedAt = overview.closed_at?.let { isoUtc(it.toKotlinInstant()) },
      outcome = overview.outcome?.let(SurveyLifecycleMapper::surveyOutcomeFromProto),
      sharingPolicy = SurveyAclMapper.sharingPolicyFromProto(overview.sharing_policy),
      peerDataVisibility =
        SurveyAclMapper.peerDataVisibilityFromProto(overview.peer_data_visibility),
      collectorConsentRequired = overview.collector_consent_required,
      collectorConsentText = overview.collector_consent_text,
      defaultRole = SurveyAclMapper.sharingRoleFromProto(overview.default_role),
      quotaLimits = ProtoOrganizationMapper.quotaLimitsFromProto(overview.quota_limits),
    )
  }

  /**
   * The survey list entry of a stored survey, built through its overview so both paths agree. The
   * owner falls back to [acl]'s when the definition doesn't name one.
   */
  fun surveyPreviewFromProto(
    surveyDef: SurveyDef,
    acl: SurveyAcl?,
    mapLayers: List<MapLayerItem> = emptyList(),
    entities: List<GeospatialEntityItem> = emptyList(),
  ): SurveyPreviewItem =
    surveyPreviewFromOverviewProto(
        overview =
          surveyOverviewFromDef(
              surveyDef = surveyDef,
              acl = acl,
              mapLayers = mapLayers,
              entities = entities,
            )
            .let { o -> o.copy(owner_id = o.owner_id.ifBlank { acl?.owner_id.orEmpty() }) },
        mapLayers = mapLayers,
        entities = entities,
      )
      .copy(imagerySourceIds = surveyDef.map_config?.imagery_source_ids.orEmpty())
}
