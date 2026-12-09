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
package org.openforis.collectone.server.debug

import com.linecorp.armeria.common.HttpMethod
import com.linecorp.armeria.common.HttpRequest
import com.linecorp.armeria.common.HttpResponse
import com.linecorp.armeria.common.HttpStatus
import com.linecorp.armeria.common.MediaType
import com.linecorp.armeria.common.ResponseHeaders
import com.linecorp.armeria.server.HttpService
import com.linecorp.armeria.server.ServerBuilder
import com.linecorp.armeria.server.ServiceRequestContext
import com.squareup.moshi.Moshi
import io.grpc.Metadata
import io.grpc.Status
import io.grpc.StatusException
import java.net.URLEncoder
import java.util.concurrent.CompletableFuture
import kotlinx.coroutines.runBlocking
import org.openforis.collectone.server.auth.Authenticator
import org.openforis.collectone.server.auth.Caller

/**
 * Restricts the debug web UIs to signed-in administrators.
 *
 * A request is let through when the caller its credentials identify ([authenticator]) is an
 * administrator ([isAdministrator]). The credentials are a Firebase ID token, sent either as
 * `Authorization: Bearer <token>` or in the session cookie that `POST /debug/session` sets after
 * checking the token. The cookie is the token itself, so it needs no server state and expires with
 * the token; it is `HttpOnly` and `SameSite=Strict`, so pages of other sites can't use it.
 *
 * A local development server authenticates a request without credentials as the sample user, who is
 * an administrator, so its debug UIs open without signing in.
 *
 * Browsers that aren't signed in are sent to `GET /debug/login`, which signs in with Google through
 * Firebase Authentication, using the web app settings in [firebaseWebConfig]
 * (`FIREBASE_WEB_CONFIG`).
 */
class DebugAccess(
  private val authenticator: Authenticator,
  private val isAdministrator: suspend (Caller) -> Boolean,
  private val firebaseWebConfig: String = "",
) {
  private val loginPageBytes: ByteArray by lazy {
    checkNotNull(DebugAccess::class.java.getResourceAsStream(LOGIN_RESOURCE)) {
        "Missing classpath resource $LOGIN_RESOURCE"
      }
      .use { it.readBytes() }
  }

  /** Adds the sign-in page and session routes, which anyone can reach, to [server]. */
  fun register(server: ServerBuilder) {
    server.service(LOGIN_PATH, loginPageService())
    server.service("$LOGIN_PATH/config", loginConfigService())
    server.service(SESSION_PATH, sessionService())
  }

  /** [service], served only to administrators. */
  fun gate(service: HttpService): HttpService = HttpService { ctx, req ->
    val token = tokenOf(req)
    HttpResponse.of(
      CompletableFuture.supplyAsync({ refusalOf(token) }, ctx.blockingTaskExecutor()).thenApply {
        refusal ->
        if (refusal == null) service.serve(ctx, req) else refuse(refusal, req)
      }
    )
  }

  /** Why the caller [token] identifies may not use the debug UIs, or null if it may. */
  private fun refusalOf(token: String): HttpStatus? {
    val headers = Metadata()
    if (token.isNotEmpty()) headers.put(AUTHORIZATION, "Bearer $token")
    val caller =
      try {
        authenticator.authenticate(headers)
      } catch (e: StatusException) {
        return if (e.status.code == Status.Code.PERMISSION_DENIED) HttpStatus.FORBIDDEN
        else HttpStatus.UNAUTHORIZED
      }
    return if (runBlocking { isAdministrator(caller) }) null else HttpStatus.FORBIDDEN
  }

  /**
   * Sends a browser opening a page to the sign-in page, and answers anything else with [status].
   */
  private fun refuse(status: HttpStatus, req: HttpRequest): HttpResponse {
    val opensPage =
      req.method() == HttpMethod.GET && req.headers().get("accept").orEmpty().contains("text/html")
    if (!opensPage) {
      return HttpResponse.of(
        ResponseHeaders.builder(status)
          .contentType(MediaType.JSON_UTF_8)
          .add("cache-control", "no-store")
          .build(),
        com.linecorp.armeria.common.HttpData.ofUtf8("""{"error":"administrators only"}"""),
      )
    }
    val next = URLEncoder.encode(req.path(), Charsets.UTF_8)
    val denied = if (status == HttpStatus.FORBIDDEN) "&denied=1" else ""
    return HttpResponse.ofRedirect(HttpStatus.SEE_OTHER, "$LOGIN_PATH?next=$next$denied")
  }

  private fun loginPageService(): HttpService = HttpService { _, _ ->
    HttpResponse.of(
      ResponseHeaders.builder(HttpStatus.OK)
        .contentType(MediaType.HTML_UTF_8)
        .add("cache-control", "no-store")
        .build(),
      com.linecorp.armeria.common.HttpData.wrap(loginPageBytes),
    )
  }

  /** The Firebase web app settings the sign-in page uses; they are public by design. */
  private fun loginConfigService(): HttpService = HttpService { _, _ ->
    HttpResponse.of(
      HttpStatus.OK,
      MediaType.JSON_UTF_8,
      firebaseWebConfig.trim().ifEmpty { "{}" },
    )
  }

  /**
   * `POST` with `{"idToken": "…"}` starts a session for an administrator by setting the session
   * cookie; `DELETE` ends it.
   */
  private fun sessionService(): HttpService = HttpService { ctx, req ->
    when (req.method()) {
      HttpMethod.DELETE -> sessionResponse(HttpStatus.NO_CONTENT, cookie("", 0, ctx, req))
      HttpMethod.POST ->
        HttpResponse.of(
          req
            .aggregate()
            .thenApplyAsync(
              { body ->
                val token = idTokenOf(body.contentUtf8())
                val refusal = if (token == null) HttpStatus.UNAUTHORIZED else refusalOf(token)
                if (token == null || refusal != null) {
                  HttpResponse.of(refusal ?: HttpStatus.UNAUTHORIZED)
                } else {
                  sessionResponse(
                    HttpStatus.NO_CONTENT,
                    cookie(token, SESSION_SECONDS, ctx, req),
                  )
                }
              },
              ctx.blockingTaskExecutor(),
            )
        )
      else -> HttpResponse.of(HttpStatus.METHOD_NOT_ALLOWED)
    }
  }

  private fun idTokenOf(body: String): String? = runCatching {
    requestAdapter.fromJson(body)?.get("idToken") as? String
  }
    .getOrNull()
    ?.takeIf { TOKEN.matches(it) }

  private fun sessionResponse(status: HttpStatus, cookie: String): HttpResponse =
    HttpResponse.of(
      ResponseHeaders.builder(status)
        .add("set-cookie", cookie)
        .add("cache-control", "no-store")
        .build()
    )

  private fun cookie(
    token: String,
    maxAgeSeconds: Int,
    ctx: ServiceRequestContext,
    req: HttpRequest,
  ): String {
    val isHttps =
      ctx.sessionProtocol().isTls ||
        req.headers().get("x-forwarded-proto").orEmpty().startsWith("https")
    val secure = if (isHttps) "; Secure" else ""
    return "$COOKIE=$token; Path=/; Max-Age=$maxAgeSeconds; HttpOnly; SameSite=Strict$secure"
  }

  /** The ID token [req] carries: its bearer token, or else its session cookie. */
  private fun tokenOf(req: HttpRequest): String {
    val authorization = req.headers().get("authorization").orEmpty()
    if (authorization.startsWith("Bearer ")) return authorization.removePrefix("Bearer ").trim()
    return req
      .headers()
      .getAll("cookie")
      .flatMap { it.split(';') }
      .map { it.trim() }
      .firstOrNull { it.startsWith("$COOKIE=") }
      ?.removePrefix("$COOKIE=")
      ?.takeIf { TOKEN.matches(it) }
      .orEmpty()
  }

  companion object {
    const val LOGIN_PATH = "/debug/login"
    const val SESSION_PATH = "/debug/session"
    /**
     * The session cookie. Firebase Hosting forwards only a cookie of this name to the server, so
     * the debug UIs also work when a Hosting site routes `/debug/` paths here.
     */
    const val COOKIE = "__session"

    /** Firebase ID tokens last an hour. */
    private const val SESSION_SECONDS = 3600
    private const val LOGIN_RESOURCE = "/debug/login.html"
    private val TOKEN = Regex("[A-Za-z0-9._-]{1,4096}")
    private val AUTHORIZATION: Metadata.Key<String> =
      Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER)
    private val requestAdapter = Moshi.Builder().build().adapter(Map::class.java)
  }
}
