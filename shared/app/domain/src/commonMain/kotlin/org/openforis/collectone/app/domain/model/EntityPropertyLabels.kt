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

import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.LabelDef
import org.openforis.collectone.proto.forms.ViewComponent

/**
 * The labels to show for the properties of a map feature and their values, taken from the questions
 * that write them.
 *
 * A map feature stores each property under its name (a column name such as `shade_species`) and a
 * choice answer as the choice's name (`erythrina_poeppigiana`), not as the text the collector saw.
 * The question behind a property is the one saved to it (`entities:saveto`), or the one named like
 * it when no question has such a binding. Properties no question writes (imported columns) keep
 * their name, and values that aren't choices of the question are shown as stored.
 */
class EntityPropertyLabels private constructor(private val forms: List<FormQuestions>) {
  /** The label of the question behind the property [key], or [key] when there is none. */
  fun label(key: String): String = question(key)?.text?.takeIf { it.isNotBlank() } ?: key

  /**
   * Whether a form writes the property [key]: it holds survey data collectors fill in or a form
   * saves to the feature, rather than a static value the map feature came with (an imported
   * column).
   */
  fun isWrittenByForm(key: String): Boolean {
    if (question(key) != null) return true
    val name = key.trim().lowercase()
    val leaf = leafName(name)
    return forms.any { form ->
      name in form.questionByProperty || (leaf != name && leaf in form.questionByProperty)
    }
  }

  /**
   * The text to show for the [value] of the property [key]: the label of the choice it names, the
   * labels of the choices of a multiple choice answer (stored separated by spaces, as in XForms)
   * separated by commas, or [value] itself.
   */
  fun value(key: String, value: String): String {
    val choices = question(key)?.choices.orEmpty()
    if (choices.isEmpty()) return value
    choices[value]?.let {
      return it
    }
    val selected = value.split(' ').filter { it.isNotEmpty() }
    return if (selected.size > 1 && selected.all { it in choices }) {
      selected.joinToString(", ") { choices.getValue(it) }
    } else {
      value
    }
  }

  private fun question(key: String): Question? {
    val name = key.trim().lowercase()
    val leaf = leafName(name)
    return forms.firstNotNullOfOrNull { form ->
      form.questions[form.questionByProperty[name] ?: name]
        ?: if (leaf != name) form.questions[form.questionByProperty[leaf] ?: leaf] else null
    }
  }

  /** A question's label as its author wrote it ([text]) and its choices' labels by name. */
  private class Question(val text: String, val choices: Map<String, String>)

  /** The questions of a form by name, and the names of the ones saved to a property. */
  private class FormQuestions(
    val questions: Map<String, Question>,
    val questionByProperty: Map<String, String>,
  )

  companion object {
    /** The labels the questions of [formDefs] give; earlier forms win over later ones. */
    fun of(formDefs: List<FormDef>): EntityPropertyLabels =
      EntityPropertyLabels(formDefs.map(::formQuestions))

    private fun formQuestions(formDef: FormDef): FormQuestions {
      val model = formDef.model
      val translations =
        model?.translations?.languages?.let { languages ->
          (languages.firstOrNull { it.is_default } ?: languages.firstOrNull())?.strings
        }
      fun text(label: LabelDef?): String =
        label?.text?.takeIf { it.isNotBlank() }
          ?: label?.text_id?.let { translations?.get(it)?.value_ }.orEmpty()

      // The choices of questions that list them in a secondary instance (`itemset`).
      val instanceChoices =
        model?.secondary_instances.orEmpty().associate { instance ->
          instance.id to
            instance.rows
              .mapNotNull { row ->
                fun field(name: String) = row.fields[name]?.scalar_value?.string_value?.trim()
                val name = field("name")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val label =
                  field("label")?.takeIf { it.isNotEmpty() }
                    ?: field("itextId")?.let { translations?.get(it)?.value_ }
                name to label?.takeIf { it.isNotBlank() }.orEmpty().ifEmpty { name }
              }
              .toMap()
        }

      val questions = mutableMapOf<String, Question>()
      controls(formDef.view?.components.orEmpty()).forEach { control ->
        val choices =
          control.choices.associate { it.value_ to text(it.label).ifEmpty { it.value_ } } +
            control.itemset?.instance_id?.let { instanceChoices[it] }.orEmpty()
        questions.getOrPut(leafName(control.field_ref)) {
          Question(text = text(control.label).trim(), choices = choices)
        }
      }
      return FormQuestions(questions, questionByProperty(model))
    }

    private fun questionByProperty(
      model: org.openforis.collectone.proto.forms.ModelDef?
    ): Map<String, String> = buildMap {
      model
        ?.entities
        .orEmpty()
        .flatMap { it.property_mappings }
        .filter { it.entity_property.isNotBlank() && it.source_field_path.isNotBlank() }
        .forEach { put(it.entity_property.trim().lowercase(), leafName(it.source_field_path)) }
      model
        ?.bindings
        .orEmpty()
        .filter { it.entity_saveto.isNotBlank() }
        .forEach { put(it.entity_saveto.trim().lowercase(), leafName(it.field_path)) }
    }

    private fun controls(components: List<ViewComponent>): List<ControlDef> =
      components.flatMap { component ->
        listOfNotNull(component.control) +
          controls(component.group?.components.orEmpty()) +
          controls(component.repeat?.components.orEmpty())
      }

    private fun leafName(path: String): String = path.trim().substringAfterLast('/').lowercase()
  }
}
