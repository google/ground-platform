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
package org.openforis.collectone.ui.feedback

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FeedbackTargetRegistryTest {

  @Test
  fun findTargetAt_returnsSmallestContainingTarget() {
    val registry = FeedbackTargetRegistry()
    val container = Any()
    val button = Any()
    registry.update(container, "mobile.map.search_bar", Rect(0f, 0f, 300f, 60f))
    registry.update(button, "mobile.map.drawer_button", Rect(4f, 4f, 44f, 44f))

    assertEquals("mobile.map.drawer_button", registry.findTargetAt(Offset(20f, 20f)))
    assertEquals("mobile.map.search_bar", registry.findTargetAt(Offset(150f, 20f)))
    assertNull(registry.findTargetAt(Offset(500f, 500f)))
  }

  @Test
  fun remove_clearsUnmountedTarget() {
    val registry = FeedbackTargetRegistry()
    val token = Any()
    registry.update(token, "mobile.map.layers_button", Rect(0f, 0f, 48f, 48f))
    assertEquals("mobile.map.layers_button", registry.findTargetAt(Offset(10f, 10f)))

    registry.remove(token)
    assertNull(registry.findTargetAt(Offset(10f, 10f)))
  }

  @Test
  fun isValidStaticId_acceptsStaticIdsAndRejectsDynamicOrEmptyStrings() {
    assertTrue(FeedbackTargetRegistry.isValidStaticId("mobile.map.layers_button"))
    assertTrue(FeedbackTargetRegistry.isValidStaticId("mobile.screen.main_survey"))
    assertFalse(FeedbackTargetRegistry.isValidStaticId(""))
    assertFalse(FeedbackTargetRegistry.isValidStaticId("singleword"))
    assertFalse(FeedbackTargetRegistry.isValidStaticId("mobile.entity.UUID-123"))
    assertFalse(FeedbackTargetRegistry.isValidStaticId("mobile.map.Button With Spaces"))
  }
}
