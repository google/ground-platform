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
import io.grpc.CallOptions
import io.grpc.ManagedChannelBuilder
import io.grpc.MethodDescriptor
import io.grpc.Status
import io.grpc.StatusRuntimeException
import io.grpc.stub.ClientCalls
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.ByteBuffer
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.openforis.collectone.proto.survey.GetSceneTileUrlRequest
import org.openforis.collectone.proto.survey.GetSurveyRequest
import org.openforis.collectone.proto.survey.GetSurveyResponse
import org.openforis.collectone.proto.survey.ListSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.ListSurveyOverviewsResponse
import org.openforis.collectone.proto.survey.SurveyServiceServer
import org.openforis.collectone.server.auth.Authenticator
import org.openforis.collectone.server.data.CollectOneStore
import org.openforis.collectone.server.data.CollectOneStoreReader
import org.openforis.collectone.server.data.InMemoryDataStore
import org.openforis.collectone.server.service.CollectOneBackend
import org.openforis.collectone.server.service.devTest
import org.openforis.collectone.server.service.sampleBackend

/** Calls a running server over gRPC-Web (as browsers and the app do) and over native gRPC. */
class CollectOneServerTest {
  private lateinit var server: Server
  private val baseUrl
    get() = "http://127.0.0.1:${server.activeLocalPort()}"

  @BeforeTest
  fun start() {
    server = CollectOneServer.create(sampleBackend(), port = 0, authenticator = Authenticator.dev())
    server.start().join()
  }

  @AfterTest
  fun stop() {
    server.stop().join()
  }

  @Test
  fun grpcWeb_unaryCalls_andSyncTokens() {
    val survey =
      grpcWeb(
          "/openforis.collectone.v1.survey.SurveyService/GetSurvey",
          GetSurveyRequest.ADAPTER.encode(GetSurveyRequest(survey_id = KENYA)),
        )
        .messages
        .single()
        .let(GetSurveyResponse.ADAPTER::decode)
    assertEquals(KENYA, survey.survey?.survey_id)

    val overviews = listOverviews(ListSurveyOverviewsRequest())
    assertEquals(18, overviews.overviews.size)
    val delta = listOverviews(ListSurveyOverviewsRequest(sync_token = overviews.next_sync_token))
    assertTrue(delta.overviews.isEmpty())
    assertTrue(delta.next_sync_token.isNotEmpty())
  }

  @Test
  fun grpcWeb_reportsTokenErrorsAsGrpcStatuses() = devTest {
    val malformed =
      grpcWeb(
        LIST_SURVEY_OVERVIEWS,
        ListSurveyOverviewsRequest.ADAPTER.encode(ListSurveyOverviewsRequest(sync_token = "bad")),
      )
    assertEquals(Status.Code.INVALID_ARGUMENT.value(), malformed.status)

    // A token from another server process (another data epoch) can't be served.
    val otherToken =
      sampleBackend().ListSurveyOverviews(ListSurveyOverviewsRequest()).next_sync_token
    val stale =
      grpcWeb(
        LIST_SURVEY_OVERVIEWS,
        ListSurveyOverviewsRequest.ADAPTER.encode(
          ListSurveyOverviewsRequest(sync_token = otherToken)
        ),
      )
    assertEquals(Status.Code.FAILED_PRECONDITION.value(), stale.status)
  }

  @Test
  fun grpcWeb_reportsStatusRuntimeExceptionsWithTheirCode() {
    val response =
      grpcWeb(
        "/openforis.collectone.v1.survey.GeoDataService/GetSceneTileUrl",
        GetSceneTileUrlRequest.ADAPTER.encode(
          GetSceneTileUrlRequest(survey_id = KENYA, scene_id = "bad")
        ),
      )
    assertEquals(Status.Code.INVALID_ARGUMENT.value(), response.status)
  }

  @Test
  fun nativeGrpc_unary() {
    val definition =
      WireGrpcBindings.bind(
        SurveyServiceServer::class.java,
        sampleBackend(),
        CoroutineScope(Dispatchers.Default),
      )
    @Suppress("UNCHECKED_CAST")
    val getSurvey =
      definition
        .getMethod("openforis.collectone.v1.survey.SurveyService/GetSurvey")
        .methodDescriptor as MethodDescriptor<Any, Any>
    val channel =
      ManagedChannelBuilder.forAddress("127.0.0.1", server.activeLocalPort()).usePlaintext().build()
    try {
      val response =
        ClientCalls.blockingUnaryCall(
          channel,
          getSurvey,
          CallOptions.DEFAULT,
          GetSurveyRequest(survey_id = KENYA),
        ) as GetSurveyResponse
      assertEquals(KENYA, response.survey?.survey_id)

      @Suppress("UNCHECKED_CAST")
      val listOverviews =
        definition
          .getMethod("openforis.collectone.v1.survey.SurveyService/ListSurveyOverviews")
          .methodDescriptor as MethodDescriptor<Any, Any>
      val error =
        assertFailsWith<StatusRuntimeException> {
          ClientCalls.blockingUnaryCall(
            channel,
            listOverviews,
            CallOptions.DEFAULT,
            ListSurveyOverviewsRequest(sync_token = "bad"),
          )
        }
      assertEquals(Status.Code.INVALID_ARGUMENT, error.status.code)
    } finally {
      channel.shutdownNow()
    }
  }

  @Test
  fun firebaseMode_rejectsCallsWithoutAToken() {
    val firebaseServer =
      CollectOneServer.create(
        sampleBackend(),
        port = 0,
        authenticator = Authenticator.firebase("test-project"),
      )
    firebaseServer.start().join()
    try {
      val response =
        grpcWeb(
          "/openforis.collectone.v1.survey.SurveyService/GetSurvey",
          GetSurveyRequest.ADAPTER.encode(GetSurveyRequest(survey_id = KENYA)),
          base = "http://127.0.0.1:${firebaseServer.activeLocalPort()}",
        )
      assertEquals(Status.Code.UNAUTHENTICATED.value(), response.status)
    } finally {
      firebaseServer.stop().join()
    }
  }

  @Test
  fun devMode_registersTheUserNamedByHeaders() = devTest {
    val backend = sampleBackend()
    val devServer = CollectOneServer.create(backend, port = 0, authenticator = Authenticator.dev())
    devServer.start().join()
    try {
      val response =
        grpcWeb(
          LIST_SURVEY_OVERVIEWS,
          ListSurveyOverviewsRequest.ADAPTER.encode(ListSurveyOverviewsRequest()),
          base = "http://127.0.0.1:${devServer.activeLocalPort()}",
          headers =
            mapOf(
              Authenticator.DEV_USER_ID_HEADER to "uid-collector-two",
              Authenticator.DEV_USER_EMAIL_HEADER to "collector.two@example.org",
            ),
        )
      assertEquals(0, response.status)
      val entry =
        backend
          .GetSurveyAcl(
            org.openforis.collectone.proto.survey.GetSurveyAclRequest(survey_id = KENYA)
          )
          .acl
          ?.entries
          ?.single { it.email == "collector.two@example.org" }
      assertEquals("uid-collector-two", entry?.user_id)
    } finally {
      devServer.stop().join()
    }
  }

  @Test
  fun healthCheck_isServing() {
    val response =
      HttpClient.newHttpClient()
        .send(
          HttpRequest.newBuilder(URI("$baseUrl/healthz")).GET().build(),
          HttpResponse.BodyHandlers.discarding(),
        )
    assertEquals(200, response.statusCode())
  }

  @Test
  fun healthCheck_isAlsoServedAtAPathCloudRunDoesNotReserve() {
    val response =
      HttpClient.newHttpClient()
        .send(
          HttpRequest.newBuilder(URI("$baseUrl/health")).GET().build(),
          HttpResponse.BodyHandlers.discarding(),
        )
    assertEquals(200, response.statusCode())
  }

  private fun listOverviews(request: ListSurveyOverviewsRequest): ListSurveyOverviewsResponse {
    val response =
      grpcWeb(LIST_SURVEY_OVERVIEWS, ListSurveyOverviewsRequest.ADAPTER.encode(request))
    assertEquals(0, response.status)
    return ListSurveyOverviewsResponse.ADAPTER.decode(response.messages.single())
  }

  /** Response messages and grpc-status (from the headers or the trailers) of a gRPC-Web call. */
  private class GrpcWebResponse(val messages: List<ByteArray>, val status: Int?)

  @Test
  fun stop_cancelsTheCallsStillRunning() {
    val reading = CompletableDeferred<Unit>()
    val cancelled = CompletableDeferred<Unit>()
    val stuckStore =
      object : CollectOneStore by InMemoryDataStore(loadSeed(null)) {
        override suspend fun <T> read(block: (CollectOneStoreReader) -> T): T {
          reading.complete(Unit)
          try {
            awaitCancellation()
          } finally {
            cancelled.complete(Unit)
          }
        }
      }
    val stuckServer =
      CollectOneServer.create(
        CollectOneBackend(stuckStore),
        port = 0,
        authenticator = Authenticator.dev(),
      )
    stuckServer.start().join()
    val request = GetSurveyRequest.ADAPTER.encode(GetSurveyRequest(survey_id = KENYA))
    HttpClient.newHttpClient()
      .sendAsync(
        HttpRequest.newBuilder(
            URI(
              "http://127.0.0.1:${stuckServer.activeLocalPort()}" +
                "/openforis.collectone.v1.survey.SurveyService/GetSurvey"
            )
          )
          .header("content-type", "application/grpc-web+proto")
          .header("x-grpc-web", "1")
          .POST(HttpRequest.BodyPublishers.ofByteArray(grpcWebFrame(request)))
          .build(),
        HttpResponse.BodyHandlers.discarding(),
      )
    runBlocking { withTimeout(STUCK_CALL_TIMEOUT) { reading.await() } }

    stuckServer.stop().join()

    runBlocking { withTimeout(STUCK_CALL_TIMEOUT) { cancelled.await() } }
  }

  private fun grpcWebFrame(message: ByteArray): ByteArray =
    ByteBuffer.allocate(5 + message.size).put(0).putInt(message.size).put(message).array()

  /** Sends one gRPC-Web request and returns its messages and status. */
  private fun grpcWeb(
    path: String,
    request: ByteArray,
    base: String = baseUrl,
    headers: Map<String, String> = emptyMap(),
  ): GrpcWebResponse {
    val response =
      HttpClient.newHttpClient()
        .send(
          HttpRequest.newBuilder(URI(base + path))
            .header("content-type", "application/grpc-web+proto")
            .header("x-grpc-web", "1")
            .apply { headers.forEach { (name, value) -> header(name, value) } }
            .POST(HttpRequest.BodyPublishers.ofByteArray(grpcWebFrame(request)))
            .build(),
          HttpResponse.BodyHandlers.ofByteArray(),
        )
    assertEquals(200, response.statusCode())
    // A trailers-only response carries the status in its headers.
    response.headers().firstValue("grpc-status").orElse(null)?.let { status ->
      return GrpcWebResponse(emptyList(), status.toInt())
    }
    val buffer = ByteBuffer.wrap(response.body())
    val messages = mutableListOf<ByteArray>()
    var status: Int? = null
    while (buffer.hasRemaining()) {
      val flags = buffer.get().toInt()
      val payload = ByteArray(buffer.getInt()).also { buffer.get(it) }
      if (flags and 0x80 != 0) {
        status =
          payload
            .decodeToString()
            .lines()
            .firstOrNull { it.startsWith("grpc-status:") }
            ?.substringAfter(':')
            ?.trim()
            ?.toInt()
      } else {
        messages += payload
      }
    }
    return GrpcWebResponse(messages, status)
  }

  companion object {
    val STUCK_CALL_TIMEOUT = 10.seconds
    const val KENYA = "00000033-6b50-51cd-ac94-baea2ea06d65"
    const val LIST_SURVEY_OVERVIEWS =
      "/openforis.collectone.v1.survey.SurveyService/ListSurveyOverviews"
  }
}
