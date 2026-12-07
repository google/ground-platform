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
package org.openforis.collectone.app.ui.text

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_untitled_map_layer

/** Localized fallback label shown when a map layer has a blank display name. */
@Composable fun untitledMapLayerLabel(): String = stringResource(Res.string.app_untitled_map_layer)

/**
 * Display name of a map layer: [name] when non-blank, otherwise the localized "Untitled map layer"
 * fallback. Never pass this as the editable `value` of a text field — pass the raw `displayName`
 * with [untitledMapLayerLabel] as the placeholder instead.
 */
@Composable fun mapLayerDisplayName(name: String): String = name.ifBlank { untitledMapLayerLabel() }

/**
 * Display name of this dataset: its [EntityDataset.displayName], or [untitledMapLayerLabel] when it
 * is a blank map layer, or [dataTableFallback] when it is a blank data table.
 */
@Composable
fun EntityDataset.displayLabel(dataTableFallback: StringResource): String = displayName.ifBlank {
  if (kind == DatasetKind.MAP_LAYER) untitledMapLayerLabel() else stringResource(dataTableFallback)
}

/**
 * Display name of this editor dataset: its [EditorDataset.displayName], or [untitledMapLayerLabel]
 * when it is a blank map layer.
 */
@Composable
fun EditorDataset.displayLabel(): String = displayName.ifBlank {
  if (isMapLayer) untitledMapLayerLabel() else displayName
}
