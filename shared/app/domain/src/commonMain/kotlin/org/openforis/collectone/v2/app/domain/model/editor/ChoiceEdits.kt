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
package org.openforis.collectone.v2.app.domain.model.editor

import org.openforis.collectone.v2.app.domain.model.editor.structure.defaultChoices
import org.openforis.collectone.v2.app.domain.model.editor.structure.withChoiceValueRenamed

// Edits to a select question's choices and to where they come from (a manual list, a Map layer, or
// a Data table), as functions of the question, the choice, or the Form.

/** Values of the two options a new select question starts with. */
private val PLACEHOLDER_CHOICE_VALUES = listOf("option_1", "option_2")

/** Whether the question still has just the two options a new select question starts with. */
val EditorQuestion.hasOnlyPlaceholderChoices: Boolean
  get() = choices.map { it.value } == PLACEHOLDER_CHOICE_VALUES

/**
 * Whether collectors can add a feature to this dataset while answering a choice question: never to
 * a generated one, otherwise when another Form adds its features or it isn't saved in the survey
 * yet (blank [EditorDataset.key]).
 */
private val EditorDataset.acceptsFeaturesFromChoices: Boolean
  get() = !isGenerated && (hasCreationForm || key.isEmpty())

/**
 * This question taking its choices from [source].
 *
 * A manual list drops the dataset and starts with the two placeholder options when it has none. A
 * Map layer or Data table source keeps the current dataset when it is of that kind, otherwise picks
 * the first of [datasets] of that kind that this Form doesn't add features to (or, when there is no
 * other, the first of that kind at all), and leaves the dataset unset when there is none. Adding
 * features from the question stays on only when the chosen dataset accepts them.
 */
fun EditorQuestion.withChoiceSource(
  source: ChoiceSource,
  datasets: List<EditorDataset>,
): EditorQuestion =
  when (source) {
    ChoiceSource.MANUAL ->
      copy(
        choiceSource = ChoiceSource.MANUAL,
        choiceDatasetId = null,
        allowAddEntity = false,
        choices = if (choices.isEmpty()) defaultChoices() else choices,
      )
    ChoiceSource.MAP_LAYER,
    ChoiceSource.DATA_TABLE -> {
      val wantMapLayer = source == ChoiceSource.MAP_LAYER
      val candidates =
        datasets
          .filterNot { it.isLinkedToThisForm }
          .filter { it.isMapLayer == wantMapLayer }
          .ifEmpty { datasets.filter { it.isMapLayer == wantMapLayer } }
      val currentId = choiceDatasetId?.takeIf { id -> candidates.any { it.id == id } }
      val nextId = currentId ?: candidates.firstOrNull()?.id
      val nextDataset = candidates.firstOrNull { it.id == nextId }
      copy(
        choiceSource = source,
        choiceDatasetId = nextId,
        allowAddEntity =
          allowAddEntity && nextDataset != null && nextDataset.acceptsFeaturesFromChoices,
      )
    }
  }

/**
 * This question taking its choices from dataset [datasetId] of [datasets], or from its manual list
 * when `null`. The source follows the dataset's kind; for an ID not in [datasets] (a dataset being
 * created) it keeps a dataset source and otherwise assumes a Map layer. Adding features from the
 * question stays on only when the dataset accepts them or isn't known yet.
 */
fun EditorQuestion.withChoiceDataset(
  datasetId: String?,
  datasets: List<EditorDataset>,
): EditorQuestion {
  val dataset = datasetId?.let { id -> datasets.firstOrNull { it.id == id } }
  val source =
    when {
      datasetId == null -> ChoiceSource.MANUAL
      dataset != null -> if (dataset.isMapLayer) ChoiceSource.MAP_LAYER else ChoiceSource.DATA_TABLE
      choiceSource.isDataset -> choiceSource
      else -> ChoiceSource.MAP_LAYER
    }
  return copy(
    choiceSource = source,
    choiceDatasetId = datasetId,
    allowAddEntity =
      allowAddEntity &&
        datasetId != null &&
        (dataset == null || dataset.acceptsFeaturesFromChoices),
  )
}

/**
 * This question with adding features from it turned on or off. Only a choice question that takes
 * its choices from a dataset can add features; any other question is returned unchanged.
 */
fun EditorQuestion.withAllowAddEntity(allow: Boolean): EditorQuestion =
  if (!type.hasChoices || !usesDatasetChoices) this else copy(allowAddEntity = allow)

/**
 * This choice with its label in [language] set to [label]. In [defaultLanguage] the value (what
 * submissions store) follows the label while it still is the slug of the previous label, and is
 * kept once it was edited by hand; in any other language only the translation changes.
 */
fun EditorChoice.withLabel(label: String, language: String, defaultLanguage: String): EditorChoice =
  if (language.equals(defaultLanguage, ignoreCase = true)) {
    val newValue = if (value == slugify(this.label, value)) slugify(label, value) else value
    copy(value = newValue, label = label)
  } else {
    withLabelIn(language, defaultLanguage, label)
  }

/**
 * This question with one more choice, `option_<n>`, numbered from one past the number of choices
 * and skipping values already taken.
 */
fun EditorQuestion.addingChoice(): EditorQuestion {
  val taken = choices.map { it.value }.toSet()
  var n = choices.size + 1
  while ("option_$n" in taken) n++
  return copy(choices = choices + EditorChoice("option_$n", "Option $n"))
}

/**
 * This question with [imported] choices. They replace its choices, unless [append] is set and the
 * question has choices of its own (more than the two placeholder options): then those not already
 * there by value are added after them. An empty [imported] list changes nothing.
 */
fun EditorQuestion.withImportedChoices(
  imported: List<EditorChoice>,
  append: Boolean,
): EditorQuestion {
  if (imported.isEmpty()) return this
  val shouldAppend = append && !hasOnlyPlaceholderChoices
  val newChoices =
    if (shouldAppend) {
      val existingValues = choices.map { it.value }.toSet()
      choices + imported.filterNot { it.value in existingValues }
    } else {
      imported
    }
  return copy(choices = newChoices)
}

/**
 * This Form with choice [index] of question [key] replaced by [choice]. When the choice's value
 * changed, what referred to the old value follows it (see [withChoiceValueRenamed]). An unknown
 * question or index changes nothing.
 */
fun EditorForm.withChoiceReplaced(key: String, index: Int, choice: EditorChoice): EditorForm {
  val question = find(key) ?: return this
  val old = question.choices.getOrNull(index) ?: return this
  val choices = question.choices.toMutableList().apply { set(index, choice) }
  return copy(questions = questions.map { if (it.key == key) it.copy(choices = choices) else it })
    .withChoiceValueRenamed(key, old.value, choice.value)
}

/** [hex] as a choice stores it: upper-case `#RRGGBB`, or `null` when it isn't such a color. */
fun ChoiceColors.storedHex(hex: String): String? = hex.uppercase().takeIf(::isValidHex)

/**
 * Whether this image can be attached to a choice: an image no larger than
 * [EditorChoiceImage.MAX_BYTES].
 */
val EditorChoiceImage.isAcceptedForChoice: Boolean
  get() = sizeBytes <= EditorChoiceImage.MAX_BYTES && mimeType.startsWith("image/")
