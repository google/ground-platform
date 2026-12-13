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

import com.linecorp.armeria.common.HttpMethod
import com.linecorp.armeria.common.grpc.GrpcSerializationFormats
import com.linecorp.armeria.server.Server
import com.linecorp.armeria.server.ServerBuilder
import com.linecorp.armeria.server.ServerListener
import com.linecorp.armeria.server.cors.CorsService
import com.linecorp.armeria.server.grpc.GrpcService
import com.linecorp.armeria.server.healthcheck.HealthCheckService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.openforis.collectone.core.version.ClientVersionHeaders
import org.openforis.collectone.proto.data.DataServiceServer
import org.openforis.collectone.proto.feedback.FeedbackServiceServer
import org.openforis.collectone.proto.library.LibraryServiceServer
import org.openforis.collectone.proto.survey.GeoDataServiceServer
import org.openforis.collectone.proto.survey.OrganizationServiceServer
import org.openforis.collectone.proto.survey.SurveyServiceServer
import org.openforis.collectone.proto.sync.SyncServiceServer
import org.openforis.collectone.proto.userdata.ClientVersionServiceServer
import org.openforis.collectone.server.auth.Authenticator
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.auth.interceptor
import org.openforis.collectone.server.debug.DebugAccess
import org.openforis.collectone.server.debug.DebugWebService
import org.openforis.collectone.server.debug.MessagesDebugWebService
import org.openforis.collectone.server.debug.RpcCallRecorder
import org.openforis.collectone.server.debug.SpannerDebug
import org.openforis.collectone.server.debug.SpannerDebugWebService
import org.openforis.collectone.server.media.LocalMediaStore
import org.openforis.collectone.server.messaging.MessageLogRecorder
import org.openforis.collectone.server.service.CollectOneBackend
import org.openforis.collectone.server.web.BalloonAuthStore
import org.openforis.collectone.server.web.BalloonAuthWebService
import org.openforis.collectone.server.web.BalloonDraftStore
import org.openforis.collectone.server.web.BalloonStateWebService
import org.openforis.collectone.server.web.ClientErrorWebService
import org.openforis.collectone.server.web.KmlExportWebService
import org.openforis.collectone.server.web.KmlUrlPolicy
import org.openforis.collectone.server.web.RefusedRequestLog

/** How many RPC handlers run at once in one instance by default (`RPC_PARALLELISM`). */
const val DEFAULT_RPC_PARALLELISM = 8

/** The most RPC handlers `RPC_PARALLELISM` may let run at once in one instance. */
const val MAX_RPC_PARALLELISM = 64

/** How long an upload to or download from a local media store may take. */
private const val LOCAL_MEDIA_REQUEST_TIMEOUT_MILLIS = 10 * 60 * 1000L

/**
 * Builds the HTTP server for Collect One.
 *
 * One port serves native gRPC (HTTP/2, including cleartext h2c as used by Cloud Run) and gRPC-Web
 * (HTTP/1.1 or HTTP/2, for browsers), plus health checks at `GET /healthz` and `GET /health` (Cloud
 * Run's front end answers some paths ending in `z` itself, so checks from outside use `/health`).
 * CORS is open so the Web Console can call the service from another origin.
 *
 * Every RPC is authenticated by `authenticator`, which has no default: whoever builds the server
 * chooses how callers are identified.
 *
 * With [debugUiEnabled] (the debug UIs show every RPC, email, and database row, so only callers
 * `debugAdministrator` accepts reach them, after signing in at `/debug/login`: see [DebugAccess]),
 * it also serves the RPC debug web UI at `GET /` and `GET /debug` ([DebugWebService]), the Message
 * Inspector UI at `GET /debug/messages` ([MessagesDebugWebService]), and the Spanner debug web UI
 * at `GET /debug/spanner` ([SpannerDebugWebService]), and records RPCs in [rpcRecorder]. Without
 * it, those paths aren't served and RPCs aren't recorded.
 *
 * With [dataResetEnabled] (development only, independent of [debugUiEnabled]), `POST /debug/reset`
 * also restores the store's initial data, as tests that change data need between runs.
 *
 * With a [LocalMediaStore] (servers without cloud storage), it also serves the store's objects
 * under `/media/objects/`, at the signed URLs the store hands out.
 *
 * Each RPC the server refuses is logged once to `refusedRequests` ([RefusedRequestLog]).
 *
 * Up to `rpcParallelism` RPC handlers run at once in this instance (`RPC_PARALLELISM`). Stopping
 * the server cancels the handlers that are still running.
 */
object CollectOneServer {
  fun create(
    backend: CollectOneBackend,
    port: Int,
    authenticator: Authenticator,
    debugUiEnabled: Boolean = false,
    rpcRecorder: RpcCallRecorder = RpcCallRecorder(),
    messageLogRecorder: MessageLogRecorder = MessageLogRecorder(),
    spannerDebug: SpannerDebug? = null,
    dataResetEnabled: Boolean = false,
    rpcParallelism: Int = DEFAULT_RPC_PARALLELISM,
    kmlUrls: KmlUrlPolicy = KmlUrlPolicy(),
    localMediaStore: LocalMediaStore? = null,
    debugAdministrator: suspend (Caller) -> Boolean = { it.isDefault },
    firebaseWebConfig: String = "",
    refusedRequests: RefusedRequestLog = RefusedRequestLog(),
  ): Server {
    require(rpcParallelism in 1..MAX_RPC_PARALLELISM) {
      "rpcParallelism must be from 1 to $MAX_RPC_PARALLELISM, not $rpcParallelism"
    }
    // Up to [rpcParallelism] RPC handlers run at once on this dispatcher between store calls; store
    // I/O runs on the store's own threads, so other RPCs proceed while one waits for it.
    // Correctness doesn't depend on the limit: each Mutate* RPC checks replays and versions in its
    // write transaction. The scope is the server's: it is cancelled once the server has stopped,
    // which ends the handlers still running then.
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val scope =
      CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(rpcParallelism))
    fun <T : Any> bind(service: Class<T>) =
      WireGrpcBindings.bind(service, service.cast(backend), scope, refusedRequests) { caller ->
        caller?.let { backend.registerCaller(it) }
      }
    val grpcService =
      GrpcService.builder()
        .addService(bind(SurveyServiceServer::class.java))
        .addService(bind(OrganizationServiceServer::class.java))
        .addService(bind(LibraryServiceServer::class.java))
        .addService(bind(DataServiceServer::class.java))
        .addService(bind(GeoDataServiceServer::class.java))
        .addService(bind(SyncServiceServer::class.java))
        .addService(bind(ClientVersionServiceServer::class.java))
        .addService(bind(FeedbackServiceServer::class.java))
        .apply { if (debugUiEnabled) intercept(rpcRecorder.interceptor()) }
        .intercept(ClientVersionInterceptor(backend::currentMobileClientVersionPolicy))
        .intercept(authenticator.interceptor())
        .supportedSerializationFormats(
          GrpcSerializationFormats.PROTO,
          GrpcSerializationFormats.PROTO_WEB,
          GrpcSerializationFormats.PROTO_WEB_TEXT,
        )
        .build()
    val cors =
      CorsService.builderForAnyOrigin()
        .allowRequestMethods(HttpMethod.POST, HttpMethod.OPTIONS)
        .allowRequestHeaders(
          "content-type",
          "x-grpc-web",
          "x-user-agent",
          "grpc-timeout",
          "authorization",
          Authenticator.DEV_USER_ID_HEADER,
          Authenticator.DEV_USER_EMAIL_HEADER,
          Authenticator.DEV_USER_NAME_HEADER,
          Authenticator.DEV_ROLE_HEADER,
          ClientVersionHeaders.CLIENT_PLATFORM,
          ClientVersionHeaders.CLIENT_VERSION,
        )
        .exposeHeaders(
          "grpc-status",
          "grpc-message",
          "grpc-status-details-bin",
          ClientVersionHeaders.POLICY_CHECKED,
          ClientVersionHeaders.LATEST_MOBILE_VERSION,
          ClientVersionHeaders.MIN_REQUIRED_MOBILE_VERSION,
          ClientVersionHeaders.MOBILE_UPDATE_URL,
        )
        .maxAge(3600)
        .newDecorator()
    val server =
      Server.builder()
        .http(port)
        .service(grpcService, cors)
        .service("/healthz", HealthCheckService.of())
        .service("/health", HealthCheckService.of())
        .service("/client-errors", ClientErrorWebService.decoratedService())
        .serverListener(ServerListener.builder().whenStopped { scope.cancel() }.build())
    registerBalloonServices(server, backend, authenticator, scope, kmlUrls)
    localMediaStore?.let { registerLocalMediaStore(server, it) }
    if (debugUiEnabled) {
      val debugAccess = DebugAccess(authenticator, debugAdministrator, firebaseWebConfig)
      debugAccess.register(server)
      registerDebugUiServices(server, rpcRecorder, messageLogRecorder, spannerDebug, debugAccess)
    }
    if (dataResetEnabled) {
      server.service(
        "/debug/reset",
        DebugWebService.resetService(backend, rpcRecorder, scope, messageLogRecorder),
      )
    }
    return server.build()
  }

  /** Serves [store]'s objects under `/media/objects/`. */
  private fun registerLocalMediaStore(server: ServerBuilder, store: LocalMediaStore) {
    // Uploads are far larger than the server's default request limit, and may take a while.
    server
      .route()
      .pathPrefix(LocalMediaStore.PATH_PREFIX)
      .maxRequestLength(LocalMediaStore.MAX_UPLOAD_BYTES)
      .requestTimeoutMillis(LOCAL_MEDIA_REQUEST_TIMEOUT_MILLIS)
      .build(store.httpService)
  }

  private fun registerDebugUiServices(
    server: ServerBuilder,
    rpcRecorder: RpcCallRecorder,
    messageLogRecorder: MessageLogRecorder,
    spannerDebug: SpannerDebug?,
    access: DebugAccess,
  ) {
    server
      .service("/", access.gate(DebugWebService.indexService()))
      .service("/debug", access.gate(DebugWebService.indexService()))
      .service("/debug/", access.gate(DebugWebService.indexService()))
      .service("/debug/rpcs", access.gate(DebugWebService.listRpcsService(rpcRecorder)))
      .service("/debug/rpcs/stream", access.gate(DebugWebService.streamRpcsService(rpcRecorder)))
      .service("/debug/rpcs/clear", access.gate(DebugWebService.clearRpcsService(rpcRecorder)))
    MessagesDebugWebService.register(server, messageLogRecorder, access::gate)
    SpannerDebugWebService.register(server, spannerDebug, access::gate)
  }

  private fun registerBalloonServices(
    server: ServerBuilder,
    backend: CollectOneBackend,
    authenticator: Authenticator,
    scope: CoroutineScope,
    kmlUrls: KmlUrlPolicy,
  ) {
    val authStore = BalloonAuthStore()
    val draftStore = BalloonDraftStore()
    val kmlCors = kmlCorsDecorator()
    val balloonJsonCors = balloonCorsDecorator()
    server
      .service(
        "/kml/surveys/:surveyId",
        KmlExportWebService.service(backend, authenticator, scope, kmlUrls).decorate(kmlCors),
      )
      .service(
        "/balloon/auth/complete",
        BalloonAuthWebService.completeService(backend, authenticator, authStore, scope)
          .decorate(balloonJsonCors),
      )
      .service(
        "/balloon/auth/claim",
        BalloonAuthWebService.claimService(authStore).decorate(balloonJsonCors),
      )
      .service(
        "/balloon/state/:surveyId/:entityId",
        BalloonStateWebService.service(backend, authenticator, draftStore, scope)
          .decorate(balloonJsonCors),
      )
  }

  private fun kmlCorsDecorator() =
    CorsService.builderForAnyOrigin()
      .allowRequestMethods(HttpMethod.GET, HttpMethod.HEAD, HttpMethod.OPTIONS)
      .allowRequestHeaders(
        "authorization",
        "if-none-match",
        Authenticator.DEV_USER_ID_HEADER,
        Authenticator.DEV_USER_EMAIL_HEADER,
        Authenticator.DEV_USER_NAME_HEADER,
        Authenticator.DEV_ROLE_HEADER,
      )
      .exposeHeaders("etag")
      .maxAge(3600)
      .newDecorator()

  private fun balloonCorsDecorator() =
    CorsService.builderForAnyOrigin()
      .allowRequestMethods(
        HttpMethod.GET,
        HttpMethod.POST,
        HttpMethod.DELETE,
        HttpMethod.OPTIONS,
      )
      .allowRequestHeaders(
        "content-type",
        "authorization",
        Authenticator.DEV_USER_ID_HEADER,
        Authenticator.DEV_USER_EMAIL_HEADER,
        Authenticator.DEV_USER_NAME_HEADER,
        Authenticator.DEV_ROLE_HEADER,
      )
      .maxAge(3600)
      .newDecorator()
}
