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
package org.openforis.collectone.app.domain.model.editor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import org.openforis.collectone.app.domain.model.FormAvailability

class FormSaveToEditsTest {
  private fun dataset(id: String, isMapLayer: Boolean, rows: List<EditorDatasetRow> = emptyList()) =
    EditorDataset(
      id = id,
      displayName = id,
      isMapLayer = isMapLayer,
      keyProperty = "code",
      labelProperty = "name",
      properties = emptyList(),
      rows = rows,
    )

  private val updatesSelectedPlot =
    EditorSaveTo(
      mode = SaveToMode.UPDATE,
      targetDatasetId = "plots",
      idSource = EntityIdSource.SELECTED_FEATURE,
    )

  private fun question(key: String, type: EditorQuestionType = EditorQuestionType.TEXT) =
    EditorQuestion(key, key, type, key)

  private fun form(vararg questions: EditorQuestion, status: EditorStatusConfig? = null) =
    EditorForm(
      "f",
      "F",
      questions.toList(),
      saveTo = status?.let { EditorSaveTo(status = it) } ?: EditorSaveTo(),
    )

  /** A Form on mobile and web that updates the plot selected on the map. */
  private val plotForm =
    EditorForm(
      "f",
      "F",
      listOf(question("q1")),
      saveTo = updatesSelectedPlot,
      availability = FormAvailability.BOTH,
    )

  private val submissions3 =
    EditorStatusRule(subject = StatusConditionSubject.SUBMISSIONS, minSubmissions = 3)
  private val catchAll = EditorStatusConfig.defaultRules().single()

  @Test
  fun withStatus_replacesOnlyTheStatusSettings() {
    val edited = plotForm.withStatus { it.copy(enabled = true) }
    assertEquals(
      plotForm.copy(saveTo = updatesSelectedPlot.copy(status = EditorStatusConfig(enabled = true))),
      edited,
    )
  }

  @Test
  fun withEnabled_restoresTheDefaultRuleOnlyWhenTurnedOnWithNone() {
    val empty = EditorStatusConfig(rules = emptyList())
    assertEquals(
      EditorStatusConfig(enabled = true, rules = EditorStatusConfig.defaultRules()),
      empty.withEnabled(true),
    )
    assertEquals(empty, empty.copy(enabled = true).withEnabled(false))
    val custom = EditorStatusConfig(rules = listOf(submissions3))
    assertEquals(custom.copy(enabled = true), custom.withEnabled(true))
  }

  @Test
  fun addingRule_goesBeforeALastRuleThatMatchesEverything_otherwiseLast() {
    val rule = EditorStatusRule(subject = StatusConditionSubject.QUESTION, questionKey = "q1")
    assertEquals(
      listOf(submissions3, rule, catchAll),
      EditorStatusConfig(rules = listOf(submissions3, catchAll)).addingRule(rule).rules,
    )
    assertEquals(
      listOf(catchAll, submissions3, rule),
      EditorStatusConfig(rules = listOf(catchAll, submissions3)).addingRule(rule).rules,
    )
    assertEquals(listOf(rule), EditorStatusConfig(rules = emptyList()).addingRule(rule).rules)
  }

  @Test
  fun ruleEdits_changeTheRuleAtThatIndex_andIgnoreIndexesOutOfRange() {
    val config = EditorStatusConfig(rules = listOf(submissions3, catchAll))

    assertEquals(
      listOf(submissions3, catchAll.copy(value = "x")),
      config.withRuleAt(1) { it.copy(value = "x") }.rules,
    )
    assertSame(config, config.withRuleAt(2) { it.copy(value = "x") })
    assertEquals(listOf(catchAll), config.withoutRuleAt(0).rules)
    assertSame(config, config.withoutRuleAt(-1))
    assertEquals(listOf(catchAll, submissions3), config.movingRule(0, 1).rules)
    assertEquals(listOf(catchAll, submissions3), config.movingRule(1, -1).rules)
    assertSame(config, config.movingRule(1, 1))
    assertSame(config, config.movingRule(2, -1))
  }

  @Test
  fun withDefaultBadge_replacesTheBadgeShownWhenNoRuleMatches() {
    assertEquals(
      EditorStatusConfig(defaultBadge = EditorStatusBadge.FLAGGED),
      EditorStatusConfig().withDefaultBadge { EditorStatusBadge.FLAGGED },
    )
  }

  @Test
  fun defaultStatusRule_testsTheFirstChoiceQuestionAgainstItsFirstChoice() {
    val choice =
      question("q2", EditorQuestionType.SELECT_ONE)
        .copy(choices = listOf(EditorChoice("ripe", "Ripe"), EditorChoice("green", "Green")))

    assertEquals(
      EditorStatusRule(
        subject = StatusConditionSubject.QUESTION,
        questionKey = "q2",
        operator = RelevanceOperator.EQUALS,
        value = "ripe",
        badge = EditorStatusBadge.IN_PROGRESS,
      ),
      form(question("q1"), choice).defaultStatusRule(emptyList()),
    )

    val fromTable = choice.copy(choiceDatasetId = "species")
    val species =
      dataset("species", isMapLayer = false, rows = listOf(EditorDatasetRow("oak", "Oak")))
    assertEquals("oak", form(fromTable).defaultStatusRule(listOf(species)).value)
  }

  @Test
  fun defaultStatusRule_withoutChoices_usesAValueForTheTypeOfTheFirstSavableQuestion() {
    fun ruleFor(type: EditorQuestionType) =
      form(question("q0", EditorQuestionType.NOTE), question("q1", type))
        .defaultStatusRule(emptyList())
        .let { Triple(it.questionKey, it.operator, it.value) }

    assertEquals(Triple("q1", RelevanceOperator.EQUALS, "yes"), ruleFor(EditorQuestionType.TEXT))
    assertEquals(Triple("q1", RelevanceOperator.EQUALS, "1"), ruleFor(EditorQuestionType.NUMBER))
    assertEquals(
      Triple("q1", RelevanceOperator.IS_ANSWERED, ""),
      ruleFor(EditorQuestionType.PHOTO),
    )
    assertEquals(
      Triple("q1", RelevanceOperator.EQUALS, "yes"),
      ruleFor(EditorQuestionType.SELECT_ONE),
    )
  }

  @Test
  fun defaultStatusRule_withoutASavableQuestion_countsSubmissions() {
    assertEquals(
      EditorStatusRule(
        subject = StatusConditionSubject.SUBMISSIONS,
        minSubmissions = 2,
        badge = EditorStatusBadge.SURVEYED,
      ),
      form(question("q0", EditorQuestionType.NOTE)).defaultStatusRule(emptyList()),
    )
  }
}
