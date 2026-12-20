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
package org.openforis.collectone.app.domain.usecase.submission

import kotlin.time.Clock
import org.openforis.collectone.app.domain.model.AnswerDisplay
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.FormRunner
import org.openforis.collectone.app.domain.model.Measurement
import org.openforis.collectone.app.domain.model.SubmissionFieldEntry
import org.openforis.collectone.app.domain.model.deviceFormEnvironment
import org.openforis.collectone.core.forms.engine.FormSession
import org.openforis.collectone.core.forms.model.FormState
import org.openforis.collectone.core.forms.model.fallbackQuestionLabel
import org.openforis.collectone.core.forms.model.isAnsweredQuestion
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.RecordInstance

/** Reads the answered questions of a finalized record as the fields of its submission. */
internal class SubmissionFieldExtractor(
  /** Labels and values of answered questions as the form runner shows them. */
  private val answerDisplay: AnswerDisplay,
  /** The device clock, for evaluating a record no form runner holds. */
  private val clock: Clock,
) {
  /**
   * The answered questions of [recordInstance] (evaluated with [formRunner]'s state when it holds
   * that record) in question order, labeled and formatted as the form runner shows them.
   */
  fun extractSubmissionFields(
    recordInstance: RecordInstance,
    formRunner: FormRunner?,
    resolvedFormDef: FormDef,
    form: FormPreviewItem,
    gnssAccuracy: Measurement?,
  ): List<SubmissionFieldEntry> {
    val evaluatedState = evaluateFormState(recordInstance, formRunner, resolvedFormDef)
    val controlLabelsByPath = answerDisplay.questionLabels(evaluatedState)
    val orderedFieldStates = collectOrderedFieldStates(evaluatedState, controlLabelsByPath.keys)
    val entries = orderedFieldStates.mapNotNull { toSubmissionFieldEntry(it, controlLabelsByPath) }
    return entries.ifEmpty { listOf(fallbackSubmissionEntry(form, gnssAccuracy)) }
  }

  private fun evaluateFormState(
    recordInstance: RecordInstance,
    formRunner: FormRunner?,
    resolvedFormDef: FormDef,
  ): FormState =
    if (formRunner != null && formRunner.formState.recordInstance == recordInstance) {
      formRunner.formState
    } else {
      FormSession(
          formDef = formRunner?.formState?.formDef ?: resolvedFormDef,
          existingRecord = recordInstance,
          isFirstLoad = false,
          environment = deviceFormEnvironment(clock),
        )
        .state
    }

  private fun collectOrderedFieldStates(
    evaluatedState: FormState,
    orderedPaths: Set<String>,
  ): List<org.openforis.collectone.core.forms.model.FieldState> {
    val seenCanonicalPaths = mutableSetOf<String>()
    return buildList {
      for (path in orderedPaths) {
        val fs = evaluatedState.fieldStates[path] ?: continue
        if (seenCanonicalPaths.add(fs.canonicalPath)) add(fs)
      }
      for (fs in evaluatedState.fieldStates.values) {
        if (seenCanonicalPaths.add(fs.canonicalPath)) add(fs)
      }
    }
  }

  private fun toSubmissionFieldEntry(
    fs: org.openforis.collectone.core.forms.model.FieldState,
    controlLabelsByPath: Map<String, String>,
  ): SubmissionFieldEntry? {
    val isEntityRefField =
      fs.canonicalPath == CompleteFormSubmissionUseCase.ENTITY_REF_FIELD_PATH ||
        fs.relativePath == "target_entity"
    if (!fs.isAnsweredQuestion || isEntityRefField) return null
    val canonicalWithoutRoot =
      fs.canonicalPath.trimStart('/').substringAfter('/', missingDelimiterValue = "")
    val questionName =
      if (canonicalWithoutRoot.contains('[')) {
        canonicalWithoutRoot
      } else {
        fs.relativePath.ifBlank { fs.canonicalPath.trimStart('/') }
      }
    val questionLabel = controlLabelsByPath[fs.canonicalPath] ?: fs.fallbackQuestionLabel
    val formattedValue = answerDisplay.displayValue(fs.value, fs.dataType)
    return SubmissionFieldEntry(
      questionName = questionName,
      questionLabel = questionLabel,
      answerValue = formattedValue,
    )
  }

  private fun fallbackSubmissionEntry(
    form: FormPreviewItem,
    gnssAccuracy: Measurement?,
  ): SubmissionFieldEntry =
    SubmissionFieldEntry(
      questionName = "organizer_action_cta",
      questionLabel = "Completed Form Action (${form.collectDataButtonLabel})",
      // Stored in the record, so in English whatever the UI language.
      answerValue =
        if (gnssAccuracy != null) {
          "Verified in field (±${gnssAccuracy.value} ${gnssAccuracy.unit.symbol})"
        } else {
          "Verified in field"
        },
    )
}
