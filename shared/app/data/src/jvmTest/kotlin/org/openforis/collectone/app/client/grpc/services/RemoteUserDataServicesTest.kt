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
package org.openforis.collectone.app.client.grpc.services

import com.squareup.wire.ProtoAdapter
import com.squareup.wire.WireRpc
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlin.reflect.full.callSuspend
import kotlin.reflect.jvm.kotlinFunction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.openforis.collectone.app.client.grpc.GrpcWebException
import org.openforis.collectone.app.client.grpc.GrpcWebTransport
import org.openforis.collectone.core.sync.GrpcWebFraming
import org.openforis.collectone.proto.data.DataServiceServer
import org.openforis.collectone.proto.feedback.FeedbackServiceServer
import org.openforis.collectone.proto.library.LibraryServiceServer
import org.openforis.collectone.proto.survey.GetSurveyRequest
import org.openforis.collectone.proto.survey.GetSurveyResponse
import org.openforis.collectone.proto.survey.ListSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.OrganizationServiceServer
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyServiceServer
import org.openforis.collectone.proto.userdata.ClientVersionServiceServer

/**
 * Verifies that every remote adapter calls the path declared by the Wire `@WireRpc` annotation, and
 * that [GrpcWebTransport] frames requests and parses responses and trailers.
 */
class RemoteUserDataServicesTest {
  private val trailerOk = GrpcWebFraming.frame("grpc-status:0\r\n".encodeToByteArray(), 0x80)

  @Test
  fun everyRpc_callsItsWireRpcPath() = runBlocking {
    val requestedPaths = mutableListOf<String>()
    var responseAdapter: ProtoAdapter<Any>? = null
    val engine = MockEngine { request ->
      requestedPaths += request.url.encodedPath
      assertEquals("1", request.headers["X-Grpc-Web"])
      val body = responseAdapter!!.encode(responseAdapter!!.newBuilderDefault())
      respond(
        content = GrpcWebFraming.frame(body) + trailerOk,
        status = HttpStatusCode.OK,
        headers = headersOf(HttpHeaders.ContentType, "application/grpc-web+proto"),
      )
    }
    val client = remoteUserDataGrpcClient(GrpcWebTransport("http://test", HttpClient(engine)))
    val services =
      listOf(
        SurveyServiceServer::class.java to client.surveyService,
        OrganizationServiceServer::class.java to client.organizationService,
        LibraryServiceServer::class.java to client.libraryService,
        DataServiceServer::class.java to client.dataService,
        ClientVersionServiceServer::class.java to requireNotNull(client.clientVersionService),
        FeedbackServiceServer::class.java to requireNotNull(client.feedbackService),
      )
    var rpcCount = 0
    for ((serviceInterface, implementation) in services) {
      for (method in serviceInterface.methods) {
        val rpc = method.getAnnotation(WireRpc::class.java) ?: continue
        @Suppress("UNCHECKED_CAST")
        responseAdapter = ProtoAdapter.get(rpc.responseAdapter) as ProtoAdapter<Any>
        val request = method.parameterTypes[0].getDeclaredConstructor().newInstance()
        method.kotlinFunction!!.callSuspend(implementation, request)
        assertEquals(rpc.path, requestedPaths.last())
        rpcCount++
      }
    }
    assertEquals(40, rpcCount)
  }

  @Test
  fun unary_decodesTheResponseMessage() = runBlocking {
    val expected = GetSurveyResponse(survey = SurveyDef(survey_id = "s1", title = "Survey"))
    val engine = MockEngine { request ->
      val body = request.body.toByteArray()
      // 5-byte frame header, then the encoded request.
      assertEquals(0, body[0].toInt())
      assertEquals(
        GetSurveyRequest(survey_id = "s1"),
        GetSurveyRequest.ADAPTER.decode(body.copyOfRange(5, body.size)),
      )
      respond(
        GrpcWebFraming.frame(GetSurveyResponse.ADAPTER.encode(expected)) + trailerOk,
        headers = grpcWebHeaders,
      )
    }
    val service = RemoteSurveyService(GrpcWebTransport("http://test/", HttpClient(engine)))
    assertEquals(expected, service.GetSurvey(GetSurveyRequest(survey_id = "s1")))
  }

  @Test
  fun calls_carryTheIdToken_andRetryOnceWithARefreshedToken() =
    runBlocking<Unit> {
      val response = GetSurveyResponse(survey = SurveyDef(survey_id = "s1"))
      val seen = mutableListOf<String?>()
      val engine = MockEngine { request ->
        val authorization = request.headers[HttpHeaders.Authorization]
        seen += authorization
        if (authorization == "Bearer stale") {
          respond(
            ByteArray(0),
            headers =
              headersOf(
                HttpHeaders.ContentType to listOf("application/grpc-web+proto"),
                "grpc-status" to listOf("16"),
              ),
          )
        } else {
          respond(
            GrpcWebFraming.frame(GetSurveyResponse.ADAPTER.encode(response)) + trailerOk,
            headers = grpcWebHeaders,
          )
        }
      }
      val transport =
        GrpcWebTransport(
          "http://test",
          HttpClient(engine),
          authToken = { forceRefresh: Boolean -> if (forceRefresh) "fresh" else "stale" },
        )

      val result: GetSurveyResponse = RemoteSurveyService(transport).GetSurvey(GetSurveyRequest())
      assertEquals(response, result)
      assertEquals<List<String?>>(listOf("Bearer stale", "Bearer fresh"), seen)
    }

  @Test
  fun calls_withoutAToken_sendNoAuthorization() =
    runBlocking<Unit> {
      var authorization: String? = "unset"
      val engine = MockEngine { request ->
        authorization = request.headers[HttpHeaders.Authorization]
        respond(
          GrpcWebFraming.frame(GetSurveyResponse.ADAPTER.encode(GetSurveyResponse())) + trailerOk,
          headers = grpcWebHeaders,
        )
      }

      RemoteSurveyService(GrpcWebTransport("http://test", HttpClient(engine)))
        .GetSurvey(GetSurveyRequest())
      assertNull(authorization)
    }

  @Test
  fun errorStatus_inTrailersOrHeaders_throws() = runBlocking {
    val inTrailers = MockEngine {
      respond(
        GrpcWebFraming.frame(
          "grpc-status:5\r\ngrpc-message:can%27t%20find%20it\r\n".encodeToByteArray(),
          0x80,
        ),
        headers = grpcWebHeaders,
      )
    }
    val trailerError =
      assertFailsWith<GrpcWebException> {
        RemoteSurveyService(GrpcWebTransport("http://test", HttpClient(inTrailers)))
          .GetSurvey(GetSurveyRequest())
      }
    assertEquals(5, trailerError.status)
    assertTrue("can't find it" in trailerError.message!!, trailerError.message)

    val trailersOnly = MockEngine {
      respond(
        ByteArray(0),
        headers =
          headersOf(
            HttpHeaders.ContentType to listOf("application/grpc-web+proto"),
            "grpc-status" to listOf("16"),
          ),
      )
    }
    val headerError =
      assertFailsWith<GrpcWebException> {
        RemoteSurveyService(GrpcWebTransport("http://test", HttpClient(trailersOnly)))
          .GetSurvey(GetSurveyRequest())
      }
    assertEquals(GrpcWebTransport.UNAUTHENTICATED, headerError.status)

    // An expired sync token is reported as FAILED_PRECONDITION, so the sync engine can resync.
    val expiredToken = MockEngine {
      respond(
        ByteArray(0),
        headers =
          headersOf(
            HttpHeaders.ContentType to listOf("application/grpc-web+proto"),
            "grpc-status" to listOf("9"),
          ),
      )
    }
    val expired =
      assertFailsWith<GrpcWebException> {
        RemoteSurveyService(GrpcWebTransport("http://test", HttpClient(expiredToken)))
          .ListSurveyOverviews(ListSurveyOverviewsRequest(sync_token = "token"))
      }
    assertEquals(GrpcWebTransport.FAILED_PRECONDITION, expired.status)
  }

  @Test
  fun nonGrpcWebResponse_throwsAClearError() = runBlocking {
    // For example, another web server on the configured port answering with an HTML page.
    val htmlPage = MockEngine {
      respond("<html></html>", headers = headersOf(HttpHeaders.ContentType, "text/html"))
    }
    val error =
      assertFailsWith<GrpcWebException> {
        RemoteSurveyService(GrpcWebTransport("http://test", HttpClient(htmlPage)))
          .GetSurvey(GetSurveyRequest())
      }
    assertTrue("USER_DATA_SERVICE_URL" in error.description!!, error.description)
  }

  @Test
  @Suppress("TooGenericExceptionThrown") // Reproduces what Ktor throws.
  fun unreachableService_throwsUnavailable() = runBlocking {
    // As Ktor reports a failed fetch in the browser: a Kotlin Error, not an Exception.
    val failedFetch = MockEngine { throw Error("Fail to fetch") }

    val error =
      assertFailsWith<GrpcWebException> {
        RemoteSurveyService(GrpcWebTransport("http://test", HttpClient(failedFetch)))
          .GetSurvey(GetSurveyRequest())
      }

    assertEquals(GrpcWebTransport.UNAVAILABLE, error.status)
  }

  private val grpcWebHeaders = headersOf(HttpHeaders.ContentType, "application/grpc-web+proto")

  private fun ProtoAdapter<Any>.newBuilderDefault(): Any =
    checkNotNull(type).java.getDeclaredConstructor().newInstance()

  private fun OutgoingContent.toByteArray(): ByteArray =
    (this as OutgoingContent.ByteArrayContent).bytes()
}
