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
package org.openforis.collectone.app.ui.datacollection.entity

/** Visual density of an [EntityListRow]. */
enum class EntityListRowStyle {
  /**
   * Touch-friendly row for mobile lists (bottom sheet and map feature survey questions): 24 dp
   * layer marker, `bodyLarge` title, optional distance and bearing subtitle, and 20 dp status
   * balloon.
   */
  STANDARD,

  /**
   * Dense single-line row for the web dashboard's left-hand panel: fixed compact height, start
   * indent, 18 dp marker, `bodyMedium` title, and 18 dp status balloon with tooltip.
   */
  COMPACT,

  /**
   * Extra-compact inline row for embedding inside cards (such as the Uploads screen): no outer
   * padding or fixed height, 16 dp marker, `labelSmall` title, and 15 dp status balloon.
   */
  INLINE,
}
