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

import com.linecorp.armeria.server.Server
import io.grpc.Metadata
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.server.app.CollectOneServer
import org.openforis.collectone.server.auth.Authenticator
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.service.sampleBackend
import org.openforis.collectone.server.web.unauthenticated

/** The debug web UIs are for signed-in administrators only ([DebugAccess]). */
class DebugAccessTest {
  private lateinit var server: Server
  private val httpClient = HttpClient.newHttpClient()
  private val baseUrl
    get() = "http://127.0.0.1:${server.activeLocalPort()}"

  private val authenticator = Authenticator { headers ->
    when (headers.get(Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER))) {
      "Bearer $ADMIN_TOKEN" -> Caller("uid-admin", "admin@example.org", emailVerified = true)
      "Bearer $USER_TOKEN" -> Caller("uid-user", "user@example.org", emailVerified = true)
      else -> throw unauthenticated("Sign in")
    }
  }

  @BeforeTest
  fun start() {
    server =
      CollectOneServer.create(
        sampleBackend(),
        port = 0,
        debugUiEnabled = true,
        authenticator = authenticator,
        debugAdministrator = { it.userId == "uid-admin" },
        firebaseWebConfig = """{"apiKey":"test-key"}""",
      )
    server.start().join()
  }

  @AfterTest
  fun stop() {
    server.stop().join()
  }

  private fun send(
    path: String,
    method: String = "GET",
    body: String = "",
    vararg headers: Pair<String, String>,
  ): HttpResponse<String> {
    val request =
      HttpRequest.newBuilder(URI("$baseUrl$path"))
        .method(method, HttpRequest.BodyPublishers.ofString(body))
    headers.forEach { (name, value) -> request.header(name, value) }
    return httpClient.send(request.build(), HttpResponse.BodyHandlers.ofString())
  }

  private fun cookieOf(token: String) = "cookie" to "${DebugAccess.COOKIE}=$token"

  @Test
  fun debugData_isServedOnlyToASignedInAdministrator() {
    for (path in DATA_PATHS) {
      assertEquals(401, send(path).statusCode(), "$path without signing in")
      assertEquals(401, send(path, headers = arrayOf(cookieOf("made-up"))).statusCode(), path)
      assertEquals(403, send(path, headers = arrayOf(cookieOf(USER_TOKEN))).statusCode(), path)
      assertEquals(200, send(path, headers = arrayOf(cookieOf(ADMIN_TOKEN))).statusCode(), path)
      assertEquals(
        200,
        send(path, headers = arrayOf("authorization" to "Bearer $ADMIN_TOKEN")).statusCode(),
        path,
      )
    }
  }

  @Test
  fun debugStreamsAndChanges_areRefusedWithoutSigningIn() {
    for (path in STREAM_PATHS) assertEquals(401, send(path).statusCode(), path)
    for (path in POST_PATHS) {
      assertEquals(401, send(path, method = "POST").statusCode(), path)
      assertEquals(
        403,
        send(path, method = "POST", headers = arrayOf(cookieOf(USER_TOKEN))).statusCode(),
        path,
      )
    }
  }

  @Test
  fun debugPages_sendABrowserToTheSignInPage_andOpenForAnAdministrator() {
    for (path in PAGE_PATHS) {
      val response = send(path, headers = arrayOf("accept" to "text/html"))
      assertEquals(303, response.statusCode(), path)
      assertTrue(
        response.headers().firstValue("location").orElse("").startsWith("/debug/login?next="),
        path,
      )
      assertEquals(
        200,
        send(path, headers = arrayOf("accept" to "text/html", cookieOf(ADMIN_TOKEN))).statusCode(),
        path,
      )
    }
  }

  @Test
  fun signInPage_isOpenToAnyone_andGetsTheFirebaseSettings() {
    assertEquals(200, send("/debug/login").statusCode())
    assertEquals("""{"apiKey":"test-key"}""", send("/debug/login/config").body())
  }

  @Test
  fun session_isStartedOnlyForAnAdministratorsToken() {
    fun start(token: String) =
      send(
        "/debug/session",
        method = "POST",
        body = """{"idToken":"$token"}""",
        headers = arrayOf("content-type" to "application/json"),
      )

    val forAdmin = start(ADMIN_TOKEN)
    assertEquals(204, forAdmin.statusCode())
    val cookie = forAdmin.headers().firstValue("set-cookie").orElse("")
    assertTrue(cookie.startsWith("${DebugAccess.COOKIE}=$ADMIN_TOKEN;"), cookie)
    assertTrue("HttpOnly" in cookie && "SameSite=Strict" in cookie, cookie)

    for ((token, status) in listOf(USER_TOKEN to 403, "made-up" to 401, "bad token\r\n" to 401)) {
      val refused = start(token.replace("\r\n", "\\r\\n"))
      assertEquals(status, refused.statusCode())
      assertFalse(refused.headers().firstValue("set-cookie").isPresent)
    }
  }

  private companion object {
    const val ADMIN_TOKEN = "admin-token"
    const val USER_TOKEN = "user-token"
    val PAGE_PATHS = listOf("/", "/debug", "/debug/messages", "/debug/spanner")
    val DATA_PATHS =
      listOf("/debug/rpcs", "/debug/messages/api/messages", "/debug/spanner/api/status")
    val STREAM_PATHS =
      listOf(
        "/debug/rpcs/stream",
        "/debug/messages/api/stream",
        "/debug/spanner/api/operations/stream",
      )
    val POST_PATHS =
      listOf("/debug/rpcs/clear", "/debug/messages/api/clear", "/debug/spanner/api/query")
  }
}
