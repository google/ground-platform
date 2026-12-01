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
package org.openforis.collectone.v2.web.ui.surveyeditor.layermap

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.jetbrains.compose.resources.StringResource
import org.openforis.collectone.v2.map.GeometryType
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.surveyeditor_map_hint_continue_line
import org.openforis.collectone.v2.web.resources.surveyeditor_map_hint_continue_polygon
import org.openforis.collectone.v2.web.resources.surveyeditor_map_hint_move_point
import org.openforis.collectone.v2.web.resources.surveyeditor_map_hint_place_point
import org.openforis.collectone.v2.web.resources.surveyeditor_map_hint_reshape
import org.openforis.collectone.v2.web.resources.surveyeditor_map_hint_select
import org.openforis.collectone.v2.web.resources.surveyeditor_map_hint_start_line
import org.openforis.collectone.v2.web.resources.surveyeditor_map_hint_start_polygon

internal fun hintFor(
  tool: MapTool,
  kind: GeometryType,
  hasSelection: Boolean,
  draftSize: Int,
): StringResource =
  when {
    tool == MapTool.DRAW && kind == GeometryType.POINT ->
      Res.string.surveyeditor_map_hint_place_point
    tool == MapTool.DRAW && kind == GeometryType.LINE_STRING ->
      if (draftSize == 0) Res.string.surveyeditor_map_hint_start_line
      else Res.string.surveyeditor_map_hint_continue_line
    tool == MapTool.DRAW ->
      if (draftSize == 0) Res.string.surveyeditor_map_hint_start_polygon
      else Res.string.surveyeditor_map_hint_continue_polygon
    hasSelection && kind == GeometryType.POINT -> Res.string.surveyeditor_map_hint_move_point
    hasSelection -> Res.string.surveyeditor_map_hint_reshape
    else -> Res.string.surveyeditor_map_hint_select
  }
