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
package org.openforis.collectone.v2.app.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals

class DeviceCoordinatesFormatTest {
  @Test
  fun formatDeviceCoordinatesLabel_roundsToFourDecimalsAndFormatsAccuracy() {
    assertEquals(
      "45.1235°, -73.9877°",
      formatDeviceCoordinatesLabel(45.12346, -73.98766, accuracyMeters = null),
    )
    assertEquals(
      "45.1235°, -73.9877° (±4.2m GPS)",
      formatDeviceCoordinatesLabel(45.12346, -73.98766, accuracyMeters = 4.24),
    )
    assertEquals(
      "0.0°, 0.0°",
      formatDeviceCoordinatesLabel(0.0, 0.0, accuracyMeters = Double.NaN),
    )
  }
}
