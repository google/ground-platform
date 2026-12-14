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
import kotlin.test.assertIs
import org.openforis.collectone.core.forms.engine.FormSession
import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer

/** The wizard screens [FormRunnerViewModel.buildSteps] derives from a form's state. */
class FormRunnerViewModelBuildStepsTest {

  private val formXml =
    """
    <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml">
      <h:head>
        <h:title>Plot</h:title>
        <model>
          <instance>
            <data id="plot">
              <slope/><aspect/><species/><dbh/><alive/><notes/>
            </data>
          </instance>
          <bind nodeset="/data/slope" type="decimal"/>
          <bind nodeset="/data/aspect" type="string"/>
          <bind nodeset="/data/species" type="string"/>
          <bind nodeset="/data/dbh" type="decimal"/>
          <bind nodeset="/data/alive" type="boolean"/>
          <bind nodeset="/data/notes" type="string" relevant="/data/alive = 'false'"/>
        </model>
      </h:head>
      <h:body>
        <input ref="/data/slope"><label>Slope</label></input>
        <input ref="/data/aspect"><label>Aspect</label></input>
        <select1 ref="/data/species">
          <label>Species</label>
          <item><label>Baobab</label><value>baobab</value></item>
        </select1>
        <input ref="/data/dbh"><label>DBH</label></input>
        <input ref="/data/alive"><label>Alive</label></input>
        <input ref="/data/notes"><label>Notes</label></input>
      </h:body>
    </h:html>
    """
      .trimIndent()

  private fun session() = FormSession(formDef = XFormsXmlSerializer.deserializeFormDef(formXml))

  private fun questionPaths(steps: List<FormWizardStep>) =
    steps.filterIsInstance<FormWizardStep.QuestionStep>().map { it.control.canonicalPath }

  @Test
  fun stepsAlwaysEndWithTheSummary() {
    val steps = FormRunnerViewModel.buildSteps(session().state)

    assertIs<FormWizardStep.SummaryStep>(steps.last())
    assertEquals(1, steps.count { it is FormWizardStep.SummaryStep })
  }

  @Test
  fun everyRelevantQuestion_becomesOneStepInFormOrder() {
    val steps = FormRunnerViewModel.buildSteps(session().state)

    assertEquals(
      listOf("/data/slope", "/data/aspect", "/data/species", "/data/dbh", "/data/alive"),
      questionPaths(steps),
    )
    assertEquals(questionPaths(steps), steps.dropLast(1).map { it.stepKey })
    assertEquals(FormUiText.Verbatim("Slope"), steps.first().title)
  }

  @Test
  fun nonRelevantQuestion_producesNoStep_untilItBecomesRelevant() {
    val session = session()
    assertEquals(
      false,
      "/data/notes" in questionPaths(FormRunnerViewModel.buildSteps(session.state)),
    )

    session.updateBoolean("/data/alive", false)

    val steps = FormRunnerViewModel.buildSteps(session.state)
    assertEquals("/data/notes", questionPaths(steps).last())
    assertIs<FormWizardStep.SummaryStep>(steps.last())
  }

  @Test
  fun viewModelSteps_areBuiltFromItsFormState() {
    val controller = FormRunnerViewModel(formDef = XFormsXmlSerializer.deserializeFormDef(formXml))

    assertEquals(FormRunnerViewModel.buildSteps(controller.formState), controller.steps)
  }
}
