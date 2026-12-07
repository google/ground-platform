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
import org.openforis.collectone.core.forms.model.ComponentState
import org.openforis.collectone.core.forms.model.FormState
import org.openforis.collectone.core.forms.model.WebHintAttribute
import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer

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
  fun translatedHint_inTheDefaultLanguage_resolvesTheWebWording() {
    val boundary = FormEngine.initialize(translatedForm).control("/data/boundary")

    assertEquals("Walk or draw the plot boundary.", boundary.hint?.text)
    assertEquals("Draw the plot boundary.", boundary.webHint?.text)
  }

  @Test
  fun translatedHint_inAnotherLanguage_hasNoWebWording() {
    val state = FormEngine.setLanguage(FormEngine.initialize(translatedForm), "fr")
    val boundary = state.control("/data/boundary")

    assertEquals("Parcourez ou dessinez la limite de la parcelle.", boundary.hint?.text)
    assertNull(boundary.webHint)
  }

  @Test
  fun hintMissingInTheActiveLanguage_fallsBackToTheDefaultOne_andResolvesTheWebWording() {
    val state = FormEngine.setLanguage(FormEngine.initialize(translatedForm), "es")
    val boundary = state.control("/data/boundary")

    assertEquals("Walk or draw the plot boundary.", boundary.hint?.text)
    assertEquals("Draw the plot boundary.", boundary.webHint?.text)
  }

  @Test
  fun webHint_roundTripsThroughXForms() {
    val xml = XFormsXmlSerializer.serializeFormDef(form)
    val reread = XFormsXmlSerializer.deserializeFormDef(xml)

    assertTrue("collectone:webHint=\"Draw the plot boundary.\"" in xml, xml)
    val binding = reread.model?.bindings.orEmpty().single { it.field_path == "boundary" }
    assertEquals("Draw the plot boundary.", WebHintAttribute.textOf(binding))
  }

  @Test
  fun webHint_isReadUnderAnyPrefix_andOnlyInTheCollectOneNamespace() {
    val namespace = "http://openforis.org/collect-one/xforms"

    assertTrue(WebHintAttribute.matches(namespace, "c1:webHint"))
    assertTrue(!WebHintAttribute.matches("http://example.org/other", "collectone:webHint"))
    assertTrue(!WebHintAttribute.matches(namespace, "collectone:concept"))
  }

  private fun FormState.control(path: String): ComponentState.ControlState =
    rootComponents.filterIsInstance<ComponentState.ControlState>().single {
      it.canonicalPath == path
    }

  private val form =
    xform(
      model =
        """
        <instance><data id="plots" version="1"><boundary/><centre/><notes/></data></instance>
        <bind nodeset="/data/boundary" type="geoshape"
              collectone:webHint="Draw the plot boundary."/>
        <bind nodeset="/data/centre" type="geopoint" collectone:webHint="Click the plot centre."/>
        <bind nodeset="/data/notes" type="string"/>
        """,
      body =
        """
        <input ref="/data/boundary">
          <label>Boundary</label><hint>Walk or draw the plot boundary.</hint>
        </input>
        <input ref="/data/centre"><label>Centre</label></input>
        <input ref="/data/notes">
          <label>Notes</label><hint>Anything else worth recording.</hint>
        </input>
        """,
    )

  private val translatedForm =
    xform(
      model =
        """
        <itext>
          <translation lang="en" default="true()">
            <text id="/data/boundary:label"><value>Boundary</value></text>
            <text id="/data/boundary:hint"><value>Walk or draw the plot boundary.</value></text>
          </translation>
          <translation lang="fr">
            <text id="/data/boundary:label"><value>Limite</value></text>
            <text id="/data/boundary:hint">
              <value>Parcourez ou dessinez la limite de la parcelle.</value>
            </text>
          </translation>
          <translation lang="es">
            <text id="/data/boundary:label"><value>Límite</value></text>
          </translation>
        </itext>
        <instance><data id="plots" version="1"><boundary/></data></instance>
        <bind nodeset="/data/boundary" type="geoshape"
              collectone:webHint="Draw the plot boundary."/>
        """,
      body =
        """
        <input ref="/data/boundary">
          <label ref="jr:itext('/data/boundary:label')"/>
          <hint ref="jr:itext('/data/boundary:hint')"/>
        </input>
        """,
    )

  private fun xform(model: String, body: String) =
    XFormsXmlSerializer.deserializeFormDef(
      """
      <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml"
              xmlns:jr="http://openrosa.org/javarosa"
              xmlns:collectone="http://openforis.org/collect-one/xforms">
        <h:head>
          <h:title>Plots</h:title>
          <model>$model</model>
        </h:head>
        <h:body>$body</h:body>
      </h:html>
      """
        .trimIndent()
    )
}
