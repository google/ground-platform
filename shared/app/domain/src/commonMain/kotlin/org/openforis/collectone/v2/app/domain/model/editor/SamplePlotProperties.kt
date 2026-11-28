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
package org.openforis.collectone.v2.app.domain.model.editor

import org.openforis.collectone.v2.core.sampling.SampleEncoding
import org.openforis.collectone.v2.map.LatLng

/** Reserved properties written on every generated plot. */
object SamplePlotProperties {
  const val PLOT_ID = "plot_id"
  const val STRATUM = "stratum"
  const val SAMPLE_ORDER = "sample_order"
  const val INCLUSION_WEIGHT = "inclusion_weight"
  const val CLUSTER_ID = "cluster_id"
  /** Sample point locations in XForms geotrace format (`lat lng 0 0;lat lng 0 0`). */
  const val SAMPLES = "samples"
  /** Space-separated sample IDs (`1 2 3 …`), matching [SAMPLES] by position. */
  const val SAMPLE_IDS = "sample_ids"

  val all: Set<String> =
    setOf(PLOT_ID, STRATUM, SAMPLE_ORDER, INCLUSION_WEIGHT, CLUSTER_ID, SAMPLES, SAMPLE_IDS)

  /** Schema for a new sample plots layer. */
  val schema: List<EntityProperty> =
    listOf(
      EntityProperty(PLOT_ID, "Plot ID", PropertyType.TEXT, required = true),
      EntityProperty(STRATUM, "Stratum", PropertyType.TEXT),
      EntityProperty(SAMPLE_ORDER, "Sample order", PropertyType.INTEGER),
      EntityProperty(INCLUSION_WEIGHT, "Inclusion weight (ha)", PropertyType.DECIMAL),
      EntityProperty(CLUSTER_ID, "Cluster ID", PropertyType.TEXT),
      EntityProperty(SAMPLES, "Sample points", PropertyType.TEXT),
      EntityProperty(SAMPLE_IDS, "Sample IDs", PropertyType.TEXT),
    )

  /** Formats points as the `samples` geotrace string (see [SampleEncoding]). */
  fun formatGeotrace(points: List<LatLng>): String =
    SampleEncoding.encodeSamples(points.map { it.toGeoCoord() })

  /** Parses a `samples` geotrace string into points; empty if it's malformed. */
  fun parseGeotrace(text: String): List<LatLng> =
    SampleEncoding.decodeSamples(text).orEmpty().map { it.toLatLng() }

  /** Number of points in a geotrace without parsing coordinates. */
  fun geotraceSize(text: String): Int = if (text.isBlank()) 0 else text.count { it == ';' } + 1
}
