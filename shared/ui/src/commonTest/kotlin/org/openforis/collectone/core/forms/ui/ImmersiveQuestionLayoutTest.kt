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
package org.openforis.collectone.core.forms.ui

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer

/** Which steps the mobile runner shows filling the screen ([isImmersiveQuestionStep]). */
class ImmersiveQuestionLayoutTest {

  private fun controller(binds: String, body: String): FormRunnerViewModel =
    FormRunnerViewModel(
      formDef =
        XFormsXmlSerializer.deserializeFormDef(
          """
          <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml">
            <h:head>
              <h:title>Plot Survey</h:title>
              <model>
                <instance><data id="plots" version="1"><a/><b/></data></instance>
                $binds
              </model>
            </h:head>
            <h:body>$body</h:body>
          </h:html>
          """
            .trimIndent()
        )
    )

  private fun singleQuestion(type: String, bindAttributes: String = ""): FormRunnerViewModel =
    controller(
      binds = """<bind nodeset="/data/a" type="$type" $bindAttributes/>""",
      body = """<input ref="/data/a"><label>A</label></input>""",
    )

  @Test
  fun geometryQuestions_areImmersive() {
    listOf("geopoint", "geotrace", "geoshape").forEach { type ->
      assertTrue(isImmersiveQuestionStep(singleQuestion(type).currentStep), type)
    }
  }

  @Test
  fun otherQuestions_areNot() {
    assertFalse(isImmersiveQuestionStep(singleQuestion("string").currentStep))
  }

  @Test
  fun readOnlyGeometryQuestion_showsNoMap_soItIsNot() {
    val step = singleQuestion("geopoint", """readonly="true()"""").currentStep

    assertFalse(isImmersiveQuestionStep(step))
  }

  @Test
  fun geometryQuestionTheVariantCannotCollect_isNot() {
    val step = singleQuestion("geopoint").currentStep
    val incompatibleVariant =
      FormVariant.entries.firstOrNull {
        incompatibleQuestionTypeForVariant((step as FormWizardStep.QuestionStep).control, it) !=
          null
      } ?: return

    assertFalse(isImmersiveQuestionStep(step, incompatibleVariant))
  }

  @Test
  fun pageGroupHoldingAGeometryQuestion_scrolls_soItIsNot() {
    val step =
      controller(
          binds =
            """
            <bind nodeset="/data/a" type="geopoint"/>
            <bind nodeset="/data/b" type="string"/>
            """,
          body =
            """
            <group appearance="field-list">
              <label>Plot</label>
              <input ref="/data/a"><label>A</label></input>
              <input ref="/data/b"><label>B</label></input>
            </group>
            """,
        )
        .currentStep

    assertTrue(step is FormWizardStep.FieldListGroupStep)
    assertFalse(isImmersiveQuestionStep(step))
  }

  @Test
  fun summaryStep_isNot() {
    val controller = singleQuestion("geopoint")

    assertFalse(isImmersiveQuestionStep(controller.steps.last()))
  }
}
