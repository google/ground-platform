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
package org.openforis.collectone.web.ui.wizard.steps.mapfeatures

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.EntityRow
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.map.LatLng

// ---------------------------------------------------------------------------------------------
// Step 4: Map features
// ---------------------------------------------------------------------------------------------

internal fun seedPreviewFeaturesForFreeformLayer(
  dataset: EntityDataset,
  surveyArea: SurveyArea?,
  exampleLabel: (Int) -> String = { "Example $it" },
): EntityDataset {
  val areaPoints = surveyArea?.parts?.flatten().orEmpty()
  val centerLat: Double
  val centerLng: Double
  val latSpan: Double
  val lngSpan: Double
  if (areaPoints.isNotEmpty()) {
    val minLat = areaPoints.minOf { it.latitude }
    val maxLat = areaPoints.maxOf { it.latitude }
    val minLng = areaPoints.minOf { it.longitude }
    val maxLng = areaPoints.maxOf { it.longitude }
    centerLat = (minLat + maxLat) / 2.0
    centerLng = (minLng + maxLng) / 2.0
    latSpan = ((maxLat - minLat).coerceAtLeast(0.008)) * 0.22
    lngSpan = ((maxLng - minLng).coerceAtLeast(0.008)) * 0.22
  } else {
    centerLat = -0.4167
    centerLng = 36.95
    latSpan = 0.012
    lngSpan = 0.012
  }
  val offsets = listOf(-0.6 to -0.45, 0.08 to 0.45, 0.55 to -0.2)
  val previewRows = offsets.mapIndexed { idx, (dLatFactor, dLngFactor) ->
    val lat = centerLat + latSpan * dLatFactor
    val lng = centerLng + lngSpan * dLngFactor
    val rLat = latSpan * 0.28
    val rLng = lngSpan * 0.28
    val geometry =
      when (dataset.geometryType) {
        GeometryType.POINT -> listOf(LatLng.coerced(lat, lng))
        GeometryType.LINE_STRING ->
          listOf(
            LatLng.coerced(lat - rLat * 0.7, lng - rLng * 0.8),
            LatLng.coerced(lat + rLat * 0.2, lng),
            LatLng.coerced(lat - rLat * 0.3, lng + rLng * 0.85),
          )
        GeometryType.POLYGON ->
          listOf(
            LatLng.coerced(lat - rLat, lng - rLng),
            LatLng.coerced(lat + rLat, lng - rLng * 0.85),
            LatLng.coerced(lat + rLat * 0.9, lng + rLng),
            LatLng.coerced(lat - rLat * 0.85, lng + rLng * 0.9),
          )
      }
    EntityRow(
      key = "${dataset.key}-example-${idx + 1}",
      values =
        mapOf(
          dataset.keyProperty to "example_${idx + 1}",
          dataset.labelProperty to exampleLabel(idx + 1),
        ),
      geometry = geometry,
    )
  }
  return dataset.copy(
    key = "${dataset.key}-preview-${dataset.geometryType.name}",
    rows = previewRows,
  )
}
