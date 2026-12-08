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

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FormDensityTest {

  @Test
  fun numericSteppers_disabledAcrossAllDensities() {
    // Both mobile and compact web layouts rely on standard numeric keyboard input or slider drag
    // directly without extra -1/+1 or -0.5/+0.5 stepper buttons.
    assertFalse(showNumericSteppers(FormDensity.COMFORTABLE))
    assertFalse(showNumericSteppers(FormDensity.COMPACT))
    assertFalse(showNumericSteppers(FormDensity.DENSE))
  }

  @Test
  fun select_picksTheValueForTheDensity() {
    assertEquals(6.dp, FormDensity.COMPACT.select(compact = 6.dp, comfortable = 8.dp))
    assertEquals(6.dp, FormDensity.DENSE.select(compact = 6.dp, comfortable = 8.dp))
    assertEquals(8.dp, FormDensity.COMFORTABLE.select(compact = 6.dp, comfortable = 8.dp))
    assertEquals("dense", FormDensity.COMPACT.select(compact = "dense", comfortable = "roomy"))
    assertEquals(4.dp, FormDensity.DENSE.select(dense = 4.dp, compact = 6.dp, comfortable = 8.dp))
    assertEquals(6.dp, FormDensity.COMPACT.select(dense = 4.dp, compact = 6.dp, comfortable = 8.dp))
    assertEquals(
      8.dp,
      FormDensity.COMFORTABLE.select(dense = 4.dp, compact = 6.dp, comfortable = 8.dp),
    )
  }

  @Test
  fun compactTextField_isOnlySlightlyShorterThanMaterialDefault() {
    // Material's OutlinedTextField minimum is 56.dp; the compact field trims it a touch, no more.
    assertEquals(48.dp, COMPACT_TEXT_FIELD_MIN_HEIGHT)
    assertTrue(COMPACT_TEXT_FIELD_MIN_HEIGHT < 56.dp)
    assertTrue(COMPACT_TEXT_FIELD_MIN_HEIGHT >= 40.dp)
  }

  @Test
  fun denseTextField_isShorterThanCompactForGoogleEarthBalloons() {
    assertEquals(36.dp, DENSE_TEXT_FIELD_MIN_HEIGHT)
    assertTrue(DENSE_TEXT_FIELD_MIN_HEIGHT < COMPACT_TEXT_FIELD_MIN_HEIGHT)
    assertTrue(DENSE_TEXT_FIELD_MIN_HEIGHT >= 32.dp)
  }
}
