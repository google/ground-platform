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
package org.openforis.collectone.server.web

import com.squareup.wire.ofEpochSecond
import java.net.http.HttpResponse
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.proto.survey.PeerDataVisibility
import org.openforis.collectone.proto.survey.Role
import org.openforis.collectone.proto.survey.SharingPolicy
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyMutation
import org.openforis.collectone.server.web.LinkAccessTestServer.Companion.COLLECTOR_TOKEN
import org.openforis.collectone.server.web.LinkAccessTestServer.Companion.ORGANIZER_TOKEN
import org.openforis.collectone.server.web.LinkAccessTestServer.Companion.OUTSIDER_TOKEN
import org.openforis.collectone.server.web.LinkAccessTestServer.Companion.PUBLIC_ENTITY
import org.openforis.collectone.server.web.LinkAccessTestServer.Companion.PUBLIC_SURVEY
import org.openforis.collectone.server.web.LinkAccessTestServer.Companion.RESTRICTED_ENTITY
import org.openforis.collectone.server.web.LinkAccessTestServer.Companion.RESTRICTED_SURVEY
import org.openforis.collectone.server.web.LinkAccessTestServer.Companion.UNKNOWN_SURVEY

/**
 * Who may read an entity's live status and keep form drafts through
 * `/balloon/state/:surveyId/:entityId`: status follows the rule of the KML export, and drafts
 * belong to the signed-in collector who saved them.
 */
class BalloonStateAccessWebServiceTest {
  private val server = LinkAccessTestServer()

  @AfterTest fun stop() = server.close()

  private fun path(surveyId: String, entityId: String) = "/balloon/state/$surveyId/$entityId"

  private fun state(surveyId: String, entityId: String, token: String? = null) =
    server.send("GET", path(surveyId, entityId), token)

  private fun save(
    surveyId: String,
    entityId: String,
    token: String?,
    record: String = "ZHJhZnQ",
  ) =
    server.send(
      "POST",
      path(surveyId, entityId),
      token,
      body = """{"formId":"form-1","recordBase64":"$record"}""",
    )

  private fun clear(surveyId: String, entityId: String, token: String?) =
    server.send("DELETE", path(surveyId, entityId), token)

  private fun assertDraft(expected: String, response: HttpResponse<String>) {
    assertEquals(200, response.statusCode(), response.body())
    assertTrue("\"draftRecordBase64\":\"$expected\"" in response.body(), response.body())
  }

  @Test
  fun withoutCredentials_aPublicSurveyReturnsStatus_butNeverADraft() {
    assertEquals(200, save(PUBLIC_SURVEY, PUBLIC_ENTITY, OUTSIDER_TOKEN).statusCode())

    val anonymous = state(PUBLIC_SURVEY, PUBLIC_ENTITY)

    assertEquals(200, anonymous.statusCode(), anonymous.body())
    assertTrue("\"status\":\"Completed\"" in anonymous.body(), anonymous.body())
    assertTrue("PLT-GE-01" in anonymous.body(), anonymous.body())
    assertDraft("", anonymous)
    assertTrue("\"draftFormId\":\"\"" in anonymous.body(), anonymous.body())
  }

  @Test
  fun withoutCredentials_aRestrictedSurveyIsRefusedLikeAnUnknownOne() {
    val unknown = state(UNKNOWN_SURVEY, RESTRICTED_ENTITY)
    val restricted = state(RESTRICTED_SURVEY, RESTRICTED_ENTITY)

    assertEquals(404, unknown.statusCode(), unknown.body())
    assertEquals(404, restricted.statusCode(), restricted.body())
    assertEquals(unknown.body().replace(UNKNOWN_SURVEY, RESTRICTED_SURVEY), restricted.body())
    assertFalse("Plot NYR-112" in restricted.body(), restricted.body())

    val asOutsider = state(RESTRICTED_SURVEY, RESTRICTED_ENTITY, OUTSIDER_TOKEN)
    assertEquals(404, asOutsider.statusCode())
    assertEquals(restricted.body(), asOutsider.body())
    assertEquals(restricted.body(), state(RESTRICTED_SURVEY, RESTRICTED_ENTITY, "bad").body())
  }

  @Test
  fun aCallerWhoCanViewARestrictedSurvey_readsItsStatus() {
    val asCollector = state(RESTRICTED_SURVEY, RESTRICTED_ENTITY, COLLECTOR_TOKEN)

    assertEquals(200, asCollector.statusCode(), asCollector.body())
    assertTrue("Plot NYR-112" in asCollector.body(), asCollector.body())
  }

  @Test
  fun anEntityTheCallerCouldNotReadThroughGetEntity_isNotReturned() {
    server.mutateSurvey(
      RESTRICTED_SURVEY,
      SurveyMutation(
        acl_upsert =
          SurveyAcl(
            sharing_policy = SharingPolicy.SHARING_POLICY_PUBLIC,
            peer_data_visibility = PeerDataVisibility.PEER_DATA_VISIBILITY_OWN_ONLY,
          )
      ),
    )

    for (token in listOf(null, OUTSIDER_TOKEN, COLLECTOR_TOKEN)) {
      val hidden = state(RESTRICTED_SURVEY, RESTRICTED_ENTITY, token)
      assertEquals(200, hidden.statusCode(), hidden.body())
      assertTrue("\"entityLabel\":\"\"" in hidden.body(), hidden.body())
      assertTrue("\"status\":\"\"" in hidden.body(), hidden.body())
    }
    val asOrganizer = state(RESTRICTED_SURVEY, RESTRICTED_ENTITY, ORGANIZER_TOKEN)
    assertTrue("Plot NYR-112" in asOrganizer.body(), asOrganizer.body())
  }

  @Test
  fun savingOrClearingADraft_withoutAValidCaller_is401() {
    for (token in listOf(null, "not-a-token")) {
      for (surveyId in listOf(PUBLIC_SURVEY, RESTRICTED_SURVEY, UNKNOWN_SURVEY)) {
        val saved = save(surveyId, PUBLIC_ENTITY, token)
        assertEquals(401, saved.statusCode(), saved.body())
        assertTrue("\"status\":\"unauthenticated\"" in saved.body(), saved.body())
        assertEquals(401, clear(surveyId, PUBLIC_ENTITY, token).statusCode())
      }
    }
    assertDraft("", state(PUBLIC_SURVEY, PUBLIC_ENTITY, OUTSIDER_TOKEN))
  }

  @Test
  fun savingOrClearingADraft_withoutTheRoleToCollectData_is403() {
    val restricted = save(RESTRICTED_SURVEY, RESTRICTED_ENTITY, OUTSIDER_TOKEN)
    assertEquals(403, restricted.statusCode(), restricted.body())
    assertEquals(403, clear(RESTRICTED_SURVEY, RESTRICTED_ENTITY, OUTSIDER_TOKEN).statusCode())
    val unknown = save(UNKNOWN_SURVEY, RESTRICTED_ENTITY, OUTSIDER_TOKEN)
    assertEquals(403, unknown.statusCode())
    assertEquals(restricted.body().replace(RESTRICTED_SURVEY, UNKNOWN_SURVEY), unknown.body())

    // Anyone may view this survey, but not collect data in it.
    server.mutateSurvey(
      PUBLIC_SURVEY,
      SurveyMutation(acl_upsert = SurveyAcl(default_role = Role.ROLE_VIEWER)),
    )
    assertEquals(403, save(PUBLIC_SURVEY, PUBLIC_ENTITY, OUTSIDER_TOKEN).statusCode())
    assertEquals(200, state(PUBLIC_SURVEY, PUBLIC_ENTITY, OUTSIDER_TOKEN).statusCode())

    server.mutateSurvey(
      RESTRICTED_SURVEY,
      SurveyMutation(upsert = SurveyDef(trash_time = ofEpochSecond(1L, 0L))),
    )
    assertEquals(403, save(RESTRICTED_SURVEY, RESTRICTED_ENTITY, COLLECTOR_TOKEN).statusCode())
  }

  @Test
  fun twoUsersDraftsForTheSameEntity_areIndependent() {
    assertEquals(
      200,
      save(RESTRICTED_SURVEY, RESTRICTED_ENTITY, COLLECTOR_TOKEN, "Y29sbA").statusCode(),
    )
    assertDraft("", state(RESTRICTED_SURVEY, RESTRICTED_ENTITY, ORGANIZER_TOKEN))

    assertEquals(
      200,
      save(RESTRICTED_SURVEY, RESTRICTED_ENTITY, ORGANIZER_TOKEN, "b3Jn").statusCode(),
    )

    assertDraft("Y29sbA", state(RESTRICTED_SURVEY, RESTRICTED_ENTITY, COLLECTOR_TOKEN))
    assertDraft("b3Jn", state(RESTRICTED_SURVEY, RESTRICTED_ENTITY, ORGANIZER_TOKEN))
  }

  @Test
  fun aUserCannotClearOrReplaceAnotherUsersDraft() {
    assertEquals(
      200,
      save(RESTRICTED_SURVEY, RESTRICTED_ENTITY, COLLECTOR_TOKEN, "Y29sbA").statusCode(),
    )

    assertEquals(200, clear(RESTRICTED_SURVEY, RESTRICTED_ENTITY, ORGANIZER_TOKEN).statusCode())
    assertEquals(200, save(RESTRICTED_SURVEY, RESTRICTED_ENTITY, ORGANIZER_TOKEN, "").statusCode())
    assertEquals(403, clear(RESTRICTED_SURVEY, RESTRICTED_ENTITY, OUTSIDER_TOKEN).statusCode())
    assertEquals(401, clear(RESTRICTED_SURVEY, RESTRICTED_ENTITY, null).statusCode())
    assertDraft("Y29sbA", state(RESTRICTED_SURVEY, RESTRICTED_ENTITY, COLLECTOR_TOKEN))

    assertEquals(200, clear(RESTRICTED_SURVEY, RESTRICTED_ENTITY, COLLECTOR_TOKEN).statusCode())
    assertDraft("", state(RESTRICTED_SURVEY, RESTRICTED_ENTITY, COLLECTOR_TOKEN))
  }

  @Test
  fun aUserWhoLosesAccess_noLongerReadsItsDraft() {
    assertEquals(200, save(PUBLIC_SURVEY, PUBLIC_ENTITY, OUTSIDER_TOKEN).statusCode())
    assertDraft("ZHJhZnQ", state(PUBLIC_SURVEY, PUBLIC_ENTITY, OUTSIDER_TOKEN))

    server.mutateSurvey(
      PUBLIC_SURVEY,
      SurveyMutation(
        acl_upsert = SurveyAcl(sharing_policy = SharingPolicy.SHARING_POLICY_RESTRICTED)
      ),
    )

    assertEquals(404, state(PUBLIC_SURVEY, PUBLIC_ENTITY, OUTSIDER_TOKEN).statusCode())
  }
}
