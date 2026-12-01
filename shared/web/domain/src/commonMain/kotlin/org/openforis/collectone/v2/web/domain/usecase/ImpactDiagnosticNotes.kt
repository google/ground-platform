/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.v2.web.domain.usecase

import org.openforis.collectone.v2.core.impact.ImpactDiagnostics
import org.openforis.collectone.v2.core.impact.SkippedLinkReason
import org.openforis.collectone.v2.core.impact.UnnormalizableReason
import org.openforis.collectone.v2.web.domain.model.ImpactCountedMessage
import org.openforis.collectone.v2.web.domain.model.ImpactDiagnosticNote
import org.openforis.collectone.v2.web.domain.model.ImpactMessage
import org.openforis.collectone.v2.web.domain.model.ImpactText

/** Describes what an aggregation run couldn't count. */
internal object ImpactDiagnosticNotes {
  /** What [diagnostics] couldn't count, in plain language. */
  fun notes(
    snapshot: ImpactSnapshot,
    diagnostics: ImpactDiagnostics,
  ): List<ImpactDiagnosticNote> {
    fun label(id: String) = snapshot.concepts[id]?.label?.text?.ifBlank { null } ?: id
    val links =
      diagnostics.skippedLinks
        .distinctBy { it.conceptId to it.reason }
        .map { link ->
          val message =
            when (link.reason) {
              SkippedLinkReason.UNKNOWN -> ImpactMessage.NOTE_LINK_UNKNOWN
              SkippedLinkReason.DEPRECATED -> ImpactMessage.NOTE_LINK_DEPRECATED
              SkippedLinkReason.NOT_IN_LIBRARY -> ImpactMessage.NOTE_LINK_NOT_IN_LIBRARY
            }
          ImpactDiagnosticNote(ImpactText.of(message, label(link.conceptId)))
        }
    val values =
      diagnostics.unnormalizableValues
        .groupBy { it.conceptId to it.reason }
        .map { (key, list) ->
          val (conceptId, reason) = key
          val examples = list.map { it.value }.distinct().take(2).joinToString(", ") { "\"$it\"" }
          val message =
            when (reason) {
              UnnormalizableReason.NOT_A_NUMBER -> ImpactCountedMessage.NOTE_NOT_A_NUMBER
              UnnormalizableReason.UNSUPPORTED_UNIT -> ImpactCountedMessage.NOTE_UNSUPPORTED_UNIT
            }
          ImpactDiagnosticNote(
            ImpactText.Plural(
              message,
              list.size.toLong(),
              listOf(label(conceptId), list.size.toString(), examples),
            )
          )
        }
    return links + values
  }
}
