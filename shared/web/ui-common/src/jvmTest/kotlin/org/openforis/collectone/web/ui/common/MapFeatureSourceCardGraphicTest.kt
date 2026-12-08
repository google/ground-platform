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
package org.openforis.collectone.web.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import org.openforis.collectone.web.domain.model.editor.WizardMapFeatureSource

@OptIn(ExperimentalTestApi::class)
class MapFeatureSourceCardGraphicTest {
  @Test
  fun rendersAllMapFeatureSourceVectorDrawables() = runComposeUiTest {
    setContent {
      MaterialTheme {
        Column(modifier = Modifier.width(240.dp)) {
          WizardMapFeatureSource.entries.forEach { source ->
            MapFeatureSourceCardGraphic(source = source)
          }
        }
      }
    }
    waitForIdle()
  }
}
