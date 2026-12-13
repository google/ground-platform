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
package org.openforis.collectone.server.app

import com.linecorp.armeria.server.Server
import io.grpc.Status
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.ByteBuffer
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.data.EntityMutation
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.forms.TypedValue
import org.openforis.collectone.proto.survey.GetSurveyRequest
import org.openforis.collectone.server.auth.Authenticator
import org.openforis.collectone.server.data.CollectOneStore
import org.openforis.collectone.server.data.CollectOneStoreReader
import org.openforis.collectone.server.data.InMemoryDataStore
import org.openforis.collectone.server.service.AuthorizationTest
import org.openforis.collectone.server.service.CollectOneBackend
import org.openforis.collectone.server.service.sampleBackend
import org.openforis.collectone.server.web.RecordedLog
import org.openforis.collectone.server.web.RefusedRequestLog
import org.slf4j.event.Level

/** What a running server logs when it refuses a call made over gRPC-Web, as the apps make them. */
class RefusedRequestLoggingTest {
  private val recorded = RecordedLog()
  private var server: Server? = null

  private fun start(backend: CollectOneBackend = sampleBackend()): String {
    val started =
      CollectOneServer.create(
        backend,
        port = 0,
        authenticator = Authenticator.dev(),
        refusedRequests = RefusedRequestLog(recorded.logger),
      )
    started.start().join()
    server = started
    return "http://127.0.0.1:${started.activeLocalPort()}"
  }

  @AfterTest
  fun stop() {
    server?.stop()?.join()
  }

  @Test
  fun aRefusedMutation_isLoggedOnce_withoutTheCallersIdentityOrTheRequestsContent() {
    val baseUrl = start()
    val caller = AuthorizationTest.FIELD_LEAD
    val key = "Farmer of ada@example.org\nRefused RPC [method=Forged/Call, status=OK]"

    val status =
      grpcWeb(
        baseUrl + MUTATE_DATA_PATH,
        MutateDataRequest.ADAPTER.encode(mutationWriting(key, "Grace Wanjiku")),
        mapOf(
          Authenticator.DEV_USER_ID_HEADER to caller.userId,
          Authenticator.DEV_USER_EMAIL_HEADER to caller.email,
          Authenticator.DEV_USER_NAME_HEADER to "Fiona Lead",
          "authorization" to "Bearer $BEARER_TOKEN",
        ),
      )

    assertEquals(Status.Code.INVALID_ARGUMENT.value(), status)
    assertEquals(
      listOf(
        "Refused RPC [method=openforis.collectone.v1.data.DataService/MutateData, " +
          "status=INVALID_ARGUMENT, survey=${AuthorizationTest.KENYA}, " +
          "caller=${caller.userId}] 1 invalid entity property key(s). Property keys must start " +
          "with a letter or '_' and contain only letters, digits, '_', '.', or '-'."
      ),
      recorded.allMessages(),
    )
    assertEquals(1, recorded.messages(Level.WARN).size)
    val line = recorded.allMessages().single()
    for (secret in
      listOf(caller.email, "Fiona", BEARER_TOKEN, "Bearer", "Farmer", "ada@", "Forged", "Grace")) {
      assertFalse(secret in line, "$secret in $line")
    }
    assertEquals(1, line.lines().size, line)
  }

  @Test
  fun aRefusedRead_isLoggedOnce_andAnAcceptedCallIsNot() {
    val baseUrl = start()
    val request =
      GetSurveyRequest.ADAPTER.encode(GetSurveyRequest(survey_id = AuthorizationTest.KENYA))
    fun headersOf(userId: String, email: String) =
      mapOf(
        Authenticator.DEV_USER_ID_HEADER to userId,
        Authenticator.DEV_USER_EMAIL_HEADER to email,
      )
    val outsider = AuthorizationTest.OUTSIDER
    val collector = AuthorizationTest.COLLECTOR

    val accepted =
      grpcWeb(baseUrl + GET_SURVEY_PATH, request, headersOf(collector.userId, collector.email))
    assertEquals(Status.Code.OK.value(), accepted)
    assertEquals(emptyList(), recorded.allMessages())

    val refused =
      grpcWeb(baseUrl + GET_SURVEY_PATH, request, headersOf(outsider.userId, outsider.email))

    assertEquals(Status.Code.PERMISSION_DENIED.value(), refused)
    val line = recorded.messages(Level.WARN).single()
    assertEquals(1, recorded.allMessages().size)
    assertTrue(
      line.startsWith(
        "Refused RPC [method=openforis.collectone.v1.survey.SurveyService/GetSurvey, " +
          "status=PERMISSION_DENIED, survey=${AuthorizationTest.KENYA}, caller=${outsider.userId}] "
      ),
      line,
    )
    assertFalse(outsider.email in line, line)
  }

  @Test
  fun anUnexpectedFailure_isNotLoggedAsARefusal() {
    val failingStore =
      object : CollectOneStore by InMemoryDataStore(loadSeed(null)) {
        override suspend fun <T> read(block: (CollectOneStoreReader) -> T): T =
          error("The store is unavailable")
      }
    val baseUrl = start(CollectOneBackend(failingStore))

    val status =
      grpcWeb(
        baseUrl + GET_SURVEY_PATH,
        GetSurveyRequest.ADAPTER.encode(GetSurveyRequest(survey_id = AuthorizationTest.KENYA)),
        emptyMap(),
      )

    // StatusMapper logs it as an error, with its stack trace.
    assertEquals(Status.Code.INTERNAL.value(), status)
    assertEquals(emptyList(), recorded.allMessages())
  }

  private fun mutationWriting(key: String, value: String): MutateDataRequest {
    val entityId = "5f0c2b1e-7d1a-4e0b-9a55-0c7d7f6f2a10"
    return MutateDataRequest(
      survey_id = AuthorizationTest.KENYA,
      mutations =
        listOf(
          DataMutation(
            mutation_id = "refused-1",
            client_id = "refused-request-logging-test",
            client_seq = 1L,
            entity_mutation =
              EntityMutation(
                entity_id = entityId,
                upsert =
                  EntityRecord(
                    entity_id = entityId,
                    label = "Plot of $value",
                    properties = mapOf(key to TypedValue(string_value = value)),
                  ),
              ),
          )
        ),
    )
  }

  /** Sends one gRPC-Web request and returns its grpc-status, from the headers or the trailers. */
  private fun grpcWeb(url: String, request: ByteArray, headers: Map<String, String>): Int? {
    val frame = ByteBuffer.allocate(5 + request.size).put(0).putInt(request.size).put(request)
    val response =
      HttpClient.newHttpClient()
        .send(
          HttpRequest.newBuilder(URI(url))
            .header("content-type", "application/grpc-web+proto")
            .header("x-grpc-web", "1")
            .apply { headers.forEach { (name, value) -> header(name, value) } }
            .POST(HttpRequest.BodyPublishers.ofByteArray(frame.array()))
            .build(),
          HttpResponse.BodyHandlers.ofByteArray(),
        )
    assertEquals(200, response.statusCode())
    response.headers().firstValue("grpc-status").orElse(null)?.let {
      return it.toInt()
    }
    val buffer = ByteBuffer.wrap(response.body())
    while (buffer.hasRemaining()) {
      val flags = buffer.get().toInt()
      val payload = ByteArray(buffer.getInt()).also { buffer.get(it) }
      if (flags and TRAILERS_FLAG != 0) {
        return payload
          .decodeToString()
          .lines()
          .firstOrNull { it.startsWith("grpc-status:") }
          ?.substringAfter(':')
          ?.trim()
          ?.toInt()
      }
    }
    return null
  }

  private companion object {
    const val MUTATE_DATA_PATH = "/openforis.collectone.v1.data.DataService/MutateData"
    const val GET_SURVEY_PATH = "/openforis.collectone.v1.survey.SurveyService/GetSurvey"
    const val BEARER_TOKEN = "caller-id-token-4f9a"
    const val TRAILERS_FLAG = 0x80
  }
}
