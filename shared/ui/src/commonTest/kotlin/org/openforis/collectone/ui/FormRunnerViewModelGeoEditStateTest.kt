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
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import org.openforis.collectone.core.forms.serialization.TextProtoSerializer

/** [FormRunnerViewModel.geoEditState] keeps one map state per geo question. */
class FormRunnerViewModelGeoEditStateTest {

  private val treeForm =
    """
    form_id: "trees"
    title: "Trees"
    version: "1"
    model {
      primary_instance {
        record_schema {
          name: "data"
          title: "Trees"
          fields { name: "plot" type: DATA_TYPE_GEOSHAPE }
          fields { name: "location" type: DATA_TYPE_GEOPOINT }
        }
      }
      bindings { field_path: "plot" type: DATA_TYPE_GEOSHAPE }
      bindings { field_path: "location" type: DATA_TYPE_GEOPOINT }
    }
    view {
      components { control { field_ref: "plot" type: CONTROL_TYPE_INPUT label { text: "Plot" } } }
      components {
        control { field_ref: "location" type: CONTROL_TYPE_INPUT label { text: "Location" } }
      }
    }
    """
      .trimIndent()

  private fun controller() =
    FormRunnerViewModel(formDef = TextProtoSerializer.deserializeFormDef(treeForm))

  @Test
  fun geoEditState_returnsTheSameStateForTheSamePath() {
    val controller = controller()

    assertSame(controller.geoEditState("/data/plot"), controller.geoEditState("/data/plot"))
  }

  @Test
  fun geoEditState_keepsSeparateStatesPerPath() {
    val controller = controller()

    assertNotSame(
      controller.geoEditState("/data/plot"),
      controller.geoEditState("/data/location"),
    )
  }

  @Test
  fun geoEditState_survivesNavigatingAwayAndBack() {
    val controller = controller()
    val plotState = controller.geoEditState("/data/plot")
    plotState.zoomBy(0.75f)

    controller.nextStep(enforceValidation = false)
    controller.previousStep()

    assertSame(plotState, controller.geoEditState("/data/plot"))
  }
}
