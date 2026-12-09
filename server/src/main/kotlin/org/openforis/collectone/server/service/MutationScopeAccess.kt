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
package org.openforis.collectone.server.service

import org.openforis.collectone.core.access.SurveyRole
import org.openforis.collectone.server.data.CollectOneStoreReader

private const val SURVEYS = "surveys"
private const val DATA = "data"
private const val ORGANIZATIONS = "organizations"
private const val LIBRARIES = "libraries"

/**
 * Whether the caller may read the applied-mutation watermarks of mutation scope [scope]: only when
 * it may currently send mutations in that scope, with the access the scope's `Mutate*` RPC requires
 * (data collector for `surveys/<id>/data`, survey organizer for `surveys/<id>`, and organization
 * manager for `organizations/<id>` and `libraries/<id>`). Administrators read every scope.
 *
 * Watermark rows are keyed by client ID and scope and don't record a user, so the scope is what
 * ties a row to what the caller can access. A client that is refused a watermark sends its pending
 * mutations again, which is safe because replays are skipped.
 */
internal fun Access.sendsMutationsIn(reader: CollectOneStoreReader, scope: String): Boolean {
  if (isAdmin) return true
  if (scope == FeedbackServiceImpl.FEEDBACK_SCOPE) return true
  val parts = scope.split('/')
  val id = parts.getOrNull(1).orEmpty()
  if (id.isBlank()) return false
  return when {
    parts[0] == SURVEYS && parts.size == 2 -> surveyRole(id).atLeast(SurveyRole.SURVEY_ORGANIZER)
    parts[0] == SURVEYS && parts.size == 3 && parts[2] == DATA ->
      surveyRole(id).atLeast(SurveyRole.DATA_COLLECTOR)
    parts.size == 2 && (parts[0] == ORGANIZATIONS || parts[0] == LIBRARIES) ->
      manages(reader.organization(id))
    else -> false
  }
}
