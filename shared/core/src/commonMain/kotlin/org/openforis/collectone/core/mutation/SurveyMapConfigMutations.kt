/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.core.mutation

import org.openforis.collectone.proto.survey.LayerDef
import org.openforis.collectone.proto.survey.MapConfig
import org.openforis.collectone.proto.survey.OfflineTilePackageDef

/** Applies the deletes and merges of a survey's map configuration. */
internal object SurveyMapConfigMutations {
  internal fun applyMapConfigDelete(base: MapConfig, del: MapConfig): MapConfig {
    var mc = base
    if (del.initial_center != null) mc = mc.copy(initial_center = null)
    if (del.initial_zoom != 0.0) mc = mc.copy(initial_zoom = 0.0)
    if (del.survey_area != null) mc = mc.copy(survey_area = null)
    if (del.layers.isNotEmpty()) {
      mc =
        mc.copy(
          layers =
            mc.layers.applyKeyedDelete(
              deleteItems = del.layers,
              keyOf = { it.id },
              isLeaf = { it == LayerDef(id = it.id) },
              applyBranchDelete = { b, d ->
                var l = b
                if (d.label.isNotEmpty()) l = l.copy(label = "")
                if (d.visible_by_default) l = l.copy(visible_by_default = false)
                if (d.default_style != null) l = l.copy(default_style = null)
                if (d.entity_dataset_id != null) l = l.copy(entity_dataset_id = null)
                if (d.form_geometry != null) l = l.copy(form_geometry = null)
                l
              },
            )
        )
    }
    if (del.offline_tile_packages.isNotEmpty()) {
      mc =
        mc.copy(
          offline_tile_packages =
            mc.offline_tile_packages.applyKeyedDelete(
              deleteItems = del.offline_tile_packages,
              keyOf = { it.id },
              isLeaf = { it == OfflineTilePackageDef(id = it.id) },
              applyBranchDelete = { b, _ -> b },
            )
        )
    }
    if (del.imagery_source_ids.isNotEmpty()) {
      mc = mc.copy(imagery_source_ids = emptyList())
    }
    return mc
  }

  internal fun mergeMapConfig(base: MapConfig, up: MapConfig): MapConfig {
    var mc = base
    if (up.initial_center != null) mc = mc.copy(initial_center = up.initial_center)
    if (up.initial_zoom != 0.0) mc = mc.copy(initial_zoom = up.initial_zoom)
    if (up.survey_area != null) mc = mc.copy(survey_area = up.survey_area)
    if (up.layers.isNotEmpty()) {
      mc =
        mc.copy(
          layers =
            mc.layers.mergeKeyedUpsert(
              upsertItems = up.layers,
              keyOf = { it.id },
              mergeItem = { _, u -> u },
              orderOf = { it.sort_order },
            )
        )
    }
    if (up.offline_tile_packages.isNotEmpty()) {
      mc =
        mc.copy(
          offline_tile_packages =
            mc.offline_tile_packages.mergeKeyedUpsert(
              upsertItems = up.offline_tile_packages,
              keyOf = { it.id },
              mergeItem = { _, u -> u },
              orderOf = { it.sort_order },
            )
        )
    }
    if (up.imagery_source_ids.isNotEmpty()) {
      mc = mc.copy(imagery_source_ids = up.imagery_source_ids)
    }
    return mc
  }
}
