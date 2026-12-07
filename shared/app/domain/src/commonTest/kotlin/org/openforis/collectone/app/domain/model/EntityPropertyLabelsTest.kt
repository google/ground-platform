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
package org.openforis.collectone.app.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import openforis.collectone.v1.forms.ChoiceItem
import openforis.collectone.v1.forms.ControlDef
import openforis.collectone.v1.forms.ControlType
import openforis.collectone.v1.forms.EntityDeclaration
import openforis.collectone.v1.forms.EntityPropertyMapping
import openforis.collectone.v1.forms.FieldBinding
import openforis.collectone.v1.forms.FormDef
import openforis.collectone.v1.forms.GroupDef
import openforis.collectone.v1.forms.LabelDef
import openforis.collectone.v1.forms.ModelDef
import openforis.collectone.v1.forms.ViewComponent
import openforis.collectone.v1.forms.ViewDef

class EntityPropertyLabelsTest {

  private fun choice(name: String, label: String) =
    ChoiceItem(value_ = name, label = LabelDef(text = label))

  private fun question(path: String, label: String, vararg choices: ChoiceItem) =
    ViewComponent(
      control =
        ControlDef(
          field_ref = path,
          type = ControlType.CONTROL_SELECT_ONE,
          label = LabelDef(text = label),
          choices = choices.toList(),
        )
    )

  private val shadeSpecies =
    question(
      "/data/shade_species_choice",
      "Dominant shade species",
      choice("erythrina_poeppigiana", "Erythrina poeppigiana"),
      choice("inga_edulis", "Inga edulis"),
    )

  private fun form(vararg components: ViewComponent, bindings: List<FieldBinding> = emptyList()) =
    FormDef(
      model = ModelDef(bindings = bindings),
      view = ViewDef(components = components.toList()),
    )

  @Test
  fun aPropertyNamedLikeAQuestion_showsTheQuestionsLabel() {
    val labels = EntityPropertyLabels.of(listOf(form(shadeSpecies)))

    assertEquals("Dominant shade species", labels.label("shade_species_choice"))
  }

  @Test
  fun aPropertyAQuestionIsSavedTo_showsThatQuestionsLabel() {
    val labels =
      EntityPropertyLabels.of(
        listOf(
          form(
            shadeSpecies,
            bindings =
              listOf(
                FieldBinding(
                  field_path = "/data/shade_species_choice",
                  entity_saveto = "shade_species",
                )
              ),
          )
        )
      )

    assertEquals("Dominant shade species", labels.label("shade_species"))
    assertEquals("Inga edulis", labels.value("shade_species", "inga_edulis"))
  }

  @Test
  fun aQuestionInsideAGroup_isFound() {
    val labels =
      EntityPropertyLabels.of(
        listOf(form(ViewComponent(group = GroupDef(components = listOf(shadeSpecies)))))
      )

    assertEquals("Dominant shade species", labels.label("shade_species_choice"))
  }

  @Test
  fun aPropertyNoQuestionWrites_keepsItsName() {
    val labels = EntityPropertyLabels.of(listOf(form(shadeSpecies)))

    assertEquals("owner_name", labels.label("owner_name"))
    assertEquals("Amina", labels.value("owner_name", "Amina"))
  }

  @Test
  fun onlyPropertiesAQuestionWrites_areWrittenByAForm() {
    val labels =
      EntityPropertyLabels.of(
        listOf(
          form(
            shadeSpecies,
            bindings =
              listOf(
                FieldBinding(
                  field_path = "/data/shade_species_choice",
                  entity_saveto = "shade_species",
                )
              ),
          )
        )
      )

    assertTrue(labels.isWrittenByForm("shade_species"))
    assertTrue(labels.isWrittenByForm("shade_species_choice"))
    assertFalse(labels.isWrittenByForm("owner_name"))
  }

  @Test
  fun propertiesMappedByEntityDeclaration_areWrittenByFormAndShowQuestionLabels() {
    val formDef =
      FormDef(
        model =
          ModelDef(
            entities =
              listOf(
                EntityDeclaration(
                  dataset = "plots",
                  property_mappings =
                    listOf(
                      EntityPropertyMapping(
                        entity_property = "shade_species",
                        source_field_path = "/data/shade_species_choice",
                      )
                    ),
                )
              )
          ),
        view = ViewDef(components = listOf(shadeSpecies)),
      )
    val labels = EntityPropertyLabels.of(listOf(formDef))

    assertTrue(labels.isWrittenByForm("shade_species"))
    assertEquals("Dominant shade species", labels.label("shade_species"))
    assertEquals("Inga edulis", labels.value("shade_species", "inga_edulis"))
  }

  @Test
  fun calculatedSaveToPropertiesWithoutControl_areStillWrittenByForm() {
    val labels =
      EntityPropertyLabels.of(
        listOf(
          form(
            bindings =
              listOf(
                FieldBinding(
                  field_path = "/data/computed_score",
                  entity_saveto = "risk_score",
                )
              )
          )
        )
      )

    assertTrue(labels.isWrittenByForm("risk_score"))
    assertFalse(labels.isWrittenByForm("owner_name"))
  }

  @Test
  fun nestedSectionPathProperty_matchesItsQuestionLabelAndIsWrittenByForm() {
    val labels = EntityPropertyLabels.of(listOf(form(shadeSpecies)))

    assertTrue(labels.isWrittenByForm("section_1/shade_species_choice"))
    assertEquals("Dominant shade species", labels.label("section_1/shade_species_choice"))
  }

  @Test
  fun aChoiceAnswer_showsTheChoicesLabel() {
    val labels = EntityPropertyLabels.of(listOf(form(shadeSpecies)))

    assertEquals(
      "Erythrina poeppigiana",
      labels.value("shade_species_choice", "erythrina_poeppigiana"),
    )
  }

  @Test
  fun aMultipleChoiceAnswer_showsTheLabelsOfAllItsChoices() {
    val labels = EntityPropertyLabels.of(listOf(form(shadeSpecies)))

    assertEquals(
      "Inga edulis, Erythrina poeppigiana",
      labels.value("shade_species_choice", "inga_edulis erythrina_poeppigiana"),
    )
  }

  @Test
  fun aValueThatIsNotAChoice_isShownAsStored() {
    val labels = EntityPropertyLabels.of(listOf(form(shadeSpecies)))

    assertEquals("other tree", labels.value("shade_species_choice", "other tree"))
  }
}
