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
package org.openforis.collectone.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CompactMapDrawingTest {

  @Test
  fun isMapDrawingComplete_requiresAPolygonToBeClosedWithThreeDistinctVertices() {
    assertFalse(isMapDrawingComplete(MapDrawingKind.POINT, 0, isRingClosed = false))
    assertTrue(isMapDrawingComplete(MapDrawingKind.POINT, 1, isRingClosed = false))

    assertFalse(isMapDrawingComplete(MapDrawingKind.LINE, 1, isRingClosed = false))
    assertTrue(isMapDrawingComplete(MapDrawingKind.LINE, 2, isRingClosed = false))

    assertFalse(isMapDrawingComplete(MapDrawingKind.POLYGON, 2, isRingClosed = true))
    assertFalse(isMapDrawingComplete(MapDrawingKind.POLYGON, 3, isRingClosed = false))
    assertTrue(isMapDrawingComplete(MapDrawingKind.POLYGON, 3, isRingClosed = true))
  }

  @Test
  fun minVertices_matchValidGeometrySizes() {
    assertEquals(1, MapDrawingKind.POINT.minVertices)
    assertEquals(2, MapDrawingKind.LINE.minVertices)
    assertEquals(3, MapDrawingKind.POLYGON.minVertices)
  }
}
