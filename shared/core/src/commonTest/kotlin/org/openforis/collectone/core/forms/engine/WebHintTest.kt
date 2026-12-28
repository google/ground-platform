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
package org.openforis.collectone.core.forms.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.model.ControlState
import org.openforis.collectone.core.forms.model.FormState
import org.openforis.collectone.core.forms.model.WebHintAttribute
import org.openforis.collectone.core.forms.serialization.TextProtoSerializer

/**
 * A question's `collectone:webHint` bind attribute ([WebHintAttribute]): the engine resolves it as
 * the web wording of the hint, next to the hint itself, and it round-trips through XForms.
 */
class WebHintTest {

  @Test
  fun questionWithWebHint_keepsItsHintAndResolvesTheWebWording() {
    val boundary = FormEngine.initialize(form).control("/data/boundary")

    assertEquals("Walk or draw the plot boundary.", boundary.hint?.text)
    assertEquals("Draw the plot boundary.", boundary.webHint?.text)
  }

  @Test
  fun questionWithoutWebHint_hasNoWebWording() {
    val notes = FormEngine.initialize(form).control("/data/notes")

    assertEquals("Anything else worth recording.", notes.hint?.text)
    assertNull(notes.webHint)
  }

  @Test
  fun questionWithWebHintButNoHint_resolvesTheWebWording() {
    val centre = FormEngine.initialize(form).control("/data/centre")

    assertNull(centre.hint)
    assertEquals("Click the plot centre.", centre.webHint?.text)
  }

  @Test
  fun webHint_isReadUnderAnyPrefix_andOnlyInTheCollectOneNamespace() {
    val namespace = "http://openforis.org/collect-one/xforms"

    assertTrue(WebHintAttribute.matches(namespace, "c1:webHint"))
    assertTrue(!WebHintAttribute.matches("http://example.org/other", "collectone:webHint"))
    assertTrue(!WebHintAttribute.matches(namespace, "collectone:concept"))
  }

  private fun FormState.control(path: String): ControlState = controls.single {
    it.canonicalPath == path
  }

  private val form =
    TextProtoSerializer.deserializeFormDef(
      """
      form_id: "plots"
      title: "Plots"
      version: "1"
      model {
        primary_instance {
          record_schema {
            name: "data"
            title: "Plots"
            fields { name: "boundary" type: DATA_TYPE_GEOSHAPE }
            fields { name: "centre" type: DATA_TYPE_GEOPOINT }
            fields { name: "notes" type: DATA_TYPE_STRING }
          }
        }
        bindings {
          field_path: "boundary"
          type: DATA_TYPE_GEOSHAPE
          foreign_attributes {
            namespace_uri: "http://openforis.org/collect-one/xforms"
            qualified_name: "collectone:webHint"
            value: "Draw the plot boundary."
          }
        }
        bindings {
          field_path: "centre"
          type: DATA_TYPE_GEOPOINT
          foreign_attributes {
            namespace_uri: "http://openforis.org/collect-one/xforms"
            qualified_name: "collectone:webHint"
            value: "Click the plot centre."
          }
        }
        bindings { field_path: "notes" type: DATA_TYPE_STRING }
      }
      view {
        components {
          control {
            field_ref: "boundary"
            type: CONTROL_TYPE_INPUT
            label { text: "Boundary" }
            hint { text: "Walk or draw the plot boundary." }
          }
        }
        components { control { field_ref: "centre" type: CONTROL_TYPE_INPUT label { text: "Centre" } } }
        components {
          control {
            field_ref: "notes"
            type: CONTROL_TYPE_INPUT
            label { text: "Notes" }
            hint { text: "Anything else worth recording." }
          }
        }
      }
      """
        .trimIndent()
    )
}
