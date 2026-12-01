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
package org.openforis.collectone.v2.app.ui.map

/** Feature and marker ids on survey maps, and how taps map back to domain ids. */
object SurveyMapIds {
  private const val ENTITY = "entity:"
  private const val CLUSTER = "cluster:"
  private const val PLACE = "place:"
  private const val FORM_GEOMETRY = "form-geometry:"
  private const val SAVED_AREA = "saved-area:"
  const val USER = "user"
  const val NAVIGATION = "navigation"

  fun entity(id: String) = ENTITY + id

  fun vertex(entityId: String, index: Int) = "$ENTITY$entityId#v$index"

  fun subPlot(entityId: String, index: Int) = "$ENTITY$entityId#s$index"

  fun cluster(id: String) = CLUSTER + id

  fun place(id: String) = PLACE + id

  /** Feature and marker id of the open form's geometry answer at [path] (e.g. `/data/plot`). */
  fun formGeometry(path: String) = FORM_GEOMETRY + path

  fun formGeometryVertex(path: String, index: Int) = "$FORM_GEOMETRY$path#v$index"

  /** Feature id of the outline of saved area [areaId]'s layer of [kind]. */
  fun savedArea(areaId: String, kind: String) = "$SAVED_AREA$areaId:$kind"

  /**
   * The entity a feature or marker id belongs to, if any (vertices and sub-plots map to their
   * entity).
   */
  fun entityIdOf(id: String): String? =
    if (id.startsWith(ENTITY)) id.removePrefix(ENTITY).substringBefore('#') else null

  fun clusterIdOf(id: String): String? =
    if (id.startsWith(CLUSTER)) id.removePrefix(CLUSTER) else null

  fun isPlace(id: String) = id.startsWith(PLACE)

  /** The question path a form-geometry feature or marker id belongs to, if any. */
  fun formGeometryPathOf(id: String): String? =
    if (id.startsWith(FORM_GEOMETRY)) id.removePrefix(FORM_GEOMETRY).substringBefore('#') else null
}
