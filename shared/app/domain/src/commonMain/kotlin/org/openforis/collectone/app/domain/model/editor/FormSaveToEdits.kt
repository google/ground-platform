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

// Edits to a Form's settings that depend on each other: what a submission saves to, and the status
// markers it sets on features.

/** This Form with its status marker settings replaced by [transform] of them. */
fun EditorForm.withStatus(transform: (EditorStatusConfig) -> EditorStatusConfig): EditorForm =
  copy(saveTo = saveTo.copy(status = transform(saveTo.status)))

/** These settings turned on or off. Turning them on with no rule left restores the default rule. */
fun EditorStatusConfig.withEnabled(enabled: Boolean): EditorStatusConfig =
  copy(
    enabled = enabled,
    rules = if (enabled && rules.isEmpty()) EditorStatusConfig.defaultRules() else rules,
  )

/**
 * These settings with [rule] added. Rules apply first-match-wins, so it goes before a last rule
 * that matches any submitted feature (at least one submission or fewer), which would otherwise make
 * it unreachable; otherwise it goes last.
 */
fun EditorStatusConfig.addingRule(rule: EditorStatusRule): EditorStatusConfig {
  val list = rules.toMutableList()
  val lastIsCatchAll =
    list.lastOrNull()?.let {
      it.subject == StatusConditionSubject.SUBMISSIONS && it.minSubmissions <= 1
    } == true
  val insertIndex = if (lastIsCatchAll) list.lastIndex else list.size
  list.add(insertIndex, rule)
  return copy(rules = list)
}

/** These settings with rule [index] replaced by [transform] of it; unchanged if out of range. */
fun EditorStatusConfig.withRuleAt(
  index: Int,
  transform: (EditorStatusRule) -> EditorStatusRule,
): EditorStatusConfig {
  if (index !in rules.indices) return this
  return copy(rules = rules.mapIndexed { i, r -> if (i == index) transform(r) else r })
}

/** These settings without rule [index]; unchanged if out of range. */
fun EditorStatusConfig.withoutRuleAt(index: Int): EditorStatusConfig {
  if (index !in rules.indices) return this
  return copy(rules = rules.filterIndexed { i, _ -> i != index })
}

/**
 * These settings with rule [index] moved by [delta] positions; unchanged if either position is out
 * of range.
 */
fun EditorStatusConfig.movingRule(index: Int, delta: Int): EditorStatusConfig {
  val targetIndex = index + delta
  if (index !in rules.indices || targetIndex !in rules.indices) return this
  val list = rules.toMutableList()
  val item = list.removeAt(index)
  list.add(targetIndex, item)
  return copy(rules = list)
}

/** These settings with the badge shown when no rule matches replaced by [transform] of it. */
fun EditorStatusConfig.withDefaultBadge(
  transform: (EditorStatusBadge) -> EditorStatusBadge
): EditorStatusConfig = copy(defaultBadge = transform(defaultBadge))

/**
 * The status rule a designer starts from when adding one to this Form. It tests the first choice
 * question whose answer can be saved (or else the first such question) with the first operator for
 * its type, against its first choice (from [datasets] for dataset choices), or `1` for a number and
 * `yes` otherwise. A Form without such a question gets a rule for features with at least two
 * submissions.
 */
fun EditorForm.defaultStatusRule(datasets: List<EditorDataset>): EditorStatusRule {
  val savable = SaveToRules.savableQuestions(this)
  val question =
    savable.firstOrNull { it.type.hasChoices }
      ?: savable.firstOrNull()
      ?: return EditorStatusRule(
        subject = StatusConditionSubject.SUBMISSIONS,
        minSubmissions = 2,
        badge = EditorStatusBadge.SURVEYED,
      )
  val operator = RelevanceOperator.availableFor(question.type).first()
  val value =
    if (operator.needsValue) {
      question.resolvedChoices(datasets).firstOrNull()?.value
        ?: if (question.type.isNumeric) "1" else "yes"
    } else {
      ""
    }
  return EditorStatusRule(
    subject = StatusConditionSubject.QUESTION,
    questionKey = question.key,
    operator = operator,
    value = value,
    badge = EditorStatusBadge.IN_PROGRESS,
  )
}
