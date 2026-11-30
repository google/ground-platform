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
package org.openforis.collectone.v2.app.ui.dashboard

import org.openforis.collectone.v2.app.domain.model.AuthProfile
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.MutationLogItem
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.OrganizationLibrary
import org.openforis.collectone.v2.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.repository.SurveyContent
import org.openforis.collectone.v2.app.domain.usecase.SurveyExportSource

/** Everything the dashboard reads from the local data store, as one snapshot. */
internal data class DashboardData(
  val surveys: List<SurveyPreviewItem> = emptyList(),
  val activeSurveyId: String = "",
  val content: SurveyContent = SurveyContent(),
  val organizations: List<Organization> = emptyList(),
  val profile: AuthProfile = AuthProfile("", "", ""),
  val mutations: List<MutationLogItem> = emptyList(),
  val libraries: Map<String, OrganizationLibrary> = emptyMap(),
  val pendingActivityRecordCount: Int = 0,
  /** The active survey's editor draft; exports need it, so without one none are offered. */
  val draft: SurveyEditorDraft? = null,
) {
  /** What the exports of the active survey are built from. */
  val exportSource: SurveyExportSource
    get() = SurveyExportSource(surveys, activeSurveyId, content, libraries, draft)

  fun datasetEntities(datasetId: String): List<GeospatialEntityItem> =
    content.entities.filter { it.datasetId == datasetId }
}
