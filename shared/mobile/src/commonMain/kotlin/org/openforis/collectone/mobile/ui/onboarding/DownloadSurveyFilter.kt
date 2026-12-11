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
package org.openforis.collectone.mobile.ui.onboarding

import org.openforis.collectone.app.domain.model.SurveyPreviewItem

/** Lifecycle filter chips on the Download survey screen. */
internal enum class DownloadSurveyFilter {
  ALL,
  OPEN,
  CLOSED,
}

/** Keeps only the surveys matching [filter], preserving their relative order. */
internal fun List<SurveyPreviewItem>.matchingStatusFilter(
  filter: DownloadSurveyFilter
): List<SurveyPreviewItem> =
  when (filter) {
    DownloadSurveyFilter.ALL -> this
    DownloadSurveyFilter.OPEN -> filter { !it.isClosed }
    DownloadSurveyFilter.CLOSED -> filter { it.isClosed }
  }
