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

import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.v2.app.domain.model.library.LibraryConcept
import org.openforis.collectone.v2.core.impact.ImpactDiagnostics
import org.openforis.collectone.v2.core.impact.ImpactInput
import org.openforis.collectone.v2.core.impact.ImpactRunResult

/** One aggregation run with what's needed to describe its rows in plain language. */
data class ImpactSnapshot(
  val input: ImpactInput,
  val result: ImpactRunResult,
  val surveys: List<SurveyPreviewItem>,
  val organizations: List<Organization>,
  /** Every concept of every library, by ID. */
  val concepts: Map<String, LibraryConcept>,
) {
  companion object {
    val EMPTY =
      ImpactSnapshot(
        input = ImpactInput(emptyList(), emptyList()),
        result = ImpactRunResult(emptyList(), ImpactDiagnostics(), emptyMap()),
        surveys = emptyList(),
        organizations = emptyList(),
        concepts = emptyMap(),
      )
  }
}
