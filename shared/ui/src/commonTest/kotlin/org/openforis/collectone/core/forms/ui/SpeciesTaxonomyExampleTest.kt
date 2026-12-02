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
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import openforis.collectone.v1.forms.ControlType
import org.openforis.collectone.core.forms.model.ComponentState
import org.openforis.collectone.core.forms.ui.choice.CascadingSelects

/**
 * The species question of the [WorkbenchExampleForm.ALL_FIELD_TYPES] example: cascading
 * multi-selects over a made-up taxonomy (genus, then species, then subspecies), each with an
 * "Other" choice that reveals a text question.
 */
class SpeciesTaxonomyExampleTest {
  private val genus = "/data/species_taxonomy/taxon_genus"
  private val species = "/data/species_taxonomy/taxon_species"
  private val subspecies = "/data/species_taxonomy/taxon_subspecies"

  private fun controller() =
    FormRunnerViewModel(formDef = WorkbenchExampleForm.ALL_FIELD_TYPES.formDefinition.proto)

  private fun FormRunnerViewModel.control(path: String): ComponentState.ControlState {
    fun walk(components: List<ComponentState>): ComponentState.ControlState? {
      for (component in components) {
        when (component) {
          is ComponentState.ControlState -> if (component.canonicalPath == path) return component
          is ComponentState.GroupState ->
            walk(component.children)?.let {
              return it
            }
          is ComponentState.RepeatGroupState ->
            component.instances.forEach { instance ->
              walk(instance.children)?.let {
                return it
              }
            }
        }
      }
      return null
    }
    return checkNotNull(walk(formState.rootComponents)) { "No question at $path" }
  }

  private fun FormRunnerViewModel.optionValues(path: String) =
    control(path).options.map { it.value }

  private fun FormRunnerViewModel.selected(path: String) =
    CascadingSelects.selectedValues(formState.findFieldState(path))

  @Test
  fun everyLevelIsAMultipleSelectQuestion() {
    val controller = controller()
    for (path in listOf(genus, species, subspecies)) {
      assertEquals(ControlType.CONTROL_SELECT_MULTIPLE, controller.control(path).controlDef.type)
    }
    assertEquals(listOf("arborea", "lumifolia", "other"), controller.optionValues(genus))
  }

  @Test
  fun eachLevelListsTheChildrenOfTheLevelAbove() {
    val controller = controller()
    assertFalse(controller.control(species).isRelevant, "species waits for a genus")

    controller.updateMultiSelect(genus, listOf("arborea"))
    assertTrue(controller.control(species).isRelevant)
    assertEquals(
      listOf("arborea_alta", "arborea_rubra", "other"),
      controller.optionValues(species),
    )
    assertFalse(controller.control(subspecies).isRelevant, "subspecies waits for a species")

    controller.updateMultiSelect(genus, listOf("arborea", "lumifolia"))
    assertEquals(
      listOf("arborea_alta", "arborea_rubra", "lumifolia_nana", "lumifolia_vera", "other"),
      controller.optionValues(species),
    )

    controller.updateMultiSelect(species, listOf("arborea_alta", "lumifolia_vera"))
    assertEquals(
      listOf(
        "arborea_alta_australis",
        "arborea_alta_borealis",
        "lumifolia_vera_montana",
        "lumifolia_vera_riparia",
        "other",
      ),
      controller.optionValues(subspecies),
    )
  }

  @Test
  fun otherRevealsATextQuestionAtEveryLevel() {
    val controller = controller()
    val levels =
      listOf(genus to "arborea", species to "arborea_alta", subspecies to "arborea_alta_borealis")
    for ((path, listedValue) in levels) {
      val otherPath = "${path}_other"
      controller.updateMultiSelect(path, listOf(listedValue))
      assertFalse(controller.control(otherPath).isRelevant, "$otherPath without Other")

      controller.updateMultiSelect(path, listOf(listedValue, "other"))
      assertTrue(controller.control(otherPath).isRelevant, "$otherPath with Other")
      controller.updateString(otherPath, "Silvestra")
      assertEquals(
        "Silvestra",
        controller.formState.findFieldState(otherPath)?.value?.scalar_value?.string_value,
      )
    }
    // "Other" alone at one level still leads to the next, which then only offers "Other".
    val otherOnly = controller()
    otherOnly.updateMultiSelect(genus, listOf("other"))
    assertEquals(listOf("other"), otherOnly.optionValues(species))
  }

  @Test
  fun deselectingAParentDropsTheChoicesUnderIt() {
    val controller = controller()
    controller.updateMultiSelect(genus, listOf("arborea", "lumifolia"))
    controller.updateMultiSelect(species, listOf("arborea_alta", "lumifolia_vera", "other"))
    controller.updateMultiSelect(
      subspecies,
      listOf("arborea_alta_borealis", "lumifolia_vera_riparia"),
    )

    controller.updateMultiSelect(genus, listOf("lumifolia"))

    assertEquals(listOf("lumifolia_vera", "other"), controller.selected(species))
    assertEquals(listOf("lumifolia_vera_riparia"), controller.selected(subspecies))
  }

  @Test
  fun sampleSubmissionAnswersTheTaxonomy() {
    val example = WorkbenchExampleForm.ALL_FIELD_TYPES
    val controller =
      FormRunnerViewModel(
        formDef = example.formDefinition.proto,
        existingRecord = example.sampleRecordInstance.proto,
      )
    assertEquals(listOf("arborea", "other"), controller.selected(genus))
    assertEquals(listOf("arborea_alta", "arborea_rubra"), controller.selected(species))
    assertEquals(listOf("arborea_alta_borealis"), controller.selected(subspecies))
    assertEquals(
      "Silvestra",
      controller.formState.findFieldState("${genus}_other")?.value?.scalar_value?.string_value,
    )
  }
}
