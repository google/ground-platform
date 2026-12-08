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
package org.openforis.collectone.app.ui.datacollection

import org.openforis.collectone.app.ui.map.FormGeometryOverlay
import org.openforis.collectone.core.forms.ui.FormRunnerViewModel
import org.openforis.collectone.core.forms.ui.mapDrawingKindOf
import org.openforis.collectone.core.forms.ui.mapDrawingVertices
import org.openforis.collectone.map.LatLng

/**
 * The geometry answers held by [controller]'s form, in field order: every `geopoint` / `geotrace` /
 * `geoshape` field with at least one vertex, except [excludePath] (e.g. a question currently being
 * drawn on the map, which a draft overlay shows instead).
 */
fun formGeometryOverlays(
  controller: FormRunnerViewModel,
  excludePath: String? = null,
): List<FormGeometryOverlay> =
  controller.formState.fieldStates.mapNotNull { (path, fieldState) ->
    if (path == excludePath) return@mapNotNull null
    val kind = mapDrawingKindOf(fieldState.dataType) ?: return@mapNotNull null
    val vertices = mapDrawingVertices(fieldState, kind)
    if (vertices.isEmpty()) return@mapNotNull null
    FormGeometryOverlay(
      path = path,
      title = controller.questionTitleOrNull(path).orEmpty(),
      kind = kind,
      vertices = vertices.map { LatLng(it.latitude, it.longitude) },
    )
  }
