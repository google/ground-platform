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
package org.openforis.collectone.app.domain.validation.rules

import org.openforis.collectone.app.domain.model.DomainMessage
import org.openforis.collectone.app.domain.model.MessageKey
import org.openforis.collectone.app.domain.model.editor.EditorIssueMessage

/** The input of a question's validation settings that a [ValidationRules.issues] issue is about. */
enum class ValidationField {
  /** The lower bound: minimum value, length, selection count, distance, or earliest date. */
  MIN,
  /** The upper bound; an inverted range is reported here. */
  MAX,
  CUSTOM_PATTERN,
  CUSTOM_EXPRESSION,
  COMPARISON_OPERATOR,
  COMPARISON_TARGET,
  DISTANCE_REFERENCE;

  companion object {
    /** The input [issue] is about. Every issue of [ValidationRules.issues] has one. */
    fun of(issue: DomainMessage): ValidationField? = (issue as? DomainMessage.Text)?.key?.let(::of)

    private fun of(key: MessageKey): ValidationField? =
      when (key) {
        EditorIssueMessage.MIN_NOT_NUMBER,
        EditorIssueMessage.MIN_LENGTH_INVALID,
        EditorIssueMessage.MIN_SELECTIONS_INVALID,
        EditorIssueMessage.MIN_SELECTIONS_MORE_THAN_CHOICES,
        EditorIssueMessage.DISTANCE_MIN_INVALID,
        EditorIssueMessage.DATE_RANGE_MISSING -> MIN
        EditorIssueMessage.MAX_NOT_NUMBER,
        EditorIssueMessage.MAX_LENGTH_INVALID,
        EditorIssueMessage.MAX_SELECTIONS_INVALID,
        EditorIssueMessage.DISTANCE_MAX_INVALID,
        EditorIssueMessage.MIN_MORE_THAN_MAX,
        EditorIssueMessage.MIN_LENGTH_MORE_THAN_MAX,
        EditorIssueMessage.MIN_SELECTIONS_MORE_THAN_MAX,
        EditorIssueMessage.DISTANCE_MIN_MORE_THAN_MAX,
        EditorIssueMessage.DATE_RANGE_REVERSED -> MAX
        EditorIssueMessage.CUSTOM_PATTERN_MISSING,
        EditorIssueMessage.CUSTOM_PATTERN_INVALID,
        EditorIssueMessage.CUSTOM_PATTERN_QUOTES -> CUSTOM_PATTERN
        EditorIssueMessage.CUSTOM_EXPRESSION_INVALID -> CUSTOM_EXPRESSION
        EditorIssueMessage.COMPARISON_OPERATOR_NOT_APPLICABLE -> COMPARISON_OPERATOR
        EditorIssueMessage.COMPARISON_TARGET_MISSING,
        EditorIssueMessage.COMPARISON_TARGET_DELETED,
        EditorIssueMessage.COMPARISON_TARGET_IN_REPEAT,
        EditorIssueMessage.COMPARISON_TARGET_WRONG_TYPE -> COMPARISON_TARGET
        EditorIssueMessage.DISTANCE_REFERENCE_MISSING,
        EditorIssueMessage.DISTANCE_REFERENCE_DELETED,
        EditorIssueMessage.DISTANCE_REFERENCE_IN_REPEAT,
        EditorIssueMessage.DISTANCE_REFERENCE_NOT_LOCATION -> DISTANCE_REFERENCE
        else -> null
      }
  }
}
