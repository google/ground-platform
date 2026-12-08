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
package org.openforis.collectone.web.ui.surveyeditor.layermap

import org.jetbrains.compose.resources.StringResource
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_map_hint_continue_line
import org.openforis.collectone.web.resources.surveyeditor_map_hint_continue_polygon
import org.openforis.collectone.web.resources.surveyeditor_map_hint_example
import org.openforis.collectone.web.resources.surveyeditor_map_hint_locked
import org.openforis.collectone.web.resources.surveyeditor_map_hint_move_point
import org.openforis.collectone.web.resources.surveyeditor_map_hint_place_point
import org.openforis.collectone.web.resources.surveyeditor_map_hint_reshape
import org.openforis.collectone.web.resources.surveyeditor_map_hint_select
import org.openforis.collectone.web.resources.surveyeditor_map_hint_start_line
import org.openforis.collectone.web.resources.surveyeditor_map_hint_start_polygon

internal fun LayerMapHint.toStringResource(): StringResource =
  when (this) {
    LayerMapHint.EXAMPLE_PREVIEW -> Res.string.surveyeditor_map_hint_example
    LayerMapHint.LOCKED -> Res.string.surveyeditor_map_hint_locked
    LayerMapHint.PLACE_POINT -> Res.string.surveyeditor_map_hint_place_point
    LayerMapHint.START_LINE -> Res.string.surveyeditor_map_hint_start_line
    LayerMapHint.CONTINUE_LINE -> Res.string.surveyeditor_map_hint_continue_line
    LayerMapHint.START_POLYGON -> Res.string.surveyeditor_map_hint_start_polygon
    LayerMapHint.CONTINUE_POLYGON -> Res.string.surveyeditor_map_hint_continue_polygon
    LayerMapHint.MOVE_POINT -> Res.string.surveyeditor_map_hint_move_point
    LayerMapHint.RESHAPE -> Res.string.surveyeditor_map_hint_reshape
    LayerMapHint.SELECT -> Res.string.surveyeditor_map_hint_select
  }
