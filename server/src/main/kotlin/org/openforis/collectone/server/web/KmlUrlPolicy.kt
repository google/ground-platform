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

import java.net.URI
import java.net.URISyntaxException
import org.openforis.collectone.core.geo.io.KmlBalloonWriter

/**
 * Which URLs the KML endpoint (`/kml/surveys/:surveyId`) writes into the documents it serves. A KML
 * document names the web app whose form its balloons load and the service its forms report to, so
 * both must be this deployment's own:
 * - the balloon form app must be on the origin of one of [balloonAppUrls] (the public web app,
 *   `PUBLIC_WEB_URL`, and any origins in `BALLOON_APP_ORIGINS`), or, when
 *   [allowLoopbackBalloonApp], on `http://localhost` or `http://127.0.0.1` at any port;
 * - the service is [publicServerUrl] (`PUBLIC_SERVER_URL`) when that is set, and otherwise the
 *   origin the request was addressed to.
 *
 * Origins are compared by scheme, host and port after parsing; a URL that doesn't parse as a plain
 * `http(s)://host[:port]/...` URL is never accepted. Entries of [balloonAppUrls] that aren't such
 * URLs are ignored.
 */
class KmlUrlPolicy(
  balloonAppUrls: List<String> = emptyList(),
  publicServerUrl: String = "",
  private val allowLoopbackBalloonApp: Boolean = false,
) {
  private val balloonAppOrigins: List<WebOrigin> =
    balloonAppUrls.mapNotNull { WebUrl.parse(it)?.origin }.distinct()

  private val serverOrigin: WebOrigin? = WebUrl.parse(publicServerUrl)?.origin

  /** The balloon form app of the first configured origin, or empty when none is configured. */
  val defaultBalloonUrl: String =
    balloonAppOrigins.firstOrNull()?.let { "$it${KmlBalloonWriter.DEFAULT_BALLOON_PATH}" }.orEmpty()

  /**
   * The balloon app URL to embed for the `balloonUrl` parameter [requested]: [defaultBalloonUrl]
   * when it is absent or blank, the URL itself (with its origin normalized) when it is on an
   * allowed origin, a root-relative path resolved against the first configured origin, or `null`
   * when it must be refused.
   */
  fun balloonUrl(requested: String?): String? {
    val text = requested?.trim().orEmpty()
    return when {
      text.isEmpty() -> defaultBalloonUrl
      text.startsWith("//") -> null
      text.startsWith("/") ->
        balloonAppOrigins.firstOrNull()?.let { base -> WebUrl.parse("$base$text") }?.toString()
      else -> WebUrl.parse(text)?.takeIf { isBalloonAppOrigin(it.origin) }?.toString()
    }
  }

  private fun isBalloonAppOrigin(origin: WebOrigin): Boolean =
    origin in balloonAppOrigins || (allowLoopbackBalloonApp && origin.isLoopbackHttp)

  /**
   * The service URL to embed: the configured public server origin, or else [requestOrigin] (the
   * origin the request was addressed to; empty when it isn't a usable origin). The `serviceUrl`
   * parameter [requested] can't choose another one: `null` (refused) unless it is absent, blank, or
   * that same origin.
   */
  fun serviceUrl(requested: String?, requestOrigin: String): String? {
    val own = serverOrigin ?: WebUrl.parse(requestOrigin)?.origin
    val text = requested?.trim().orEmpty()
    if (text.isEmpty()) return own?.toString().orEmpty()
    val url = WebUrl.parse(text) ?: return null
    return if (own != null && url.origin == own && url.isOriginOnly) own.toString() else null
  }

  companion object {
    /** Whether [text] is a plain `http(s)://host[:port]` URL an origin can be read from. */
    fun isWebUrl(text: String): Boolean = WebUrl.parse(text) != null
  }
}

/** A web origin: lowercase [scheme] (`http` or `https`), lowercase [host], and explicit [port]. */
internal data class WebOrigin(val scheme: String, val host: String, val port: Int) {
  val isLoopbackHttp: Boolean
    get() = scheme == "http" && (host == "localhost" || host == "127.0.0.1")

  override fun toString(): String =
    if (port == WebUrl.defaultPort(scheme)) "$scheme://$host" else "$scheme://$host:$port"
}

/** An `http(s)` URL split into its [origin] and the [rest] (path, query and fragment, as given). */
internal data class WebUrl(val origin: WebOrigin, val rest: String) {
  val isOriginOnly: Boolean
    get() = rest.isEmpty() || rest == "/"

  override fun toString(): String = "$origin$rest"

  companion object {
    private const val HTTP_PORT = 80
    private const val HTTPS_PORT = 443
    private val PRINTABLE_ASCII = '!'..'~'

    fun defaultPort(scheme: String): Int = if (scheme == "https") HTTPS_PORT else HTTP_PORT

    /**
     * [text] as a URL with an `http` or `https` scheme and a host, or `null` for anything else:
     * other schemes, scheme-relative or relative references, user info, and any character outside
     * printable ASCII or a backslash, which clients don't all read the same way.
     */
    fun parse(text: String): WebUrl? {
      val uri = parseUri(text.trim())
      val origin = uri?.let(::originOf) ?: return null
      val rest = buildString {
        append(uri.rawPath.orEmpty())
        uri.rawQuery?.let { append('?').append(it) }
        uri.rawFragment?.let { append('#').append(it) }
      }
      return WebUrl(origin, rest)
    }

    private fun parseUri(text: String): URI? =
      if (text.isEmpty() || text.any { it !in PRINTABLE_ASCII || it == '\\' }) {
        null
      } else {
        try {
          URI(text).parseServerAuthority()
        } catch (_: URISyntaxException) {
          null
        }
      }

    private fun originOf(uri: URI): WebOrigin? {
      val scheme = uri.scheme?.lowercase()?.takeIf { it == "http" || it == "https" }
      val host = uri.host?.lowercase()?.takeIf { it.isNotEmpty() && uri.rawUserInfo == null }
      if (scheme == null || host == null) return null
      return WebOrigin(scheme, host, if (uri.port < 0) defaultPort(scheme) else uri.port)
    }
  }
}
