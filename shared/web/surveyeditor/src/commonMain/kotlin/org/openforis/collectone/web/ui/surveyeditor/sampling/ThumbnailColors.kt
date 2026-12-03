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
package org.openforis.collectone.web.ui.surveyeditor.sampling

import androidx.compose.ui.graphics.Color

/** Colors used to draw a sample design thumbnail. */
internal data class ThumbnailColors(
  /** Fill of the area being sampled. */
  val area: Color,
  /** Outline of the area being sampled. */
  val areaOutline: Color,
  /** Sample plots. */
  val plot: Color,
  /** Sample points inside a plot. */
  val sample: Color,
)
