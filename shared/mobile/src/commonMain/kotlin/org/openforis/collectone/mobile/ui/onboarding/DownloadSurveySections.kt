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
package org.openforis.collectone.mobile.ui.onboarding

import org.openforis.collectone.app.domain.model.SurveyPreviewItem

/**
 * The sections of Download survey's list: one per organization the user can see (by
 * [organizationNames], titled with the organization's name, in case-insensitive order of that
 * name), then [publicSectionTitle] for the surveys of no known organization, left out when there
 * are none. Within each section, closed surveys appear last, preserving relative order among open
 * surveys and among closed surveys.
 *
 * A survey whose organization isn't in [organizationNames] (a public survey, or one of an
 * organization the user isn't a member of) goes to the public section rather than to a section
 * named by an ID. Two organizations with the same name share one section.
 */
internal fun downloadSurveySections(
  surveys: List<SurveyPreviewItem>,
  organizationNames: Map<String, String>,
  publicSectionTitle: String,
): List<Pair<String, List<SurveyPreviewItem>>> {
  val organizationSections =
    surveys
      .mapNotNull { survey -> organizationNames[survey.organizationId]?.let { it to survey } }
      .groupBy({ it.first }, { it.second })
      .entries
      .sortedBy { it.key.lowercase() }
      .map { it.key to it.value.sortedBy { survey -> survey.isClosed } }
  val publicSurveys =
    surveys
      .filter { organizationNames[it.organizationId] == null }
      .sortedBy { survey -> survey.isClosed }
  return if (publicSurveys.isNotEmpty()) {
    organizationSections + (publicSectionTitle to publicSurveys)
  } else {
    organizationSections
  }
}

/**
 * Whether the section heading at [headerIndex] of Download survey's list is pinned to the top of
 * the list, over its section's surveys, rather than at its own place in the list:
 * [firstVisibleItemIndex] and [firstVisibleItemScrollOffset] say how far the list has scrolled.
 */
internal fun isSectionHeaderPinned(
  headerIndex: Int,
  firstVisibleItemIndex: Int,
  firstVisibleItemScrollOffset: Int,
): Boolean =
  firstVisibleItemIndex > headerIndex ||
    (firstVisibleItemIndex == headerIndex && firstVisibleItemScrollOffset > 0)
