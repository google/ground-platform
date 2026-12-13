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

import com.linecorp.armeria.server.Server
import io.grpc.Metadata
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.openforis.collectone.core.geo.GeometryProtos
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.data.EntityMutation
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.survey.MutateSurveyRequest
import org.openforis.collectone.proto.survey.SurveyMutation
import org.openforis.collectone.server.app.CollectOneServer
import org.openforis.collectone.server.auth.Authenticator
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.auth.CallerElement
import org.openforis.collectone.server.service.AuthorizationTest
import org.openforis.collectone.server.service.CollectOneBackend
import org.openforis.collectone.server.service.sampleBackend
import org.openforis.collectone.server.service.testId

/**
 * A server over the bundled sample seed for tests of who may read a survey's KML and balloon state.
 * Its authenticator is strict, as in production: a request names its caller with one of [tokens] as
 * a bearer token, and a request without one has no caller.
 */
internal class LinkAccessTestServer(
  private val tokens: Map<String, Caller> =
    mapOf(
      ORGANIZER_TOKEN to AuthorizationTest.FIELD_LEAD,
      COLLECTOR_TOKEN to AuthorizationTest.COLLECTOR,
      OUTSIDER_TOKEN to AuthorizationTest.OUTSIDER,
    )
) : AutoCloseable {
  val backend: CollectOneBackend = sampleBackend()
  private val authenticator = Authenticator { headers ->
    val token = headers.get(AUTHORIZATION)?.removePrefix("Bearer ")?.trim().orEmpty()
    tokens[token] ?: throw unauthenticated("Sign in required")
  }
  private val server: Server =
    CollectOneServer.create(backend, port = 0, authenticator = authenticator).also {
      it.start().join()
    }
  private val client = HttpClient.newHttpClient()

  /** Sends [method] to [path], as the caller of [token] when one is given. */
  fun send(
    method: String,
    path: String,
    token: String? = null,
    body: String? = null,
  ): HttpResponse<String> {
    val publisher =
      body?.let(HttpRequest.BodyPublishers::ofString) ?: HttpRequest.BodyPublishers.noBody()
    val request =
      HttpRequest.newBuilder(URI("http://127.0.0.1:${server.activeLocalPort()}$path"))
        .method(method, publisher)
    if (body != null) request.header("content-type", "application/json")
    if (token != null) request.header("authorization", "Bearer $token")
    return client.send(request.build(), HttpResponse.BodyHandlers.ofString())
  }

  /** Applies [mutations] to survey [surveyId] as an administrator. */
  fun mutateSurvey(surveyId: String, vararg mutations: SurveyMutation) {
    runBlocking {
      withContext(CallerElement(AuthorizationTest.ADMIN)) {
        backend.registerCaller(AuthorizationTest.ADMIN)
        backend.MutateSurvey(
          MutateSurveyRequest(survey_id = surveyId, mutations = mutations.toList())
        )
      }
    }
  }

  /** Creates a map feature labelled [label] in [RESTRICTED_SURVEY]'s parcels layer as [caller]. */
  fun createParcel(caller: Caller, label: String) {
    val ring =
      listOf(-0.4200 to 36.9500, -0.4200 to 36.9510, -0.4210 to 36.9510, -0.4200 to 36.9500)
    runBlocking {
      withContext(CallerElement(caller)) {
        backend.registerCaller(caller)
        backend.MutateData(
          MutateDataRequest(
            survey_id = RESTRICTED_SURVEY,
            mutations =
              listOf(
                DataMutation(
                  client_id = "client-$label",
                  client_seq = 1L,
                  entity_mutation =
                    EntityMutation(
                      dataset_id = "coffee_parcels",
                      entity_id = testId(label),
                      upsert =
                        EntityRecord(
                          entity_id = testId(label),
                          survey_id = RESTRICTED_SURVEY,
                          dataset_id = "coffee_parcels",
                          label = label,
                          geometry =
                            GeometryProtos.polygon(
                              listOf(ring.map { (lat, lng) -> GeometryProtos.position(lat, lng) })
                            ),
                        ),
                    ),
                )
              ),
          )
        )
      }
    }
  }

  override fun close() {
    server.stop().join()
  }

  companion object {
    const val ORGANIZER_TOKEN = "organizer-token"
    const val COLLECTOR_TOKEN = "collector-token"
    const val OUTSIDER_TOKEN = "outsider-token"

    /** Shared with the public (`PUBLIC`) in the seed. */
    const val PUBLIC_SURVEY = "00000037-7e4a-5b2c-9d18-3f8a61c4e902"

    /** An entity of [PUBLIC_SURVEY] whose status is "Completed". */
    const val PUBLIC_ENTITY = "00000041-7e4a-5b2c-9d18-3f8a61c4e901"

    /** Shared with anyone who has the link (`ANYONE_WITH_LINK`) in the seed. */
    const val LINK_SURVEY = "00000031-ffc6-5c8e-934c-d14ec07533ad"

    /** `RESTRICTED` in the seed; the collector and the organizer are on its ACL. */
    const val RESTRICTED_SURVEY = "00000033-6b50-51cd-ac94-baea2ea06d65"

    /** An entity of [RESTRICTED_SURVEY], labelled "Plot NYR-112 • Kariuki Hillside Parcel". */
    const val RESTRICTED_ENTITY = "00000009-1699-51bb-b7a3-f90a60bedd4d"

    /** Shared with its organization (`ORGANIZATION`) in the seed. */
    const val ORGANIZATION_SURVEY = "00000035-caf4-571e-b907-f506f92666ab"

    /** No survey has this ID. */
    const val UNKNOWN_SURVEY = "00000099-0000-4000-8000-000000000099"

    private val AUTHORIZATION: Metadata.Key<String> =
      Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER)
  }
}
