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

import org.openforis.collectone.app.domain.model.GeometryMeasures
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.SubmissionFieldEntry
import org.openforis.collectone.app.domain.model.computeAgStackGeoId
import org.openforis.collectone.app.domain.model.matchesAgStackGeoId
import org.openforis.collectone.app.domain.model.measures
import org.openforis.collectone.app.domain.model.odkGeometry
import org.openforis.collectone.core.forms.model.EntityState
import org.openforis.collectone.core.forms.model.EntityWorkflowStep
import org.openforis.collectone.core.forms.model.formatSaveToValue
import org.openforis.collectone.core.model.EntityPropertyKeys
import org.openforis.collectone.map.Geometry

/** Extracted ODK `save_to` entity properties alongside answer values used for labeling. */
internal data class SaveToBindings(
  /**
   * Custom properties written to the entity (`save_to` entries, or all answers when none are
   * bound). Every key satisfies [EntityPropertyKeys.isValid], the rule the server enforces.
   */
  val properties: Map<String, String>,
  /** Answers keyed by question name overlaid with formatted `save_to` values for label fallback. */
  val answersForLabel: Map<String, String>,
  /** The geometry saved with `save_to="geometry"` in ODK format, written to the geometry field. */
  val geometryWkt: String? = null,
)

/** Merged properties, workflow step, geometry, measures, and GeoID for an existing entity. */
internal data class UpdatedEntityState(
  val properties: Map<String, String>,
  val geometry: Geometry?,
  val measures: GeometryMeasures,
  val geoId: String,
  val previousMarkerSymbol: String,
  val nextMarkerSymbol: String,
  val nextStatus: String,
)

/**
 * Processes ODK [EntityState] / `save_to` property bindings, computes new-entity labels, and merges
 * property, workflow-status, geometry, measure, and GeoID updates onto existing entities.
 */
internal class ApplySaveToBindings {
  fun extract(
    entityStates: List<EntityState>,
    extractedFields: List<SubmissionFieldEntry>,
  ): SaveToBindings {
    val saveToProps = mutableMapOf<String, String>()
    entityStates.forEach { state ->
      state.properties.forEach { (key, value) ->
        val formatted = formatSaveToValue(value)
        if (formatted.isNotBlank()) {
          saveToProps[key] = formatted
        }
      }
    }
    // Answers by question name, used only to label new features. A feature's properties are what
    // the Form's `save_to` bindings write (ODK Entities): copying every answer onto it duplicated
    // bound questions, e.g. a geopoint saved to `geometry` also stored under its question name.
    val answersForLabel =
      extractedFields.associate { it.questionName to it.answerValue } + saveToProps
    // Forms without `save_to` bindings keep their answers on the feature, as before.
    val written = if (saveToProps.isEmpty()) answersForLabel else saveToProps
    // The geometry binding sets the feature's geometry and isn't a property. Any other name the
    // server would refuse stays in the submission only: one refused key would otherwise make the
    // server refuse the feature and the submission sent with it for good.
    return SaveToBindings(
      properties = written.filterKeys(EntityPropertyKeys::isValid),
      answersForLabel = answersForLabel,
      geometryWkt = saveToProps[EntityPropertyKeys.GEOMETRY],
    )
  }

  /**
   * Resolves the display label of a newly created entity. Without an explicit entity label
   * expression, falls back to answers of the sample commodity / land use Forms, then to
   * `"<datasetName> #<n>"`, appending a sub-category suffix when not already present.
   */
  fun resolveNewEntityLabel(
    createState: EntityState?,
    datasetName: String,
    existingEntityCount: Int,
    answersForLabel: Map<String, String>,
  ): String {
    val labelCandidate =
      createState?.label?.takeIf { it.isNotBlank() }
        ?: answersForLabel["farmer_parcel_code"]
        ?: answersForLabel["producer_farm_id"]
        ?: answersForLabel["land_use"]?.substringBefore(" (")
        ?: "$datasetName #${existingEntityCount + 1}"
    if (labelCandidate.contains("•")) return labelCandidate
    val subCategory =
      answersForLabel["commodity_type"]?.substringBefore(" (")
        ?: answersForLabel["land_use"]?.substringBefore(" (")
    return if (subCategory != null) "$labelCandidate • $subCategory" else labelCandidate
  }

  /**
   * Applies [bindings] to an existing [entity], advancing its 3-stage `simplestyle-spec` workflow
   * (`○` → `◐` → `✓`) unless overridden by `save_to` bindings, and recomputing geodesic measures
   * and GeoID when geometry changes.
   */
  fun applyToExisting(
    entity: GeospatialEntityItem,
    bindings: SaveToBindings,
  ): UpdatedEntityState {
    val previousMarkerSymbol = entity.markerSymbol
    val (fallbackMarkerSymbol, fallbackMarkerColor, fallbackStatus) =
      EntityWorkflowStep.after(previousMarkerSymbol)
    val nextStatus = bindings.properties["status"] ?: fallbackStatus
    val nextMarkerSymbol = bindings.properties["marker-symbol"] ?: fallbackMarkerSymbol
    val nextMarkerColor = bindings.properties["marker-color"] ?: fallbackMarkerColor
    val updatedProperties =
      entity.properties.toMutableMap().apply {
        // Earlier versions also stored the saved geometry as a property; the server refuses that
        // key now, so it is removed (a removal is accepted) rather than carried along.
        remove(EntityPropertyKeys.GEOMETRY)
        putAll(bindings.properties)
        put("status", nextStatus)
        put("marker-symbol", nextMarkerSymbol)
        // Status color for the status chip only: map features keep their layer's color, so the
        // geometry `stroke` / `fill` styling isn't changed with the status.
        put("marker-color", nextMarkerColor)
      }

    val updatedGeometry = bindings.geometryWkt?.let(::odkGeometry) ?: entity.geometry
    val geometryChanged = updatedGeometry != entity.geometry
    val updatedMeasures =
      if (geometryChanged) {
        updatedGeometry?.measures() ?: GeometryMeasures.NONE
      } else {
        GeometryMeasures(entity.areaHectares, entity.perimeterMeters)
      }
    val updatedGeoId =
      if (needsGeoIdRecompute(geometryChanged, updatedGeometry, entity.geoId)) {
        updatedGeometry.computeAgStackGeoId()
      } else {
        entity.geoId
      }

    return UpdatedEntityState(
      properties = updatedProperties,
      geometry = updatedGeometry,
      measures = updatedMeasures,
      geoId = updatedGeoId,
      previousMarkerSymbol = previousMarkerSymbol,
      nextMarkerSymbol = nextMarkerSymbol,
      nextStatus = nextStatus,
    )
  }

  private fun needsGeoIdRecompute(
    geometryChanged: Boolean,
    updatedGeometry: Geometry?,
    existingGeoId: String,
  ): Boolean {
    if (geometryChanged) return true
    return updatedGeometry != null && !updatedGeometry.matchesAgStackGeoId(existingGeoId)
  }
}
