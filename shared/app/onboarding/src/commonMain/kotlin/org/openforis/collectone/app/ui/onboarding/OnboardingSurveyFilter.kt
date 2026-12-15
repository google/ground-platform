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
package org.openforis.collectone.app.ui.onboarding

import org.openforis.collectone.app.domain.model.SurveyPreviewItem

/**
 * The surveys matching the Download survey screen's search [query], case-insensitively, in their
 * original order: by title, description, or location. A blank query matches every survey.
 */
internal fun List<SurveyPreviewItem>.matchingQuery(query: String): List<SurveyPreviewItem> {
  val trimmed = query.trim()
  if (trimmed.isEmpty()) return this
  return filter { survey ->
    survey.title.contains(trimmed, ignoreCase = true) ||
      survey.description.contains(trimmed, ignoreCase = true) ||
      survey.location.contains(trimmed, ignoreCase = true)
  }
}
