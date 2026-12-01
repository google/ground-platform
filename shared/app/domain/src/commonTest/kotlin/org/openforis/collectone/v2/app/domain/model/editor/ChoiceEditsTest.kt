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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.openforis.collectone.v2.app.domain.model.editor.structure.defaultChoices

class ChoiceEditsTest {
  private fun dataset(
    id: String,
    isMapLayer: Boolean = false,
    isLinkedToThisForm: Boolean = false,
    key: String = "",
    linkedFormKey: String? = null,
    isGenerated: Boolean = false,
  ) =
    EditorDataset(
      id = id,
      displayName = id,
      isMapLayer = isMapLayer,
      keyProperty = "code",
      labelProperty = "name",
      properties = emptyList(),
      isLinkedToThisForm = isLinkedToThisForm,
      key = key,
      linkedFormKey = linkedFormKey,
      isGenerated = isGenerated,
    )

  private fun select(
    key: String = "q1",
    choices: List<EditorChoice> = listOf(EditorChoice("yes", "Yes"), EditorChoice("no", "No")),
    choiceDatasetId: String? = null,
    choiceSource: ChoiceSource = ChoiceSource.MANUAL,
    allowAddEntity: Boolean = false,
    parentQuestionKey: String = "",
  ) =
    EditorQuestion(
      key = key,
      name = key,
      type = EditorQuestionType.SELECT_ONE,
      label = key,
      choices = choices,
      choiceDatasetId = choiceDatasetId,
      choiceSource = choiceSource,
      allowAddEntity = allowAddEntity,
      parentQuestionKey = parentQuestionKey,
    )

  private val fromSpecies =
    select(
      choiceDatasetId = "species",
      choiceSource = ChoiceSource.DATA_TABLE,
      allowAddEntity = true,
    )

  @Test
  fun withChoiceSource_manual_dropsTheDataset_andKeepsOrCreatesChoices() {
    val kept = fromSpecies.withChoiceSource(ChoiceSource.MANUAL, listOf(dataset("species")))
    assertEquals(select(), kept)

    val created =
      fromSpecies.copy(choices = emptyList()).withChoiceSource(ChoiceSource.MANUAL, emptyList())
    assertEquals(defaultChoices(), created.choices)
  }

  @Test
  fun withChoiceSource_dataset_picksTheFirstOfThatKindTheFormDoesNotAddTo() {
    val datasets =
      listOf(
        dataset("visits", isLinkedToThisForm = true),
        dataset("plots", isMapLayer = true),
        dataset("species"),
        dataset("trees"),
      )

    val table = select().withChoiceSource(ChoiceSource.DATA_TABLE, datasets)
    assertEquals(ChoiceSource.DATA_TABLE, table.choiceSource)
    assertEquals("species", table.choiceDatasetId)
    assertEquals(
      "plots",
      select().withChoiceSource(ChoiceSource.MAP_LAYER, datasets).choiceDatasetId,
    )
  }

  @Test
  fun withChoiceSource_dataset_keepsTheCurrentOne_fallsBackToTheFormsOwn_orLeavesItUnset() {
    val datasets = listOf(dataset("species"), dataset("trees"))
    val current = select(choiceDatasetId = "trees", choiceSource = ChoiceSource.MAP_LAYER)
    assertEquals(
      "trees",
      current.withChoiceSource(ChoiceSource.DATA_TABLE, datasets).choiceDatasetId,
    )

    val own = listOf(dataset("visits", isLinkedToThisForm = true))
    assertEquals("visits", select().withChoiceSource(ChoiceSource.DATA_TABLE, own).choiceDatasetId)

    val unset = select().withChoiceSource(ChoiceSource.MAP_LAYER, datasets)
    assertEquals(ChoiceSource.MAP_LAYER, unset.choiceSource)
    assertNull(unset.choiceDatasetId)
  }

  @Test
  fun withChoiceSource_keepsAddingFeaturesOnlyWhereTheNewDatasetAcceptsThem() {
    fun allowAddOn(layer: EditorDataset?): Boolean =
      fromSpecies
        .withChoiceSource(ChoiceSource.MAP_LAYER, listOfNotNull(dataset("species"), layer))
        .allowAddEntity

    assertTrue(allowAddOn(dataset("plots", isMapLayer = true)))
    assertTrue(allowAddOn(dataset("plots", isMapLayer = true, key = "p", linkedFormKey = "other")))
    assertFalse(allowAddOn(dataset("plots", isMapLayer = true, key = "p")))
    assertFalse(allowAddOn(dataset("plots", isMapLayer = true, isGenerated = true)))
    assertFalse(allowAddOn(null))
    assertFalse(
      select()
        .withChoiceSource(ChoiceSource.MAP_LAYER, listOf(dataset("plots", true)))
        .allowAddEntity
    )
  }

  @Test
  fun withChoiceDataset_followsTheDatasetsKind_andNullGoesBackToManual() {
    val datasets = listOf(dataset("species"), dataset("plots", isMapLayer = true, key = "p"))

    val layer = fromSpecies.withChoiceDataset("plots", datasets)
    assertEquals(ChoiceSource.MAP_LAYER, layer.choiceSource)
    assertEquals("plots", layer.choiceDatasetId)
    assertFalse(layer.allowAddEntity)

    assertEquals(
      ChoiceSource.DATA_TABLE,
      select().withChoiceDataset("species", datasets).choiceSource,
    )

    val manual = fromSpecies.withChoiceDataset(null, datasets)
    assertEquals(ChoiceSource.MANUAL, manual.choiceSource)
    assertNull(manual.choiceDatasetId)
    assertFalse(manual.allowAddEntity)
  }

  @Test
  fun withChoiceDataset_unknownDataset_keepsADatasetSourceOrAssumesAMapLayer() {
    val fromManual = select().withChoiceDataset("new", emptyList())
    assertEquals(ChoiceSource.MAP_LAYER, fromManual.choiceSource)
    assertEquals("new", fromManual.choiceDatasetId)

    val fromTable = fromSpecies.withChoiceDataset("new", emptyList())
    assertEquals(ChoiceSource.DATA_TABLE, fromTable.choiceSource)
    assertTrue(fromTable.allowAddEntity)
  }

  @Test
  fun withAllowAddEntity_onlyAppliesToChoicesFromADataset() {
    assertTrue(fromSpecies.copy(allowAddEntity = false).withAllowAddEntity(true).allowAddEntity)
    val manual = select()
    assertSame(manual, manual.withAllowAddEntity(true))
    val text = EditorQuestion("q", "q", EditorQuestionType.TEXT, "Q", choiceDatasetId = "species")
    assertSame(text, text.withAllowAddEntity(true))
  }

  @Test
  fun withLabel_defaultLanguage_valueFollowsTheLabelUntilItWasCustomized() {
    assertEquals(
      EditorChoice("yes_many", "Yes, many"),
      EditorChoice("yes", "Yes").withLabel("Yes, many", "EN", "en"),
    )
    assertEquals(
      EditorChoice("n", "Never"),
      EditorChoice("n", "No way").withLabel("Never", "en", "en"),
    )
  }

  @Test
  fun withLabel_otherLanguage_onlySetsTheTranslation() {
    assertEquals(
      EditorChoice("yes", "Yes", labelTranslations = mapOf("es" to "Sí")),
      EditorChoice("yes", "Yes").withLabel("Sí", "es", "en"),
    )
  }

  @Test
  fun addingChoice_numbersTheOptionPastTheOnesTaken() {
    val question =
      select(choices = listOf(EditorChoice("option_1", "A"), EditorChoice("option_3", "B")))

    val added = question.addingChoice().addingChoice()

    assertEquals(
      listOf(EditorChoice("option_4", "Option 4"), EditorChoice("option_5", "Option 5")),
      added.choices.drop(2),
    )
    assertEquals(
      listOf(EditorChoice("option_1", "Option 1")),
      select(choices = emptyList()).addingChoice().choices,
    )
  }

  @Test
  fun hasOnlyPlaceholderChoices_looksAtTheValuesOnly() {
    val placeholders = listOf(EditorChoice("option_1", "One"), EditorChoice("option_2", "Two"))
    assertTrue(select(choices = placeholders).hasOnlyPlaceholderChoices)
    assertFalse(select(choices = placeholders.reversed()).hasOnlyPlaceholderChoices)
    assertFalse(select(choices = emptyList()).hasOnlyPlaceholderChoices)
  }

  @Test
  fun withImportedChoices_replaces_orAppendsTheOnesNotThereYet() {
    val imported = listOf(EditorChoice("no", "Nope"), EditorChoice("maybe", "Maybe"))

    assertEquals(imported, select().withImportedChoices(imported, append = false).choices)
    assertEquals(
      listOf(EditorChoice("yes", "Yes"), EditorChoice("no", "No"), EditorChoice("maybe", "Maybe")),
      select().withImportedChoices(imported, append = true).choices,
    )
    val placeholders = select(choices = defaultChoices())
    assertEquals(imported, placeholders.withImportedChoices(imported, append = true).choices)
    val question = select()
    assertSame(question, question.withImportedChoices(emptyList(), append = false))
  }

  @Test
  fun withChoiceReplaced_renamedValue_isFollowedByEverythingThatReferredToIt() {
    val child =
      select(
        key = "q2",
        choices = listOf(EditorChoice("a", "A", parentValue = "yes"), EditorChoice("b", "B")),
        parentQuestionKey = "q1",
      )
    val shown =
      EditorQuestion(
        "q3",
        "q3",
        EditorQuestionType.TEXT,
        "Q3",
        relevance = EditorRelevance("q1", RelevanceOperator.EQUALS, "yes"),
      )
    val unrelated =
      select(key = "q4", choices = listOf(EditorChoice("c", "C", parentValue = "yes")))
    val rules =
      listOf(
        EditorStatusRule(StatusConditionSubject.QUESTION, questionKey = "q1", value = "yes"),
        EditorStatusRule(StatusConditionSubject.QUESTION, questionKey = "q2", value = "yes"),
        EditorStatusRule(StatusConditionSubject.ENTITY_PROPERTY, questionKey = "q1", value = "yes"),
      )
    val form =
      EditorForm(
        "f",
        "F",
        listOf(select(), child, shown, unrelated),
        saveTo = EditorSaveTo(status = EditorStatusConfig(rules = rules)),
      )

    val edited = form.withChoiceReplaced("q1", 0, EditorChoice("si", "Sí"))

    assertEquals(
      listOf(EditorChoice("si", "Sí"), EditorChoice("no", "No")),
      edited.find("q1")?.choices,
    )
    assertEquals(listOf("si", ""), edited.find("q2")?.choices?.map { it.parentValue })
    assertEquals("si", edited.find("q3")?.relevance?.value)
    assertEquals(unrelated, edited.find("q4"))
    assertEquals(listOf("si", "yes", "yes"), edited.saveTo.status.rules.map { it.value })
  }

  @Test
  fun withChoiceReplaced_sameValue_onlyChangesThatChoice_andUnknownTargetsChangeNothing() {
    val form = EditorForm("f", "F", listOf(select()))

    assertEquals(
      form.copy(
        questions =
          listOf(select(choices = listOf(EditorChoice("yes", "Yep"), EditorChoice("no", "No"))))
      ),
      form.withChoiceReplaced("q1", 0, EditorChoice("yes", "Yep")),
    )
    assertSame(form, form.withChoiceReplaced("q1", 2, EditorChoice("x", "X")))
    assertSame(form, form.withChoiceReplaced("missing", 0, EditorChoice("x", "X")))
  }

  @Test
  fun storedHex_isUppercase_andNullForAnythingElse() {
    assertEquals("#1A73E8", ChoiceColors.storedHex("#1a73e8"))
    assertNull(ChoiceColors.storedHex("blue"))
    assertNull(ChoiceColors.storedHex("#12345"))
  }

  @Test
  fun isAcceptedForChoice_needsASmallImage() {
    assertTrue(EditorChoiceImage("image/png", "AAAA").isAcceptedForChoice)
    assertFalse(EditorChoiceImage("text/plain", "AAAA").isAcceptedForChoice)
    val tooBig = "A".repeat((EditorChoiceImage.MAX_BYTES / 3 + 1) * 4)
    assertFalse(EditorChoiceImage("image/png", tooBig).isAcceptedForChoice)
  }
}
