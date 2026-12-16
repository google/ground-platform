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
import org.openforis.collectone.proto.survey.SharingPolicy
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyMutation
import org.openforis.collectone.proto.survey.SurveyState
import org.openforis.collectone.server.app.CollectOneServer
import org.openforis.collectone.server.auth.Authenticator
import org.openforis.collectone.server.service.AuthorizationTest
import org.openforis.collectone.server.service.sampleBackend
import org.openforis.collectone.server.web.LinkAccessTestServer.Companion.COLLECTOR_TOKEN
import org.openforis.collectone.server.web.LinkAccessTestServer.Companion.LINK_SURVEY
import org.openforis.collectone.server.web.LinkAccessTestServer.Companion.ORGANIZATION_SURVEY
import org.openforis.collectone.server.web.LinkAccessTestServer.Companion.ORGANIZER_TOKEN
import org.openforis.collectone.server.web.LinkAccessTestServer.Companion.OUTSIDER_TOKEN
import org.openforis.collectone.server.web.LinkAccessTestServer.Companion.PUBLIC_SURVEY
import org.openforis.collectone.server.web.LinkAccessTestServer.Companion.RESTRICTED_SURVEY
import org.openforis.collectone.server.web.LinkAccessTestServer.Companion.UNKNOWN_SURVEY

/**
 * Who may read a survey's KML (`GET /kml/surveys/:surveyId`): anyone for surveys readable without
 * signing in, callers who can view the survey otherwise, and nobody for a survey in Trash. Every
 * refusal is the answer for a survey that doesn't exist.
 */
class KmlExportAccessWebServiceTest {
  private val server = LinkAccessTestServer()

  @AfterTest fun stop() = server.close()

  private fun kml(surveyId: String, token: String? = null, query: String = "") =
    server.send("GET", "/kml/surveys/$surveyId.kml$query", token)

  private fun assertServed(response: HttpResponse<String>) {
    assertEquals(200, response.statusCode(), response.body())
    assertTrue("<kml" in response.body(), response.body())
  }

  /** Asserts [response] is the answer for a survey that doesn't exist, naming only [surveyId]. */
  private fun assertRefusedAsUnknown(surveyId: String, response: HttpResponse<String>) {
    val unknown = kml(UNKNOWN_SURVEY)
    assertEquals(404, unknown.statusCode())
    assertEquals(unknown.statusCode(), response.statusCode(), response.body())
    assertEquals(unknown.body().replace(UNKNOWN_SURVEY, surveyId), response.body())
    assertEquals(
      unknown.headers().firstValue("content-type"),
      response.headers().firstValue("content-type"),
    )
    assertFalse(response.headers().firstValue("etag").isPresent)
  }

  @Test
  fun publicAndLinkSurveys_areServedWithoutCredentials() {
    assertServed(kml(PUBLIC_SURVEY))
    assertTrue("PLT-GE-01" in kml(PUBLIC_SURVEY).body())
    assertServed(kml(LINK_SURVEY))
  }

  @Test
  fun restrictedOrganizationAndUnknownSurveys_areRefusedIdenticallyWithoutCredentials() {
    val restricted = kml(RESTRICTED_SURVEY)
    assertRefusedAsUnknown(RESTRICTED_SURVEY, restricted)
    assertFalse("Kenya" in restricted.body(), restricted.body())
    assertRefusedAsUnknown(ORGANIZATION_SURVEY, kml(ORGANIZATION_SURVEY))
  }

  @Test
  fun aSurveyMadeRestricted_isRefusedOnTheNextRequest() {
    assertServed(kml(PUBLIC_SURVEY))
    server.mutateSurvey(
      PUBLIC_SURVEY,
      SurveyMutation(
        acl_upsert = SurveyAcl(sharing_policy = SharingPolicy.SHARING_POLICY_RESTRICTED)
      ),
    )
    assertRefusedAsUnknown(PUBLIC_SURVEY, kml(PUBLIC_SURVEY))
  }

  @Test
  fun aSurveyInTrash_isRefusedAsUnknown_evenToItsOrganizer() {
    server.mutateSurvey(PUBLIC_SURVEY, SurveyMutation(upsert = SurveyDef(trash_time = TRASHED_AT)))
    assertRefusedAsUnknown(PUBLIC_SURVEY, kml(PUBLIC_SURVEY))

    server.mutateSurvey(
      RESTRICTED_SURVEY,
      SurveyMutation(upsert = SurveyDef(trash_time = TRASHED_AT)),
    )
    assertRefusedAsUnknown(RESTRICTED_SURVEY, kml(RESTRICTED_SURVEY, ORGANIZER_TOKEN))
  }

  @Test
  fun draftAndClosedSurveys_followTheirSharingPolicy() {
    for (state in listOf(SurveyState.SURVEY_STATE_DRAFT, SurveyState.SURVEY_STATE_CLOSED)) {
      server.mutateSurvey(PUBLIC_SURVEY, SurveyMutation(upsert = SurveyDef(state = state)))
      server.mutateSurvey(RESTRICTED_SURVEY, SurveyMutation(upsert = SurveyDef(state = state)))

      assertServed(kml(PUBLIC_SURVEY))
      assertRefusedAsUnknown(RESTRICTED_SURVEY, kml(RESTRICTED_SURVEY))
      assertServed(kml(RESTRICTED_SURVEY, COLLECTOR_TOKEN))
    }
  }

  @Test
  fun networkLinkMode_followsTheSameRule() {
    val publicLink = kml(PUBLIC_SURVEY, query = "?mode=networklink")
    assertServed(publicLink)
    assertTrue("<NetworkLink" in publicLink.body(), publicLink.body())

    assertRefusedAsUnknown(RESTRICTED_SURVEY, kml(RESTRICTED_SURVEY, query = "?mode=networklink"))
    assertRefusedAsUnknown(
      RESTRICTED_SURVEY,
      kml(RESTRICTED_SURVEY, OUTSIDER_TOKEN, "?mode=networklink"),
    )
    assertRefusedAsUnknown(RESTRICTED_SURVEY, kml(RESTRICTED_SURVEY, query = "?source=networklink"))
    val asCollector = kml(RESTRICTED_SURVEY, COLLECTOR_TOKEN, "?mode=networklink")
    assertServed(asCollector)
    assertTrue("<NetworkLink" in asCollector.body(), asCollector.body())
  }

  @Test
  fun aCallerWhoCanViewARestrictedSurvey_isServed_andAnOutsiderIsNot() {
    val asCollector = kml(RESTRICTED_SURVEY, COLLECTOR_TOKEN)
    assertServed(asCollector)
    assertTrue("Plot NYR-112" in asCollector.body())
    assertEquals(
      "private, no-cache",
      asCollector.headers().firstValue("cache-control").orElse(""),
    )
    assertTrue("authorization" in asCollector.headers().allValues("vary").joinToString())

    assertRefusedAsUnknown(RESTRICTED_SURVEY, kml(RESTRICTED_SURVEY, OUTSIDER_TOKEN))
  }

  @Test
  fun credentialsThatAreNotValid_countAsNone() {
    assertRefusedAsUnknown(RESTRICTED_SURVEY, kml(RESTRICTED_SURVEY, "not-a-token"))
    assertServed(kml(PUBLIC_SURVEY, "not-a-token"))
  }

  @Test
  fun aSurveyWhoseCollectorsSeeOnlyTheirOwnRecords_exportsEachReaderOnlyWhatItCouldList() {
    server.createParcel(AuthorizationTest.COLLECTOR, "Collector Parcel")
    assertTrue("Collector Parcel" in kml(RESTRICTED_SURVEY, ORGANIZER_TOKEN).body())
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

    val anonymous = kml(RESTRICTED_SURVEY)
    assertServed(anonymous)
    assertFalse("Collector Parcel" in anonymous.body(), anonymous.body())
    assertFalse("Collector Parcel" in kml(RESTRICTED_SURVEY, OUTSIDER_TOKEN).body())
    assertTrue("Collector Parcel" in kml(RESTRICTED_SURVEY, COLLECTOR_TOKEN).body())
    assertTrue("Collector Parcel" in kml(RESTRICTED_SURVEY, ORGANIZER_TOKEN).body())
  }

  @Test
  fun inDevelopmentMode_aRequestWithoutIdentityHeadersHasNoCaller() {
    val devServer =
      CollectOneServer.create(sampleBackend(), port = 0, authenticator = Authenticator.dev())
    devServer.start().join()
    try {
      val client = java.net.http.HttpClient.newHttpClient()
      fun get(surveyId: String, vararg headers: String): HttpResponse<String> {
        val request =
          java.net.http.HttpRequest.newBuilder(
            java.net.URI(
              "http://127.0.0.1:${devServer.activeLocalPort()}/kml/surveys/$surveyId.kml"
            )
          )
        if (headers.isNotEmpty()) request.headers(*headers)
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString())
      }
      assertEquals(404, get(RESTRICTED_SURVEY).statusCode())
      assertEquals(200, get(PUBLIC_SURVEY).statusCode())
      assertEquals(200, get(RESTRICTED_SURVEY, "x-dev-user-id", "uid-collector-one").statusCode())
      assertEquals(404, get(RESTRICTED_SURVEY, "x-dev-user-id", "uid-outsider").statusCode())
    } finally {
      devServer.stop().join()
    }
  }

  private companion object {
    val TRASHED_AT = ofEpochSecond(1L, 0L)
  }
}
