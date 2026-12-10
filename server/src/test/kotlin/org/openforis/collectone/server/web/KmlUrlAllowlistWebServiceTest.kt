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
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.server.app.CollectOneServer
import org.openforis.collectone.server.app.CollectOneServerTest.Companion.KENYA
import org.openforis.collectone.server.auth.Authenticator
import org.openforis.collectone.server.service.sampleBackend

/** The KML endpoint embeds only this deployment's own balloon app and service URLs. */
class KmlUrlAllowlistWebServiceTest {
  private val client = HttpClient.newHttpClient()
  private val servers = mutableListOf<Server>()

  @AfterTest
  fun stop() {
    servers.forEach { it.stop().join() }
  }

  @Test
  fun aBalloonUrlOnTheConfiguredOrigin_isEmbedded() {
    val server = start(hosted())

    val response = server.kml("balloonUrl" to "$ALLOWED/balloon/balloon-form.html")

    assertEquals(200, response.statusCode())
    assertTrue("$ALLOWED/balloon/balloon-form.html" in response.body())
  }

  @Test
  fun aBalloonUrlOnAnExtraConfiguredOrigin_isEmbedded() {
    val server =
      start(KmlUrlPolicy(balloonAppUrls = listOf(ALLOWED, "https://preview.allowed.example:8443")))

    val response = server.kml("balloonUrl" to "https://preview.allowed.example:8443/b.html")

    assertEquals(200, response.statusCode())
    assertTrue("https://preview.allowed.example:8443/b.html" in response.body())
  }

  @Test
  fun theOriginIsComparedAfterParsing_notAsText() {
    val server = start(hosted())

    val response = server.kml("balloonUrl" to "HTTPS://ALLOWED.Example:443/balloon/form.html?x=1")

    assertEquals(200, response.statusCode())
    assertTrue("$ALLOWED/balloon/form.html?x=1" in response.body())
    assertFalse("ALLOWED.Example" in response.body())
  }

  @Test
  fun aRootRelativeBalloonUrl_resolvesAgainstTheConfiguredOrigin() {
    val server = start(hosted())

    val response = server.kml("balloonUrl" to "/balloon/other-form.html")

    assertEquals(200, response.statusCode())
    assertTrue("$ALLOWED/balloon/other-form.html" in response.body())
  }

  @Test
  fun aBalloonUrlOnAnyOtherOrigin_isRefused_andNotEchoed() {
    val server = start(hosted())

    for (url in REFUSED_BALLOON_URLS) {
      val response = server.kml("balloonUrl" to url)

      assertEquals(400, response.statusCode(), url)
      assertEquals("balloonUrl is not allowed", response.body(), url)
    }
  }

  @Test
  fun aLoopbackBalloonUrl_isRefused_outsideDevMode() {
    val server = start(hosted())

    for (url in LOOPBACK_BALLOON_URLS) {
      val response = server.kml("balloonUrl" to url)

      assertEquals(400, response.statusCode(), url)
      assertEquals("balloonUrl is not allowed", response.body(), url)
    }
  }

  @Test
  fun aLoopbackBalloonUrl_isEmbedded_inDevMode() {
    val server = start(KmlUrlPolicy(listOf(ALLOWED), allowLoopbackBalloonApp = true))

    for (url in LOOPBACK_BALLOON_URLS) {
      val response = server.kml("balloonUrl" to url)

      assertEquals(200, response.statusCode(), url)
      assertTrue(url in response.body(), url)
    }
  }

  @Test
  fun devModeAllowsOnlyLoopbackHosts_notLookAlikes() {
    val server = start(KmlUrlPolicy(listOf(ALLOWED), allowLoopbackBalloonApp = true))

    val lookAlikes =
      listOf(
        "http://localhost.evil.test/b.html",
        "http://localhost@evil.test/b.html",
        "http://127.0.0.1.evil.test/b.html",
        "http://evil.test/b.html",
        "https://evil.test/b.html",
      )
    for (url in lookAlikes) {
      assertEquals(400, server.kml("balloonUrl" to url).statusCode(), url)
    }
  }

  @Test
  fun withNoConfiguredOrigin_everyBalloonUrlIsRefused() {
    val server = start(KmlUrlPolicy())

    assertEquals(400, server.kml("balloonUrl" to "https://example.org/b.html").statusCode())
    assertEquals(400, server.kml("balloonUrl" to "/balloon/balloon-form.html").statusCode())
    assertEquals(200, server.kml().statusCode())
  }

  @Test
  fun anotherServiceUrl_isRefused_andNotEchoed() {
    val server = start(hosted())

    for (url in listOf("https://evil.test", "http://evil.test:8080/", "evil.test", "//evil.test")) {
      val response = server.kml("serviceUrl" to url)

      assertEquals(400, response.statusCode(), url)
      assertEquals("serviceUrl is not allowed", response.body(), url)
    }
  }

  @Test
  fun theServiceUrl_isTheOriginTheRequestWasAddressedTo_whenNoneIsConfigured() {
    val server = start(hosted())
    val own = "http://127.0.0.1:${server.activeLocalPort()}"

    val plain = server.kml("mode" to "networklink")
    val named = server.kml("mode" to "networklink", "serviceUrl" to "$own/")
    val oddProto = server.kml("mode" to "networklink", forwardedProto = "javascript")

    for (response in listOf(plain, named, oddProto)) {
      assertEquals(200, response.statusCode())
      assertTrue("<href>$own/kml/surveys/$KENYA.kml?" in response.body(), response.body())
    }
  }

  @Test
  fun theServiceUrl_isTheConfiguredPublicServerUrl_whateverTheRequestSays() {
    val server = start(KmlUrlPolicy(listOf(ALLOWED), publicServerUrl = "$SERVICE/"))
    val requestOrigin = "http://127.0.0.1:${server.activeLocalPort()}"

    val linked = server.kml("mode" to "networklink", forwardedProto = "https")
    assertEquals(200, linked.statusCode())
    assertTrue("<href>$SERVICE/kml/surveys/$KENYA.kml?" in linked.body(), linked.body())

    val document = server.kml()
    assertEquals(200, document.statusCode())
    assertTrue(SERVICE in document.body())
    assertFalse(requestOrigin in document.body())

    assertEquals(200, server.kml("serviceUrl" to SERVICE).statusCode())
    assertEquals(400, server.kml("serviceUrl" to requestOrigin).statusCode())
    assertEquals(400, server.kml("serviceUrl" to "$SERVICE.evil.test").statusCode())
  }

  @Test
  fun policy_defaultsToTheBalloonAppOfTheFirstConfiguredOrigin() {
    val policy = KmlUrlPolicy(listOf("not a url", "$ALLOWED/console/", "https://second.example"))

    assertEquals("$ALLOWED/balloon/balloon-form.html", policy.balloonUrl(null))
    assertEquals("$ALLOWED/balloon/balloon-form.html", policy.balloonUrl("  "))
    assertEquals("https://second.example/b", policy.balloonUrl("https://second.example/b"))
    assertEquals("", KmlUrlPolicy().balloonUrl(null))
  }

  @Test
  fun policy_ignoresAnUnusableRequestOrigin() {
    val policy = KmlUrlPolicy(listOf(ALLOWED))

    assertEquals("", policy.serviceUrl(null, ""))
    assertEquals("", policy.serviceUrl(null, "http://bad host\"><x"))
    assertEquals("http://api.example:8080", policy.serviceUrl(null, "http://API.example:8080"))
    assertNull(policy.serviceUrl("https://evil.test", ""))
    assertEquals(SERVICE, KmlUrlPolicy(publicServerUrl = SERVICE).serviceUrl(null, "http://x.test"))
  }

  private fun hosted() = KmlUrlPolicy(balloonAppUrls = listOf(ALLOWED))

  private fun start(policy: KmlUrlPolicy): Server =
    CollectOneServer.create(
        sampleBackend(),
        port = 0,
        kmlUrls = policy,
        authenticator = Authenticator.dev(),
      )
      .also {
        it.start().join()
        servers += it
      }

  private fun Server.kml(
    vararg params: Pair<String, String>,
    forwardedProto: String? = null,
  ): HttpResponse<String> {
    val query =
      params.joinToString("&") { (name, value) ->
        "$name=${URLEncoder.encode(value, Charsets.UTF_8)}"
      }
    val url = "http://127.0.0.1:${activeLocalPort()}/kml/surveys/$KENYA.kml?$query"
    // The sample survey is restricted, so the request names a caller who can view it.
    val request = HttpRequest.newBuilder(URI(url)).header("x-dev-role", "admin").GET()
    forwardedProto?.let { request.header("x-forwarded-proto", it) }
    return client.send(request.build(), HttpResponse.BodyHandlers.ofString())
  }

  private companion object {
    const val ALLOWED = "https://allowed.example"
    const val SERVICE = "https://api.allowed.example"

    val LOOPBACK_BALLOON_URLS =
      listOf(
        "http://localhost:8092/balloon/balloon-form.html",
        "http://localhost/balloon/balloon-form.html",
        "http://127.0.0.1:18192/balloon/balloon-form.html",
      )

    val REFUSED_BALLOON_URLS =
      listOf(
        "https://evil.test/balloon/balloon-form.html",
        "https://allowed.example.evil.test/balloon/balloon-form.html",
        "https://allowed.example@evil.test/balloon/balloon-form.html",
        "https://user:pass@allowed.example/balloon/balloon-form.html",
        "https://allowed.example:8443/balloon/balloon-form.html",
        "http://allowed.example/balloon/balloon-form.html",
        "https://allowed.example./balloon/balloon-form.html",
        "https://evil.test/#https://allowed.example/",
        "https://evil.test/?https://allowed.example/",
        "//evil.test/balloon/balloon-form.html",
        "///evil.test/balloon/balloon-form.html",
        "/\\evil.test/balloon/balloon-form.html",
        "\\\\evil.test\\balloon\\balloon-form.html",
        "https:\\\\evil.test\\balloon",
        "https://allowed.example\\@evil.test/balloon",
        "https://evil.test\\@allowed.example/balloon",
        "https:/\\evil.test/balloon",
        "https:evil.test/balloon",
        "https:/evil.test/balloon",
        "https:///evil.test/balloon",
        "HtTpS://evil.test/balloon",
        "hTTPs://allowed.example.evil.test/balloon",
        "https://allowed.example\t.evil.test/balloon",
        "https://allowed.example%2eevil.test/balloon",
        "https://allowed.example\u3002evil.test/balloon",
        "javascript:alert(1)",
        "data:text/html,x",
        "ftp://allowed.example/balloon",
        "allowed.example/balloon",
        "/balloon/form.html\"><x",
      )
  }
}
