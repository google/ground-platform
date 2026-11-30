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
package org.openforis.collectone.v2.app.data.repository

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.openforis.collectone.v2.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.v2.map.LatLng

class InMemorySelectionRepositoryTest {
  @Test
  fun selectEntity_bumpsEpochWhenRequestedAndClearsPlace() {
    val repo = InMemorySelectionRepository()
    val place =
      SurveyPlaceItem(
        id = "p1",
        name = "Camp",
        categoryLabel = "Camp",
        regionSubtitle = "Region",
        normalizedX = 0.5f,
        normalizedY = 0.5f,
        position = LatLng(0.0, 0.0),
      )
    repo.selectPlace(place)

    repo.selectEntity("e1")
    assertEquals("e1", repo.selection.value.entityId)
    assertEquals(1L, repo.selection.value.entitySelectionEpoch)
    assertNull(repo.selection.value.selectedPlace)

    repo.selectEntity("e1", bumpEpoch = false)
    assertEquals(1L, repo.selection.value.entitySelectionEpoch)

    repo.clear()
    assertNull(repo.selection.value.entityId)
    assertEquals(0L, repo.selection.value.entitySelectionEpoch)
  }
}
