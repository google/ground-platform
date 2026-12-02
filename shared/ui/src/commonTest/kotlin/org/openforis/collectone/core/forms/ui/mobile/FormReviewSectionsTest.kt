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
package org.openforis.collectone.core.forms.ui.mobile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer
import org.openforis.collectone.core.forms.ui.FormRunnerViewModel
import org.openforis.collectone.core.forms.ui.FormUiText

/** How the review screen groups a form's questions into cards ([buildReviewSections]). */
class FormReviewSectionsTest {

  /**
   * A standalone question in a group, a page group (`field-list`), and a repeat whose entries hold
   * a question and a page group.
   */
  private fun treeSurvey(): FormRunnerViewModel =
    FormRunnerViewModel(
      formDef =
        XFormsXmlSerializer.deserializeFormDef(
          """
          <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml">
            <h:head>
              <h:title>Tree Survey</h:title>
              <model>
                <instance>
                  <data id="trees" version="1">
                    <site><plot_name/></site>
                    <weather><sky/><wind/></weather>
                    <tree><species/><size><height_m/><girth_cm/></size></tree>
                  </data>
                </instance>
                <bind nodeset="/data/site/plot_name" type="string"/>
                <bind nodeset="/data/weather/sky" type="string"/>
                <bind nodeset="/data/weather/wind" type="string"/>
                <bind nodeset="/data/tree/species" type="string"/>
                <bind nodeset="/data/tree/size/height_m" type="decimal"/>
                <bind nodeset="/data/tree/size/girth_cm" type="decimal"/>
              </model>
            </h:head>
            <h:body>
              <group ref="/data/site">
                <label>Site</label>
                <input ref="/data/site/plot_name"><label>Plot name</label></input>
              </group>
              <group ref="/data/weather" appearance="field-list">
                <label>Weather</label>
                <input ref="/data/weather/sky"><label>Sky</label></input>
                <input ref="/data/weather/wind"><label>Wind</label></input>
              </group>
              <group ref="/data/tree">
                <label>Tree</label>
                <repeat nodeset="/data/tree">
                  <input ref="/data/tree/species"><label>Species</label></input>
                  <group ref="/data/tree/size" appearance="field-list">
                    <label>Size</label>
                    <input ref="/data/tree/size/height_m"><label>Height (m)</label></input>
                    <input ref="/data/tree/size/girth_cm"><label>Girth (cm)</label></input>
                  </group>
                </repeat>
              </group>
            </h:body>
          </h:html>
          """
            .trimIndent()
        )
    )

  private fun FormRunnerViewModel.withTreeEntries(count: Int): FormRunnerViewModel = apply {
    val existing = steps.mapNotNull { it.repeatContext?.instancePath }.distinct().size
    repeat(count - existing) { addRepeatInstanceAndOpen("/data/tree") }
  }

  @Test
  fun standaloneQuestion_isACardOfItsOwn_withItsGroupsAsContext() {
    val sections = buildReviewSections(treeSurvey().steps)

    val plotName = sections.first()
    assertNull(plotName.title)
    assertEquals(listOf("Plot name"), plotName.questions.map { it.label })
    assertEquals(listOf("Site"), plotName.questions.single().context)
  }

  @Test
  fun pageGroup_isOneCardTitledWithTheGroup_holdingAllItsQuestions() {
    val sections = buildReviewSections(treeSurvey().steps)

    val weather = sections.single { it.title == FormUiText.Verbatim("Weather") }
    assertEquals(listOf("Sky", "Wind"), weather.questions.map { it.label })
    assertEquals(emptyList(), weather.questions.flatMap { it.context })
  }

  @Test
  fun everyRepeatEntry_isItsOwnCard_holdingTheEntrysQuestions() {
    val controller = treeSurvey().withTreeEntries(2)

    val sections = buildReviewSections(controller.steps)
    val entries = sections.filter { it.key.startsWith("entry:") }

    assertEquals(2, entries.size)
    assertEquals(2, entries.map { it.title }.distinct().size)
    entries.forEach { entry ->
      assertEquals(listOf("Species", "Height (m)", "Girth (cm)"), entry.questions.map { it.label })
      // The entry's own title is the card's, so only the page group inside it is left as context.
      assertEquals(
        listOf(emptyList(), listOf("Size"), listOf("Size")),
        entry.questions.map { it.context },
      )
    }
    // Each question of the form is listed exactly once.
    assertEquals(
      sections.flatMap { it.questions }.map { it.control.canonicalPath }.distinct().size,
      sections.sumOf { it.questions.size },
    )
    assertEquals(1 + 2 + 2 * 3, sections.sumOf { it.questions.size })
  }

  @Test
  fun repeatWithoutEntries_addsNoCard() {
    val sections = buildReviewSections(treeSurvey().steps)

    assertEquals(0, sections.count { it.key.startsWith("entry:") })
    assertEquals(2, sections.size)
  }
}
