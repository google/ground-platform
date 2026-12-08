/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.core.forms.ui

/**
 * Standard semantic opacity levels for Material 3 surfaces, scrims, dividers, and secondary
 * content. Prefer these constants over raw `.copy(alpha = …)` literals for standard UI chrome so
 * emphasis levels stay consistent across mobile and web surfaces.
 */
object SurfaceAlphas {
  /** Subtle tint or state-layer wash (Material 3 hover opacity). */
  const val SUBTLE = 0.08f

  /** Muted container or selection highlight (Material 3 focus / disabled container opacity). */
  const val MUTED = 0.12f

  /** Standard Material 3 modal scrim opacity. */
  const val SCRIM = 0.32f

  /** Standard Material 3 disabled content (text and icons) opacity. */
  const val DISABLED = 0.38f

  /** Soft divider, border, and translucent surface opacity. */
  const val SOFT = 0.50f

  /** Medium-emphasis secondary content and muted chrome opacity. */
  const val MEDIUM = 0.60f

  /** High-emphasis secondary content and status badge opacity. */
  const val HIGH = 0.75f

  /** Secondary text or icon opacity on colored containers and app bars. */
  const val ON_CONTAINER_SECONDARY = 0.80f

  /** Strong secondary content opacity on tinted containers and banners. */
  const val STRONG = 0.85f
}
