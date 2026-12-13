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
package org.openforis.collectone.web.ui.surveyeditor.care

import org.jetbrains.compose.resources.StringResource

/**
 * One CARE Principle or FAO Indigenous Peoples' data governance & FPIC criterion displayed in the
 * wizard's Sharing & data sovereignty step.
 */
data class CareGovernanceCriterion(
  /** Short code (the CARE letter, or `FPIC`), shown as is. */
  val code: String,
  val title: StringResource,
  val standard: StringResource,
  val description: StringResource,
  val isSatisfied: Boolean,
)
