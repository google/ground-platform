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
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyState
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.data.CollectOneStoreReader
import org.openforis.collectone.server.web.notFound

/**
 * What a request may read of a survey over a link that can't carry credentials: the KML documents
 * Google Earth fetches, and the entity status its balloons show
 * (`docs/technical/backend/spanner-schema.md`, "Links That Cannot Carry Credentials").
 *
 * @property survey the saved survey.
 * @property role the role the survey is read with: the caller's own, or [SurveyRole.VIEWER] for a
 *   survey readable without signing in.
 */
internal class LinkReadAccess(
  val survey: SurveyDef,
  val role: SurveyRole,
  private val ownRecordsOnly: Boolean,
  private val userId: String,
) {
  /**
   * Whether [entity] is readable: under `OWN_ONLY` peer data visibility, a reader below organizer
   * sees only the entities it created, as in `GetEntity` and `ListEntities`, so a request without a
   * caller sees none.
   */
  fun sees(entity: EntityRecord): Boolean =
    !ownRecordsOnly || (userId.isNotBlank() && entity.audit_info?.created_by == userId)
}

/**
 * [caller]'s read access to survey [surveyId] over a link that can't carry credentials, evaluated
 * on this snapshot so the check and the read it guards see the same data. A null [caller] is a
 * request without credentials.
 *
 * Fails with the same `NOT_FOUND` whether the survey doesn't exist, is in Trash or purged, or isn't
 * readable by the caller, so the answer doesn't reveal which. Lifecycle state doesn't matter
 * otherwise: draft, published, closed, and archived surveys are read with the same role, as in
 * `GetSurvey`.
 */
internal fun CollectOneStoreReader.linkReadAccess(
  surveyId: String,
  caller: Caller?,
): LinkReadAccess {
  val survey =
    survey(surveyId)?.takeIf {
      it.trash_time == null && it.state != SurveyState.SURVEY_STATE_DELETED
    }
  val access = Access(this, caller)
  val role = if (survey == null) SurveyRole.NONE else access.linkReadRole(survey, acl(surveyId))
  if (survey == null || !role.canView) throw notFound("Survey $surveyId not found")
  return LinkReadAccess(
    survey = survey,
    role = role,
    ownRecordsOnly = access.seesOwnRecordsOnly(surveyId, role),
    userId = access.userId,
  )
}
