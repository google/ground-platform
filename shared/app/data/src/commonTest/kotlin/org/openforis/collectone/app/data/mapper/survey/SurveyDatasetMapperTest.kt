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
package org.openforis.collectone.app.data.mapper.survey

import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.app.domain.model.editor.LayerStyle
import org.openforis.collectone.proto.survey.EntityDatasetDef
import org.openforis.collectone.proto.survey.GeometryStyle

/** `GeometryStyle.stroke_width` and `fill_opacity` are optional: unset differs from zero. */
class SurveyDatasetMapperTest {
  @Test
  fun styleWithoutStrokeWidthAndFillOpacity_usesTheDefaults() {
    val dataset =
      SurveyDatasetMapper.entityDatasetFromProto(EntityDatasetDef(default_style = GeometryStyle()))

    assertEquals(LayerStyle().strokeWidth, dataset.style.strokeWidth)
    assertEquals(LayerStyle().fillOpacity, dataset.style.fillOpacity)
  }

  @Test
  fun styleWithZeroStrokeWidthAndFillOpacity_keepsZero() {
    val dataset =
      SurveyDatasetMapper.entityDatasetFromProto(
        EntityDatasetDef(default_style = GeometryStyle(stroke_width = 0.0, fill_opacity = 0.0))
      )

    assertEquals(0.0, dataset.style.strokeWidth)
    assertEquals(0.0, dataset.style.fillOpacity)
  }

  @Test
  fun zeroStrokeWidthAndFillOpacity_roundTrip() {
    val stored =
      SurveyDatasetMapper.entityDatasetFromProto(
        EntityDatasetDef(default_style = GeometryStyle(stroke_width = 0.0, fill_opacity = 0.0))
      )

    val style = SurveyDatasetMapper.entityDatasetToProto(stored).default_style

    assertEquals(0.0, style?.stroke_width)
    assertEquals(0.0, style?.fill_opacity)
  }
}
