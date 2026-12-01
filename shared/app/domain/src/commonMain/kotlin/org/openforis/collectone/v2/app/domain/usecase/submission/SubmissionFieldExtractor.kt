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
package org.openforis.collectone.v2.app.domain.usecase.submission

import kotlin.time.Clock
import openforis.collectone.v1.forms.FormDef
import openforis.collectone.v1.forms.RecordInstance
import org.openforis.collectone.v2.app.domain.model.AnswerDisplay
import org.openforis.collectone.v2.app.domain.model.FormPreviewItem
import org.openforis.collectone.v2.app.domain.model.FormRunner
import org.openforis.collectone.v2.app.domain.model.Measurement
import org.openforis.collectone.v2.app.domain.model.SubmissionFieldEntry
import org.openforis.collectone.v2.app.domain.model.deviceFormEnvironment
import org.openforis.collectone.v2.core.forms.engine.FormSession
import org.openforis.collectone.v2.core.forms.model.FormState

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
    val evaluatedState: FormState =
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
    val controlLabelsByPath = answerDisplay.questionLabels(evaluatedState)
    val orderedPaths = controlLabelsByPath.keys

    val seenCanonicalPaths = mutableSetOf<String>()
    val orderedFieldStates = buildList {
      for (path in orderedPaths) {
        val fs = evaluatedState.fieldStates[path] ?: continue
        if (seenCanonicalPaths.add(fs.canonicalPath)) {
          add(fs)
        }
      }
      for (fs in evaluatedState.fieldStates.values) {
        if (seenCanonicalPaths.add(fs.canonicalPath)) {
          add(fs)
        }
      }
    }

    val entries = mutableListOf<SubmissionFieldEntry>()
    orderedFieldStates.forEach { fs ->
      val isContainerNode = fs.dataType == openforis.collectone.v1.forms.DataType.TYPE_MESSAGE
      val isMetaOrEntityRefField =
        fs.relativePath == "meta/instanceID" ||
          fs.relativePath.startsWith("meta/") ||
          fs.relativePath.startsWith("__") ||
          fs.canonicalPath.endsWith("/meta/instanceID") ||
          fs.canonicalPath == CompleteFormSubmissionUseCase.ENTITY_REF_FIELD_PATH ||
          fs.relativePath == "target_entity"
      if (!isContainerNode && fs.isRelevant && !fs.isEmpty && !isMetaOrEntityRefField) {
        val canonicalWithoutRoot =
          fs.canonicalPath.trimStart('/').substringAfter('/', missingDelimiterValue = "")
        val questionName =
          if (canonicalWithoutRoot.contains('[')) {
            canonicalWithoutRoot
          } else {
            fs.relativePath.ifBlank { fs.canonicalPath.trimStart('/') }
          }
        val questionLabel =
          controlLabelsByPath[fs.canonicalPath]
            ?: fs.canonicalPath.substringAfterLast('/').replace('_', ' ')
        val formattedValue = answerDisplay.displayValue(fs.value, fs.dataType)
        entries.add(
          SubmissionFieldEntry(
            questionName = questionName,
            questionLabel = questionLabel,
            answerValue = formattedValue,
          )
        )
      }
    }

    if (entries.isEmpty()) {
      entries.add(
        SubmissionFieldEntry(
          questionName = "organizer_action_cta",
          questionLabel = "Completed Form Action (${form.ctaLabel})",
          // Stored in the record, so in English whatever the UI language.
          answerValue =
            if (gnssAccuracy != null) {
              "Verified in field (±${gnssAccuracy.value} ${gnssAccuracy.unit.symbol})"
            } else {
              "Verified in field"
            },
        )
      )
    }

    return entries
  }
}
