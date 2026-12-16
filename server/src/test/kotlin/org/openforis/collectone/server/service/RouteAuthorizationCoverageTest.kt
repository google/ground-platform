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

import com.linecorp.armeria.server.Server
import com.linecorp.armeria.server.grpc.GrpcService
import io.grpc.Metadata
import io.grpc.Status
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.openforis.collectone.proto.data.AcquirePlotLockRequest
import org.openforis.collectone.proto.data.GetAppliedMutationsRequest
import org.openforis.collectone.proto.data.GetAppliedMutationsResponse
import org.openforis.collectone.proto.data.GetEntityRequest
import org.openforis.collectone.proto.data.GetImpactAggregatesRequest
import org.openforis.collectone.proto.data.GetImpactAggregatesResponse
import org.openforis.collectone.proto.data.GetMediaDownloadUrlRequest
import org.openforis.collectone.proto.data.GetSubmissionRequest
import org.openforis.collectone.proto.data.ImpactEvent
import org.openforis.collectone.proto.data.ListAuditRecordsRequest
import org.openforis.collectone.proto.data.ListAuditRecordsResponse
import org.openforis.collectone.proto.data.ListEntitiesRequest
import org.openforis.collectone.proto.data.ListEntityClustersRequest
import org.openforis.collectone.proto.data.ListImpactEventsRequest
import org.openforis.collectone.proto.data.ListImpactEventsResponse
import org.openforis.collectone.proto.data.ListMutationLogsRequest
import org.openforis.collectone.proto.data.ListPlacesRequest
import org.openforis.collectone.proto.data.ListPlacesResponse
import org.openforis.collectone.proto.data.ListSubmissionsRequest
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.data.PrepareMediaUploadRequest
import org.openforis.collectone.proto.data.RecordImpactEventsRequest
import org.openforis.collectone.proto.data.ReleasePlotLockRequest
import org.openforis.collectone.proto.feedback.FeedbackCategory
import org.openforis.collectone.proto.feedback.FeedbackMutation
import org.openforis.collectone.proto.feedback.FeedbackReviewStatus
import org.openforis.collectone.proto.feedback.ListFeedbackRequest
import org.openforis.collectone.proto.feedback.PrepareFeedbackMediaUploadRequest
import org.openforis.collectone.proto.feedback.SubmitFeedbackRequest
import org.openforis.collectone.proto.feedback.UpdateFeedbackReviewRequest
import org.openforis.collectone.proto.library.GetLibraryRequest
import org.openforis.collectone.proto.library.GetResolvedLibraryRequest
import org.openforis.collectone.proto.library.ListLibrariesRequest
import org.openforis.collectone.proto.library.ListLibrariesResponse
import org.openforis.collectone.proto.library.MutateLibraryRequest
import org.openforis.collectone.proto.library.SearchConceptsRequest
import org.openforis.collectone.proto.survey.AcceptSurveyInviteRequest
import org.openforis.collectone.proto.survey.BatchGetSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.BatchGetSurveyOverviewsResponse
import org.openforis.collectone.proto.survey.GetOrganizationRequest
import org.openforis.collectone.proto.survey.GetOverlayTileUrlRequest
import org.openforis.collectone.proto.survey.GetPlotStatisticsRequest
import org.openforis.collectone.proto.survey.GetPlotTimeSeriesRequest
import org.openforis.collectone.proto.survey.GetSceneTileUrlRequest
import org.openforis.collectone.proto.survey.GetSurveyAclRequest
import org.openforis.collectone.proto.survey.GetSurveyRequest
import org.openforis.collectone.proto.survey.JoinOrganizationRequest
import org.openforis.collectone.proto.survey.ListOrganizationsRequest
import org.openforis.collectone.proto.survey.ListOrganizationsResponse
import org.openforis.collectone.proto.survey.ListSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.ListSurveyOverviewsResponse
import org.openforis.collectone.proto.survey.MutateOrganizationRequest
import org.openforis.collectone.proto.survey.MutateSurveyRequest
import org.openforis.collectone.proto.survey.Organization
import org.openforis.collectone.proto.survey.OrganizationMutation
import org.openforis.collectone.proto.survey.PlotRef
import org.openforis.collectone.proto.survey.SearchOrganizationsRequest
import org.openforis.collectone.proto.survey.SearchOrganizationsResponse
import org.openforis.collectone.proto.survey.SearchPublicSurveysRequest
import org.openforis.collectone.proto.survey.SearchPublicSurveysResponse
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyMutation
import org.openforis.collectone.proto.survey.TimeSeriesSource
import org.openforis.collectone.proto.sync.ScopeCursor
import org.openforis.collectone.proto.sync.SyncChangesRequest
import org.openforis.collectone.proto.sync.SyncChangesResponse
import org.openforis.collectone.proto.sync.SyncScope
import org.openforis.collectone.proto.userdata.ClientVersionPolicy
import org.openforis.collectone.proto.userdata.GetClientVersionPolicyRequest
import org.openforis.collectone.proto.userdata.UpdateClientVersionPolicyRequest
import org.openforis.collectone.server.app.CollectOneServer
import org.openforis.collectone.server.auth.Authenticator
import org.openforis.collectone.server.media.LocalMediaStore
import org.openforis.collectone.server.service.AuthorizationTest.Companion.KENYA
import org.openforis.collectone.server.service.AuthorizationTest.Companion.KENYA_FOREST_SERVICE
import org.openforis.collectone.server.service.AuthorizationTest.Companion.OUTSIDER
import org.openforis.collectone.server.service.AuthorizationTest.Companion.PUBLIC
import org.openforis.collectone.server.service.AuthorizationTest.Companion.entityCreationMutation
import org.openforis.collectone.server.web.unauthenticated

/**
 * Authorization table of record for every gRPC RPC and HTTP route registered on [CollectOneServer].
 *
 * Programmatically enumerates all gRPC methods and HTTP routes from the running Armeria [Server] so
 * adding any new RPC or HTTP endpoint fails loudly until it is classified and verified against both
 * unauthenticated callers and an authenticated non-member outsider.
 */
class RouteAuthorizationCoverageTest {
  private lateinit var mediaDir: Path
  private lateinit var backend: CollectOneBackend
  private lateinit var server: Server
  private val httpClient = HttpClient.newHttpClient()
  private val baseUrl
    get() = "http://127.0.0.1:${server.activeLocalPort()}"

  @BeforeTest
  fun start() {
    mediaDir = Files.createTempDirectory("route-authz-media")
    val localMediaStore = LocalMediaStore(mediaDir, serverUrl = "http://127.0.0.1")
    backend = sampleBackend(mediaStore = localMediaStore)
    runBlocking(asDevelopmentCaller) {
      backend.MutateData(
        MutateDataRequest(
          KENYA,
          listOf(entityCreationMutation("watermarked").copy(client_id = KENYA_CLIENT)),
        )
      )
      backend.MutateOrganization(
        MutateOrganizationRequest(
          organization_id = UNLISTED_ORG,
          mutations =
            listOf(
              OrganizationMutation(
                upsert =
                  Organization(
                    organization_id = UNLISTED_ORG,
                    name = "Private Unlisted Org",
                    listed = false,
                  )
              )
            ),
        )
      )
    }
    val strictAuthenticator = Authenticator { headers ->
      val auth = headers.get(AUTH_HEADER_KEY)?.trim().orEmpty()
      when (auth) {
        "Bearer $OUTSIDER_TOKEN" -> OUTSIDER
        else -> throw unauthenticated("Sign in required")
      }
    }
    server =
      CollectOneServer.create(
        backend = backend,
        port = 0,
        authenticator = strictAuthenticator,
        localMediaStore = localMediaStore,
      )
    server.start().join()
  }

  @AfterTest
  fun stop() {
    server.stop().join()
    mediaDir.toFile().deleteRecursively()
  }

  @Test
  fun everyRegisteredRpcMethodIsClassifiedAndHasNoStaleEntries() {
    val discovered = discoveredRpcMethods()
    assertTrue(discovered.isNotEmpty(), "Expected registered gRPC methods on CollectOneServer")

    val overlap = SCOPED_DENY_OUTSIDER_RPCS.keys intersect AUTHENTICATED_USER_RPCS.keys
    assertEquals(emptySet(), overlap, "RPCs must belong to exactly one authorization bucket")

    val accounted = SCOPED_DENY_OUTSIDER_RPCS.keys + AUTHENTICATED_USER_RPCS.keys
    val unclassified = (discovered - accounted).sorted()
    val stale = (accounted - discovered).sorted()
    assertEquals(
      emptyList(),
      unclassified,
      "New gRPC methods must be classified and tested in RouteAuthorizationCoverageTest:\n" +
        unclassified.joinToString("\n"),
    )
    assertEquals(
      emptyList(),
      stale,
      "Remove deleted gRPC methods from RouteAuthorizationCoverageTest:\n" +
        stale.joinToString("\n"),
    )
  }

  @Test
  fun everyRegisteredHttpRouteIsClassifiedAndDebugRoutesAreDisabledByDefault() {
    val discovered = discoveredHttpRoutes()
    assertTrue(discovered.isNotEmpty(), "Expected registered HTTP routes on CollectOneServer")
    assertTrue(
      discovered.none { it.contains("/debug") },
      "Debug routes must not be registered by default: $discovered",
    )

    val allBuckets = listOf(PUBLIC_HTTP_ROUTES, AUTHENTICATED_USER_HTTP_ROUTES, SCOPED_HTTP_ROUTES)
    val accounted = allBuckets.flatten().toSet()
    assertEquals(
      allBuckets.sumOf { it.size },
      accounted.size,
      "HTTP routes must belong to exactly one authorization bucket",
    )

    val unclassified = (discovered - accounted).sorted()
    val stale = (accounted - discovered).sorted()
    assertEquals(
      emptyList(),
      unclassified,
      "New HTTP routes must be classified and tested in RouteAuthorizationCoverageTest:\n" +
        unclassified.joinToString("\n"),
    )
    assertEquals(
      emptyList(),
      stale,
      "Remove deleted HTTP routes from RouteAuthorizationCoverageTest:\n" +
        stale.joinToString("\n"),
    )
  }

  @Test
  fun everyRegisteredRpcMethodDeniesUnauthenticatedCallers() {
    val allPayloads = SCOPED_DENY_OUTSIDER_RPCS + AUTHENTICATED_USER_RPCS
    for (method in discoveredRpcMethods().sorted()) {
      val payload = checkNotNull(allPayloads[method]) { "Missing payload for $method" }
      val response = grpcWeb("/$method", payload.encodeRequest())
      assertEquals(
        Status.Code.UNAUTHENTICATED.value(),
        response.status,
        "Unauthenticated caller must be denied with UNAUTHENTICATED on $method",
      )
    }
  }

  @Test
  fun everyScopedRpcMethodDeniesAuthenticatedOutsider() {
    val headers = mapOf("authorization" to "Bearer $OUTSIDER_TOKEN")
    for ((method, probe) in SCOPED_DENY_OUTSIDER_RPCS.entries.sortedBy { it.key }) {
      val response = grpcWeb("/$method", probe.encodeRequest(), headers)
      probe.verifyOutsiderDenied(method, response)
    }
  }

  @Test
  fun everyAuthenticatedUserRpcMethodProtectsPrivateDataFromOutsider() {
    val headers = mapOf("authorization" to "Bearer $OUTSIDER_TOKEN")
    for ((method, probe) in AUTHENTICATED_USER_RPCS.entries.sortedBy { it.key }) {
      val response = grpcWeb("/$method", probe.encodeRequest(), headers)
      assertEquals(
        Status.Code.OK.value(),
        response.status,
        "Authenticated user RPC $method should succeed for signed-in user",
      )
      probe.verifyOutsiderResponse(method, response)
    }
  }

  @Test
  fun everyHttpRouteEnforcesDocumentedAuthorizationPolicy() {
    // Public health probes.
    assertEquals(200, sendHttp("GET", "/health").statusCode())
    assertEquals(200, sendHttp("GET", "/healthz").statusCode())

    // Public pre-auth client crash reporter (rate-limited, secret-redacted).
    val errorReport =
      sendHttp(
        method = "POST",
        path = "/client-errors",
        body = """{"client":"web","message":"test"}""",
        headers = mapOf("content-type" to "application/json"),
      )
    assertEquals(202, errorReport.statusCode())

    // Public PKCE balloon auth claim (never returns credentials without matching verifier).
    val claim =
      sendHttp(
        method = "POST",
        path = "/balloon/auth/claim",
        body = """{"sessionId":"unknown-session","codeVerifier":"wrong-verifier"}""",
        headers = mapOf("content-type" to "application/json"),
      )
    assertTrue(
      claim.statusCode() in setOf(202, 403),
      "Expected 202 pending or 403 invalid_verifier on /balloon/auth/claim, got ${claim.statusCode()}",
    )

    // Authenticated-user HTTP route: /balloon/auth/complete must reject unauthenticated callers.
    val unauthComplete =
      sendHttp(
        method = "POST",
        path = "/balloon/auth/complete",
        body = """{"sessionId":"s1","codeChallenge":"c1"}""",
        headers = mapOf("content-type" to "application/json"),
      )
    assertEquals(
      401,
      unauthComplete.statusCode(),
      "Unauthenticated caller must receive 401 on /balloon/auth/complete",
    )

    verifySurveyLinkRoutes()

    // Signed-URL media object route: unsigned GET and PUT must be denied with 403.
    assertEquals(403, sendHttp("GET", "/media/objects/private/photo.jpg").statusCode())
    assertEquals(
      403,
      sendHttp("PUT", "/media/objects/private/photo.jpg", body = "bytes").statusCode(),
    )
  }

  /**
   * The survey-scoped link routes: a request without credentials, and an authenticated outsider,
   * read only surveys readable without signing in, and get the answer for an unknown survey
   * otherwise; only a signed-in caller who may collect data keeps a draft.
   */
  private fun verifySurveyLinkRoutes() {
    val outsider = mapOf("authorization" to "Bearer $OUTSIDER_TOKEN")
    val json = mapOf("content-type" to "application/json")
    val draft = """{"formId":"form-1","recordBase64":"ZHJhZnQ"}"""

    for (headers in listOf(emptyMap(), outsider)) {
      val who = if (headers.isEmpty()) "A request without credentials" else "An outsider"
      for (query in listOf("", "?mode=networklink")) {
        val kml = sendHttp("GET", "/kml/surveys/$KENYA.kml$query", headers = headers)
        val unknownKml =
          sendHttp("GET", "/kml/surveys/$UNKNOWN_SURVEY.kml$query", headers = headers)
        assertEquals(404, kml.statusCode(), "$who must not read a restricted survey's KML")
        assertEquals(unknownKml.body().replace(UNKNOWN_SURVEY, KENYA), kml.body())
        assertEquals(
          200,
          sendHttp("GET", "/kml/surveys/$PUBLIC.kml$query", headers = headers).statusCode(),
        )
      }

      val state = sendHttp("GET", "/balloon/state/$KENYA/$KENYA_ENTITY", headers = headers)
      val unknownState =
        sendHttp("GET", "/balloon/state/$UNKNOWN_SURVEY/$KENYA_ENTITY", headers = headers)
      assertEquals(404, state.statusCode(), "$who must not read a restricted survey's entities")
      assertEquals(unknownState.body().replace(UNKNOWN_SURVEY, KENYA), state.body())
      assertEquals(
        200,
        sendHttp("GET", "/balloon/state/$PUBLIC/entity-1", headers = headers).statusCode(),
      )
    }

    for (surveyId in listOf(KENYA, PUBLIC)) {
      val path = "/balloon/state/$surveyId/$KENYA_ENTITY"
      assertEquals(
        401,
        sendHttp("POST", path, body = draft, headers = json).statusCode(),
        "A draft must not be saved without a caller",
      )
      assertEquals(401, sendHttp("DELETE", path).statusCode())
    }
    val kenyaDraft = "/balloon/state/$KENYA/$KENYA_ENTITY"
    assertEquals(
      403,
      sendHttp("POST", kenyaDraft, body = draft, headers = json + outsider).statusCode(),
      "An outsider must not keep drafts in a restricted survey",
    )
    assertEquals(403, sendHttp("DELETE", kenyaDraft, headers = outsider).statusCode())
  }

  private fun discoveredRpcMethods(): Set<String> =
    server
      .config()
      .serviceConfigs()
      .mapNotNull { it.service().`as`(GrpcService::class.java) }
      .distinct()
      .flatMap { it.services() }
      .flatMap { it.methods }
      .map { it.methodDescriptor.fullMethodName }
      .toSet()

  private fun discoveredHttpRoutes(): Set<String> =
    server
      .config()
      .serviceConfigs()
      .filter { it.service().`as`(GrpcService::class.java) == null }
      .map { it.route().patternString() }
      .toSet()

  private fun sendHttp(
    method: String,
    path: String,
    body: String? = null,
    headers: Map<String, String> = emptyMap(),
  ): HttpResponse<String> {
    val publisher =
      if (body == null) HttpRequest.BodyPublishers.noBody()
      else HttpRequest.BodyPublishers.ofString(body)
    val builder = HttpRequest.newBuilder(URI(baseUrl + path)).method(method, publisher)
    headers.forEach { (k, v) -> builder.header(k, v) }
    return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString())
  }

  private fun grpcWeb(
    path: String,
    request: ByteArray,
    headers: Map<String, String> = emptyMap(),
  ): GrpcWebResult {
    val framed =
      ByteBuffer.allocate(5 + request.size).put(0).putInt(request.size).put(request).array()
    val response =
      httpClient.send(
        HttpRequest.newBuilder(URI(baseUrl + path))
          .header("content-type", "application/grpc-web+proto")
          .header("x-grpc-web", "1")
          .apply { headers.forEach { (name, value) -> header(name, value) } }
          .POST(HttpRequest.BodyPublishers.ofByteArray(framed))
          .build(),
        HttpResponse.BodyHandlers.ofByteArray(),
      )
    assertEquals(200, response.statusCode(), "Expected HTTP 200 for gRPC-Web call to $path")
    response.headers().firstValue("grpc-status").orElse(null)?.let { status ->
      return GrpcWebResult(emptyList(), status.toInt())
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
    return GrpcWebResult(messages, status)
  }

  private companion object {
    const val OUTSIDER_TOKEN = "outsider-token"
    const val UNLISTED_ORG = "00000019-9999-5000-8000-000000000001"
    val AUTH_HEADER_KEY: Metadata.Key<String> =
      Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER)

    /**
     * HTTP routes intentionally accessible without a Bearer token.
     *
     * Every entry requires a documented security rationale:
     * - `/health`, `/healthz`: Load-balancer liveness/readiness probes.
     * - `/client-errors`: Pre-auth web crash reporting (IP rate-limited and secret-redacted).
     * - `/balloon/auth/claim`: Single-use PKCE auth relay poll from the Google Earth KML balloon
     *   iframe (protected by SHA-256 PKCE `codeVerifier`).
     */
    val PUBLIC_HTTP_ROUTES: Set<String> =
      setOf("/health", "/healthz", "/client-errors", "/balloon/auth/claim")

    /**
     * HTTP routes requiring caller authentication (operate on the caller's own session rather than
     * a specific survey or organization).
     */
    val AUTHENTICATED_USER_HTTP_ROUTES: Set<String> = setOf("/balloon/auth/complete")

    /**
     * HTTP routes scoped to a signed URL or specific resource that must deny outsiders:
     * - the media object route: objects at the signed URLs the media store hands out.
     * - `/kml/surveys/:surveyId`: a survey's KML for Google Earth, which fetches it without
     *   credentials: served without them only for surveys readable without signing in, and
     *   otherwise to a caller who can view the survey.
     * - `/balloon/state/:surveyId/:entityId`: live entity status under the same rule, and form
     *   drafts only for a signed-in caller who may collect data in the survey.
     */
    val SCOPED_HTTP_ROUTES: Set<String> =
      setOf("/media/objects/*", "/kml/surveys/:surveyId", "/balloon/state/:surveyId/:entityId")

    /** An entity of [KENYA], which is a restricted survey. */
    const val KENYA_ENTITY = "00000009-1699-51bb-b7a3-f90a60bedd4d"

    /** No survey has this ID. */
    const val UNKNOWN_SURVEY = "00000099-0000-4000-8000-000000000099"

    /**
     * gRPC methods scoped to a survey, organization, library, entity, submission, or admin policy
     * that must deny an authenticated non-member outsider.
     */
    val SCOPED_DENY_OUTSIDER_RPCS: Map<String, ScopedRpcProbe> = buildScopedRpcProbes()

    /**
     * gRPC methods that intentionally operate on the caller's own memberships/catalog/client state
     * (still requiring authentication and filtering out private resources the caller cannot see).
     */
    val AUTHENTICATED_USER_RPCS: Map<String, AuthenticatedUserRpcProbe> =
      buildAuthenticatedUserRpcProbes()
  }
}

private data class GrpcWebResult(val messages: List<ByteArray>, val status: Int?)

private interface RpcPayload {
  fun encodeRequest(): ByteArray
}

private class ScopedRpcProbe(
  private val encoder: () -> ByteArray,
  val verifyOutsiderDenied: (method: String, result: GrpcWebResult) -> Unit =
    ::assertPermissionDenied,
) : RpcPayload {
  override fun encodeRequest(): ByteArray = encoder()
}

private class AuthenticatedUserRpcProbe(
  private val encoder: () -> ByteArray,
  val verifyOutsiderResponse: (method: String, result: GrpcWebResult) -> Unit,
) : RpcPayload {
  override fun encodeRequest(): ByteArray = encoder()
}

private fun assertPermissionDenied(method: String, result: GrpcWebResult) {
  assertTrue(
    result.status in setOf(Status.Code.PERMISSION_DENIED.value(), Status.Code.NOT_FOUND.value()),
    "Outsider must be denied (PERMISSION_DENIED or NOT_FOUND) on $method, got ${result.status}",
  )
}

private fun buildScopedRpcProbes(): Map<String, ScopedRpcProbe> =
  surveyAndOrgScopedProbes() +
    libraryScopedProbes() +
    dataScopedProbes() +
    geoSyncAndVersionScopedProbes()

private fun surveyAndOrgScopedProbes(): Map<String, ScopedRpcProbe> =
  mapOf(
    "openforis.collectone.v1.survey.SurveyService/GetSurvey" to
      ScopedRpcProbe({ GetSurveyRequest.ADAPTER.encode(GetSurveyRequest(survey_id = KENYA)) }),
    "openforis.collectone.v1.survey.SurveyService/GetSurveyAcl" to
      ScopedRpcProbe({
        GetSurveyAclRequest.ADAPTER.encode(GetSurveyAclRequest(survey_id = KENYA))
      }),
    "openforis.collectone.v1.survey.SurveyService/MutateSurvey" to
      ScopedRpcProbe({
        MutateSurveyRequest.ADAPTER.encode(
          MutateSurveyRequest(
            survey_id = KENYA,
            mutations = listOf(SurveyMutation(upsert = SurveyDef(title = "Hijacked"))),
          )
        )
      }),
    "openforis.collectone.v1.survey.SurveyService/AcceptSurveyInvite" to
      ScopedRpcProbe({
        AcceptSurveyInviteRequest.ADAPTER.encode(
          AcceptSurveyInviteRequest(survey_id = KENYA, invite_token = "invalid-token")
        )
      }),
    "openforis.collectone.v1.survey.SurveyService/BatchGetSurveyOverviews" to
      ScopedRpcProbe(
        encoder = {
          BatchGetSurveyOverviewsRequest.ADAPTER.encode(
            BatchGetSurveyOverviewsRequest(survey_ids = listOf(KENYA))
          )
        },
        verifyOutsiderDenied = { method, result ->
          assertEquals(Status.Code.OK.value(), result.status, method)
          val decoded = BatchGetSurveyOverviewsResponse.ADAPTER.decode(result.messages.single())
          val item = decoded.results.single()
          assertEquals(Status.Code.PERMISSION_DENIED.value(), item.error_code, method)
          assertNull(item.overview, "$method must not return overview for denied survey")
        },
      ),
    "openforis.collectone.v1.survey.OrganizationService/GetOrganization" to
      ScopedRpcProbe({
        GetOrganizationRequest.ADAPTER.encode(
          GetOrganizationRequest(organization_id = "00000019-9999-5000-8000-000000000001")
        )
      }),
    "openforis.collectone.v1.survey.OrganizationService/MutateOrganization" to
      ScopedRpcProbe({
        MutateOrganizationRequest.ADAPTER.encode(
          MutateOrganizationRequest(
            organization_id = KENYA_FOREST_SERVICE,
            mutations = listOf(OrganizationMutation(upsert = Organization(name = "Hijacked"))),
          )
        )
      }),
    "openforis.collectone.v1.survey.OrganizationService/JoinOrganization" to
      ScopedRpcProbe({
        JoinOrganizationRequest.ADAPTER.encode(
          JoinOrganizationRequest(
            organization_id = KENYA_FOREST_SERVICE,
            user_id = OUTSIDER.userId,
            email = OUTSIDER.email,
            invite_token = "invalid-invite-token",
          )
        )
      }),
  )

private fun libraryScopedProbes(): Map<String, ScopedRpcProbe> =
  mapOf(
    "openforis.collectone.v1.library.LibraryService/GetLibrary" to
      ScopedRpcProbe({
        GetLibraryRequest.ADAPTER.encode(GetLibraryRequest(organization_id = KENYA_FOREST_SERVICE))
      }),
    "openforis.collectone.v1.library.LibraryService/GetResolvedLibrary" to
      ScopedRpcProbe({
        GetResolvedLibraryRequest.ADAPTER.encode(
          GetResolvedLibraryRequest(organization_id = KENYA_FOREST_SERVICE)
        )
      }),
    "openforis.collectone.v1.library.LibraryService/SearchConcepts" to
      ScopedRpcProbe({
        SearchConceptsRequest.ADAPTER.encode(
          SearchConceptsRequest(organization_id = KENYA_FOREST_SERVICE, query = "tree")
        )
      }),
    "openforis.collectone.v1.library.LibraryService/MutateLibrary" to
      ScopedRpcProbe({
        MutateLibraryRequest.ADAPTER.encode(
          MutateLibraryRequest(organization_id = KENYA_FOREST_SERVICE)
        )
      }),
  )

private fun dataScopedProbes(): Map<String, ScopedRpcProbe> =
  mapOf(
    "openforis.collectone.v1.data.DataService/GetEntity" to
      ScopedRpcProbe({
        GetEntityRequest.ADAPTER.encode(
          GetEntityRequest(survey_id = KENYA, entity_id = "any-entity")
        )
      }),
    "openforis.collectone.v1.data.DataService/ListEntities" to
      ScopedRpcProbe({
        ListEntitiesRequest.ADAPTER.encode(ListEntitiesRequest(survey_id = KENYA))
      }),
    "openforis.collectone.v1.data.DataService/ListEntityClusters" to
      ScopedRpcProbe({
        ListEntityClustersRequest.ADAPTER.encode(ListEntityClustersRequest(survey_id = KENYA))
      }),
    "openforis.collectone.v1.data.DataService/GetSubmission" to
      ScopedRpcProbe({
        GetSubmissionRequest.ADAPTER.encode(
          GetSubmissionRequest(survey_id = KENYA, submission_id = "any-sub")
        )
      }),
    "openforis.collectone.v1.data.DataService/ListSubmissions" to
      ScopedRpcProbe({
        ListSubmissionsRequest.ADAPTER.encode(ListSubmissionsRequest(survey_id = KENYA))
      }),
    "openforis.collectone.v1.data.DataService/MutateData" to
      ScopedRpcProbe({
        MutateDataRequest.ADAPTER.encode(
          MutateDataRequest(survey_id = KENYA, mutations = listOf(entityCreationMutation("e-out")))
        )
      }),
    "openforis.collectone.v1.data.DataService/AcquirePlotLock" to
      ScopedRpcProbe({
        AcquirePlotLockRequest.ADAPTER.encode(
          AcquirePlotLockRequest(survey_id = KENYA, entity_id = "any-entity")
        )
      }),
    "openforis.collectone.v1.data.DataService/ReleasePlotLock" to
      ScopedRpcProbe({
        ReleasePlotLockRequest.ADAPTER.encode(
          ReleasePlotLockRequest(survey_id = KENYA, entity_id = "any-entity")
        )
      }),
    "openforis.collectone.v1.data.DataService/PrepareMediaUpload" to
      ScopedRpcProbe({
        PrepareMediaUploadRequest.ADAPTER.encode(
          PrepareMediaUploadRequest(
            survey_id = KENYA,
            submission_id = testId("media-probe"),
            sha256_hash = "0".repeat(64),
            mime_type = "image/jpeg",
            byte_size = 10L,
          )
        )
      }),
    "openforis.collectone.v1.data.DataService/GetMediaDownloadUrl" to
      ScopedRpcProbe({
        GetMediaDownloadUrlRequest.ADAPTER.encode(
          GetMediaDownloadUrlRequest(
            survey_id = KENYA,
            media_uri =
              "local-media://surveys/$KENYA/submissions/${testId("media-probe")}/${"0".repeat(64)}",
          )
        )
      }),
    "openforis.collectone.v1.data.DataService/RecordImpactEvents" to
      ScopedRpcProbe({
        RecordImpactEventsRequest.ADAPTER.encode(
          RecordImpactEventsRequest(
            events = listOf(ImpactEvent(event_id = "ev-out", survey_id = KENYA))
          )
        )
      }),
    "openforis.collectone.v1.data.DataService/ListMutationLogs" to
      ScopedRpcProbe({
        ListMutationLogsRequest.ADAPTER.encode(ListMutationLogsRequest(survey_id = KENYA))
      }),
  )

private fun geoSyncAndVersionScopedProbes(): Map<String, ScopedRpcProbe> =
  mapOf(
    "openforis.collectone.v1.survey.GeoDataService/GetOverlayTileUrl" to
      ScopedRpcProbe({
        GetOverlayTileUrlRequest.ADAPTER.encode(
          GetOverlayTileUrlRequest(survey_id = KENYA, imagery_source_id = "any-source")
        )
      }),
    "openforis.collectone.v1.survey.GeoDataService/GetPlotStatistics" to
      ScopedRpcProbe({
        GetPlotStatisticsRequest.ADAPTER.encode(
          GetPlotStatisticsRequest(survey_id = KENYA, plot = PlotRef(entity_id = "any-entity"))
        )
      }),
    "openforis.collectone.v1.survey.GeoDataService/GetPlotTimeSeries" to
      ScopedRpcProbe({
        GetPlotTimeSeriesRequest.ADAPTER.encode(
          GetPlotTimeSeriesRequest(
            survey_id = KENYA,
            plot = PlotRef(entity_id = "any-entity"),
            source = TimeSeriesSource.TIME_SERIES_SOURCE_SENTINEL_2,
          )
        )
      }),
    "openforis.collectone.v1.survey.GeoDataService/GetSceneTileUrl" to
      ScopedRpcProbe({
        GetSceneTileUrlRequest.ADAPTER.encode(
          GetSceneTileUrlRequest(
            survey_id = KENYA,
            scene_id = "LANDSAT/LC08/C02/T1_TOA/LC08_168060_20230814",
          )
        )
      }),
    "openforis.collectone.v1.sync.SyncService/SyncChanges" to
      ScopedRpcProbe(
        encoder = {
          SyncChangesRequest.ADAPTER.encode(
            SyncChangesRequest(
              cursors = listOf(ScopeCursor(scope = SyncScope(survey_entities = KENYA)))
            )
          )
        },
        verifyOutsiderDenied = { method, result ->
          assertEquals(Status.Code.OK.value(), result.status, method)
          val decoded = SyncChangesResponse.ADAPTER.decode(result.messages.single())
          assertEquals(
            Status.Code.PERMISSION_DENIED.value(),
            decoded.scopes.single().error_code,
            method,
          )
        },
      ),
    "openforis.collectone.v1.userdata.ClientVersionService/UpdateClientVersionPolicy" to
      ScopedRpcProbe({
        UpdateClientVersionPolicyRequest.ADAPTER.encode(
          UpdateClientVersionPolicyRequest(policy = ClientVersionPolicy())
        )
      }),
    "openforis.collectone.v1.feedback.FeedbackService/ListFeedback" to
      ScopedRpcProbe({ ListFeedbackRequest.ADAPTER.encode(ListFeedbackRequest()) }),
    "openforis.collectone.v1.feedback.FeedbackService/UpdateFeedbackReview" to
      ScopedRpcProbe({
        UpdateFeedbackReviewRequest.ADAPTER.encode(
          UpdateFeedbackReviewRequest(
            feedback_id = "00000000-0000-0000-0000-000000000001",
            review_status = FeedbackReviewStatus.FEEDBACK_REVIEW_STATUS_ACCEPTED,
          )
        )
      }),
  )

/** A client with an applied mutation in the data scope of the restricted survey. */
private const val KENYA_CLIENT = "kenya-client"

private fun buildAuthenticatedUserRpcProbes(): Map<String, AuthenticatedUserRpcProbe> =
  catalogAuthenticatedUserProbes() + reportingAndClientAuthenticatedUserProbes()

private fun catalogAuthenticatedUserProbes(): Map<String, AuthenticatedUserRpcProbe> =
  mapOf(
    "openforis.collectone.v1.survey.SurveyService/ListSurveyOverviews" to
      AuthenticatedUserRpcProbe(
        encoder = { ListSurveyOverviewsRequest.ADAPTER.encode(ListSurveyOverviewsRequest()) },
        verifyOutsiderResponse = { method, result ->
          val decoded = ListSurveyOverviewsResponse.ADAPTER.decode(result.messages.single())
          assertTrue(decoded.overviews.isEmpty(), "$method leaked private surveys to outsider")
        },
      ),
    "openforis.collectone.v1.survey.SurveyService/SearchPublicSurveys" to
      AuthenticatedUserRpcProbe(
        encoder = { SearchPublicSurveysRequest.ADAPTER.encode(SearchPublicSurveysRequest()) },
        verifyOutsiderResponse = { method, result ->
          val decoded = SearchPublicSurveysResponse.ADAPTER.decode(result.messages.single())
          assertFalse(
            decoded.overviews.any { it.survey_id == KENYA },
            "$method leaked restricted survey to outsider",
          )
        },
      ),
    "openforis.collectone.v1.survey.OrganizationService/ListOrganizations" to
      AuthenticatedUserRpcProbe(
        encoder = { ListOrganizationsRequest.ADAPTER.encode(ListOrganizationsRequest()) },
        verifyOutsiderResponse = { method, result ->
          val decoded = ListOrganizationsResponse.ADAPTER.decode(result.messages.single())
          assertTrue(
            decoded.organizations.isEmpty(),
            "$method leaked organizations to outsider",
          )
        },
      ),
    "openforis.collectone.v1.survey.OrganizationService/SearchOrganizations" to
      AuthenticatedUserRpcProbe(
        encoder = { SearchOrganizationsRequest.ADAPTER.encode(SearchOrganizationsRequest()) },
        verifyOutsiderResponse = { method, result ->
          val decoded = SearchOrganizationsResponse.ADAPTER.decode(result.messages.single())
          assertTrue(
            decoded.organizations.none {
              it.organization_id == "00000019-9999-5000-8000-000000000001"
            },
            "$method leaked unlisted organization to outsider",
          )
          assertTrue(
            decoded.organizations.all { it.members.isEmpty() },
            "$method leaked organization members to outsider",
          )
        },
      ),
    "openforis.collectone.v1.library.LibraryService/ListLibraries" to
      AuthenticatedUserRpcProbe(
        encoder = { ListLibrariesRequest.ADAPTER.encode(ListLibrariesRequest()) },
        verifyOutsiderResponse = { method, result ->
          val decoded = ListLibrariesResponse.ADAPTER.decode(result.messages.single())
          assertTrue(
            decoded.libraries.none { it.organization_id == KENYA_FOREST_SERVICE },
            "$method leaked private organization library to outsider",
          )
        },
      ),
  )

private fun reportingAndClientAuthenticatedUserProbes(): Map<String, AuthenticatedUserRpcProbe> =
  mapOf(
    "openforis.collectone.v1.data.DataService/ListImpactEvents" to
      AuthenticatedUserRpcProbe(
        encoder = {
          ListImpactEventsRequest.ADAPTER.encode(ListImpactEventsRequest(survey_id = KENYA))
        },
        verifyOutsiderResponse = { method, result ->
          val decoded = ListImpactEventsResponse.ADAPTER.decode(result.messages.single())
          assertTrue(decoded.events.isEmpty(), "$method leaked impact events to outsider")
        },
      ),
    "openforis.collectone.v1.data.DataService/GetImpactAggregates" to
      AuthenticatedUserRpcProbe(
        encoder = {
          GetImpactAggregatesRequest.ADAPTER.encode(GetImpactAggregatesRequest(survey_id = KENYA))
        },
        verifyOutsiderResponse = { method, result ->
          val decoded = GetImpactAggregatesResponse.ADAPTER.decode(result.messages.single())
          assertEquals(
            0L,
            decoded.aggregates.single().feature_count,
            "$method leaked survey feature count to outsider",
          )
        },
      ),
    "openforis.collectone.v1.data.DataService/ListAuditRecords" to
      AuthenticatedUserRpcProbe(
        encoder = {
          ListAuditRecordsRequest.ADAPTER.encode(ListAuditRecordsRequest(survey_id = KENYA))
        },
        verifyOutsiderResponse = { method, result ->
          val decoded = ListAuditRecordsResponse.ADAPTER.decode(result.messages.single())
          assertTrue(decoded.audit_records.isEmpty(), "$method leaked audit records to outsider")
        },
      ),
    // Static reference places with no user or survey data: the same for every signed-in caller.
    "openforis.collectone.v1.data.DataService/ListPlaces" to
      AuthenticatedUserRpcProbe(
        encoder = { ListPlacesRequest.ADAPTER.encode(ListPlacesRequest()) },
        verifyOutsiderResponse = { method, result ->
          val decoded = ListPlacesResponse.ADAPTER.decode(result.messages.single())
          assertTrue(decoded.places.isNotEmpty(), "$method returned no places to outsider")
        },
      ),
    "openforis.collectone.v1.data.DataService/GetAppliedMutations" to
      AuthenticatedUserRpcProbe(
        encoder = {
          GetAppliedMutationsRequest.ADAPTER.encode(
            GetAppliedMutationsRequest(client_id = KENYA_CLIENT)
          )
        },
        // Watermarks are reported only in scopes the caller may send mutations in.
        verifyOutsiderResponse = { method, result ->
          val decoded = GetAppliedMutationsResponse.ADAPTER.decode(result.messages.single())
          assertTrue(decoded.watermarks.isEmpty(), "$method leaked watermarks to outsider")
        },
      ),
    "openforis.collectone.v1.userdata.ClientVersionService/GetClientVersionPolicy" to
      AuthenticatedUserRpcProbe(
        encoder = {
          GetClientVersionPolicyRequest.ADAPTER.encode(GetClientVersionPolicyRequest())
        },
        verifyOutsiderResponse = { _, _ -> },
      ),
  ) + feedbackAuthenticatedUserProbes()

private fun feedbackAuthenticatedUserProbes(): Map<String, AuthenticatedUserRpcProbe> =
  mapOf(
    "openforis.collectone.v1.feedback.FeedbackService/SubmitFeedback" to
      AuthenticatedUserRpcProbe(
        encoder = {
          SubmitFeedbackRequest.ADAPTER.encode(
            SubmitFeedbackRequest(
              mutations =
                listOf(
                  FeedbackMutation(
                    feedback_id = "00000000-0000-0000-0000-000000000101",
                    category = FeedbackCategory.FEEDBACK_CATEGORY_BUG,
                    description = "Button does not respond",
                    ui_element_id = "mobile.map.layers_button",
                  )
                )
            )
          )
        },
        verifyOutsiderResponse = { _, _ -> },
      ),
    "openforis.collectone.v1.feedback.FeedbackService/PrepareFeedbackMediaUpload" to
      AuthenticatedUserRpcProbe(
        encoder = {
          PrepareFeedbackMediaUploadRequest.ADAPTER.encode(
            PrepareFeedbackMediaUploadRequest(
              feedback_id = "00000000-0000-0000-0000-000000000101",
              sha256_hash = "a".repeat(64),
              mime_type = "image/jpeg",
              byte_size = 1024L,
            )
          )
        },
        verifyOutsiderResponse = { _, _ -> },
      ),
  )
