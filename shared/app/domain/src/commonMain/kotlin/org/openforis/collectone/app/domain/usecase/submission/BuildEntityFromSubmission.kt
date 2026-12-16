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
package org.openforis.collectone.app.domain.usecase.submission

import kotlin.time.Instant
import org.openforis.collectone.app.domain.model.EntityShape
import org.openforis.collectone.app.domain.model.GeometryMeasures
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.domain.model.SubmissionFieldEntry
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.app.domain.model.SurveyMapAnchor
import org.openforis.collectone.app.domain.model.SyncStatus
import org.openforis.collectone.app.domain.model.computeAgStackGeoId
import org.openforis.collectone.app.domain.model.deriveEntitySyncStatus
import org.openforis.collectone.app.domain.model.measures
import org.openforis.collectone.app.domain.model.odkGeometry
import org.openforis.collectone.map.Geometry
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.map.LatLng

/** Newly built entity and its initial submission ready for persistence. */
internal data class CreatedEntityDraft(
  val entity: GeospatialEntityItem,
  val submission: SubmissionPreviewItem,
)

/** Updated existing entity, new submission, and workflow transition metadata. */
internal data class UpdatedEntityDraft(
  val entity: GeospatialEntityItem,
  val submission: SubmissionPreviewItem,
  val previousMarkerSymbol: String,
  val nextMarkerSymbol: String,
  val nextStatus: String,
)

/**
 * Constructs new or updated [GeospatialEntityItem]s and [SubmissionPreviewItem]s from a resolved
 * submission target, preserving geodesic measures, nullable submission location (never falling back
 * to `SurveyMapAnchor`), and raw-meter altitude/accuracy when real coordinates are present.
 */
internal class BuildEntityFromSubmission(
  private val saveToBindings: ApplySaveToBindings,
  private val newId: () -> String,
) {
  fun buildCreatedEntity(
    target: ResolvedSubmissionTarget,
    mode: SubmissionTargetMode.CreateEntity,
    bindings: SaveToBindings,
    extractedFields: List<SubmissionFieldEntry>,
    request: SubmissionRequest,
    savedAt: Instant,
  ): CreatedEntityDraft {
    val newEntId = mode.createState?.entityId?.takeIf { it.isNotBlank() } ?: newId()
    val finalEntLabel =
      saveToBindings.resolveNewEntityLabel(
        createState = mode.createState,
        datasetName = mode.datasetName,
        existingEntityCount = target.snapshot.entities.size,
        answersForLabel = bindings.answersForLabel,
      )
    val newSubId = newId()
    val newSubmission =
      buildSubmissionPreview(
        submissionId = newSubId,
        target = target,
        extractedFields = extractedFields,
        request = request,
        savedAt = savedAt,
        entityId = newEntId,
        entityLabel = finalEntLabel,
        targetTypeNoun = target.form.targetTypeNoun,
      )

    val (layerId, layerColorArgb) =
      resolveLayer(
        mapLayers = target.snapshot.mapLayers,
        datasetId = mode.datasetId,
        formId = target.form.id,
      )
    val resolvedGeometry =
      resolveNewGeometry(
        geometryWkt = bindings.geometryWkt,
        extractedFields = extractedFields,
        placeholderCenter =
          request.location.placeholderCenter(
            SurveyMapAnchor.fromSurvey(survey = null, entities = target.snapshot.entities)
          ),
      )

    // Workflow status (`status`, `marker-symbol`, `marker-color`) comes only from the form's
    // `save_to` bindings; entities created without them show no status rather than a default.
    val newEntity =
      GeospatialEntityItem(
        id = newEntId,
        label = finalEntLabel,
        datasetId = mode.datasetId,
        datasetName = mode.datasetName,
        layerId = layerId,
        geoId = resolvedGeometry.geoId,
        geometry = resolvedGeometry.geometry,
        areaHectares = resolvedGeometry.measures.areaHectares,
        perimeterMeters = resolvedGeometry.measures.perimeterMeters,
        colorArgb = layerColorArgb,
        properties = bindings.properties.toMap(),
        submissions = listOf(newSubmission),
        typeNoun = target.form.targetTypeNoun,
        syncStatus = SyncStatus.UPLOADING,
        isFieldCreated = true,
      )
    return CreatedEntityDraft(entity = newEntity, submission = newSubmission)
  }

  fun buildStandaloneSubmission(
    target: ResolvedSubmissionTarget,
    extractedFields: List<SubmissionFieldEntry>,
    request: SubmissionRequest,
    savedAt: Instant,
  ): SubmissionPreviewItem =
    buildSubmissionPreview(
      submissionId = newId(),
      target = target,
      extractedFields = extractedFields,
      request = request,
      savedAt = savedAt,
    )

  fun buildUpdatedEntity(
    target: ResolvedSubmissionTarget,
    entity: GeospatialEntityItem,
    bindings: SaveToBindings,
    extractedFields: List<SubmissionFieldEntry>,
    request: SubmissionRequest,
    savedAt: Instant,
  ): UpdatedEntityDraft {
    val updateEntityState = target.entityStates.firstOrNull { it.shouldUpdate }
    val updatedLabel = updateEntityState?.label?.takeIf { it.isNotBlank() } ?: entity.label
    val newSubmission =
      buildSubmissionPreview(
        submissionId = newId(),
        target = target,
        extractedFields = extractedFields,
        request = request,
        savedAt = savedAt,
        entityId = entity.id,
        entityLabel = updatedLabel,
        targetTypeNoun = entity.typeNoun,
      )
    val updatedState = saveToBindings.applyToExisting(entity, bindings)
    val updatedSubmissions = listOf(newSubmission) + entity.submissions
    val updatedEntity =
      entity.copy(
        label = updatedLabel,
        geoId = updatedState.geoId,
        geometry = updatedState.geometry,
        areaHectares = updatedState.measures.areaHectares,
        perimeterMeters = updatedState.measures.perimeterMeters,
        properties = updatedState.properties,
        submissions = updatedSubmissions,
        syncStatus = deriveEntitySyncStatus(updatedSubmissions, fallback = SyncStatus.UPLOADING),
      )
    return UpdatedEntityDraft(
      entity = updatedEntity,
      submission = newSubmission,
      previousMarkerSymbol = updatedState.previousMarkerSymbol,
      nextMarkerSymbol = updatedState.nextMarkerSymbol,
      nextStatus = updatedState.nextStatus,
    )
  }

  private fun buildSubmissionPreview(
    submissionId: String,
    target: ResolvedSubmissionTarget,
    extractedFields: List<SubmissionFieldEntry>,
    request: SubmissionRequest,
    savedAt: Instant,
    entityId: String = "",
    entityLabel: String = "",
    targetTypeNoun: String = "",
  ): SubmissionPreviewItem =
    SubmissionPreviewItem(
      id = submissionId,
      entityId = entityId,
      entityLabel = entityLabel,
      formId = target.form.id,
      formTitle = target.resolvedTitle,
      formVersion = target.resolvedVersion,
      collectorName = request.collector.displayName,
      collectorEmail = request.collector.email,
      clientUpdatedAt = savedAt,
      fields = extractedFields,
      targetTypeNoun = targetTypeNoun,
      syncStatus = SyncStatus.UPLOADING,
      location = request.location.latLng,
      locationAltitudeMeters = request.location.recordedAltitudeMeters,
      locationAccuracyMeters = request.location.recordedAccuracyMeters,
      mediaAttachments = request.mediaAttachments,
    )

  private fun resolveLayer(
    mapLayers: List<MapLayerItem>,
    datasetId: String,
    formId: String,
  ): Pair<String, Long> {
    val datasetDashed = datasetId.replace('_', '-')
    val matchingLayer =
      mapLayers.firstOrNull { it.id == "layer-$datasetId" || it.id == "layer-$datasetDashed" }
        ?: mapLayers.firstOrNull { it.id == "layer-form-$formId" }
        ?: mapLayers.firstOrNull {
          it.id == "layer-form-commodity-perimeter" && datasetId == "commodity_plots"
        }
        ?: mapLayers.firstOrNull {
          it.id == "layer-form-single-point-land-use" && datasetId == "land_use_observations"
        }
    val layerId = matchingLayer?.id ?: "layer-$datasetDashed"
    val colorArgb = matchingLayer?.colorArgb ?: DEFAULT_LAYER_COLOR_ARGB
    return layerId to colorArgb
  }

  private fun resolveNewGeometry(
    geometryWkt: String?,
    extractedFields: List<SubmissionFieldEntry>,
    placeholderCenter: LatLng,
  ): ResolvedNewGeometry {
    val isPolygonGeom =
      geometryWkt?.contains(";") == true ||
        geometryWkt?.startsWith("POLYGON", ignoreCase = true) == true ||
        extractedFields.any { it.questionName.contains("perimeter") }
    // The geometry the form saved, else the shape drawn at the collector's position.
    val savedGeometry = geometryWkt?.let(::odkGeometry)
    val geometry =
      savedGeometry
        ?: EntityShape.placeholder(
          type = if (isPolygonGeom) GeometryType.POLYGON else GeometryType.POINT,
          center = placeholderCenter,
        )
    // Measured from the geometry the form saved. A fallback shape wasn't surveyed, so it has no
    // area or perimeter to record.
    val measures = savedGeometry?.measures() ?: GeometryMeasures.NONE
    return ResolvedNewGeometry(
      geometry = geometry,
      geoId = geometry.computeAgStackGeoId(),
      measures = measures,
    )
  }

  private data class ResolvedNewGeometry(
    val geometry: Geometry,
    val geoId: String,
    val measures: GeometryMeasures,
  )

  private companion object {
    const val DEFAULT_LAYER_COLOR_ARGB = 0xFF2E7D32L
  }
}
