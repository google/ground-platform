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

import com.linecorp.armeria.common.HttpData
import com.linecorp.armeria.common.HttpMethod
import com.linecorp.armeria.common.HttpRequest
import com.linecorp.armeria.common.HttpResponse
import com.linecorp.armeria.common.HttpStatus
import com.linecorp.armeria.common.MediaType
import com.linecorp.armeria.common.QueryParams
import com.linecorp.armeria.common.ResponseHeaders
import com.linecorp.armeria.server.HttpService
import com.linecorp.armeria.server.ServiceRequestContext
import io.grpc.Status
import io.grpc.StatusException
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.future.future
import org.openforis.collectone.core.geo.io.GoogleEarthDeepLinks
import org.openforis.collectone.core.geo.io.KmlBalloonWriter
import org.openforis.collectone.server.auth.Authenticator
import org.openforis.collectone.server.service.CollectOneBackend

/**
 * Serves live OGC KML 2.2 documents (`GET /kml/surveys/:surveyId`) so Google Earth Web can open a
 * Collect One survey directly over HTTPS (`https://earth.google.com/web/c/<OpenKmlDocument>`).
 *
 * A KML document carries the survey's title, form schemas, and map features, and Google Earth
 * fetches it without credentials. So, in both the `<NetworkLink>` wrapper mode and the target
 * document:
 * - a request without credentials is served only for surveys whose sharing policy makes them
 *   readable without signing in (`PUBLIC` and `ANYONE_WITH_LINK`);
 * - a request with the credentials the gRPC services accept (`Authorization: Bearer <token>`) is
 *   also served for surveys its caller can view, which is for direct fetches;
 * - every other request gets the same `404` as one for a survey that doesn't exist or is in Trash,
 *   so the answer doesn't reveal which. Credentials that aren't valid count as none.
 *
 * The KML never contains user credentials; a collector signs in to submit a form from a balloon.
 */
object KmlExportWebService {
  private val KML_MEDIA_TYPE: MediaType = MediaType.parse(KmlBalloonWriter.KML_MIME)

  fun service(
    backend: CollectOneBackend,
    authenticator: Authenticator,
    scope: CoroutineScope,
    urls: KmlUrlPolicy = KmlUrlPolicy(),
  ): HttpService = HttpService { ctx, req ->
    if (req.method() != HttpMethod.GET && req.method() != HttpMethod.HEAD) {
      return@HttpService HttpResponse.of(HttpStatus.METHOD_NOT_ALLOWED)
    }
    val surveyId = parseSurveyId(ctx)
    if (surveyId.isEmpty()) {
      return@HttpService textError(HttpStatus.BAD_REQUEST, "Missing surveyId")
    }

    val params = QueryParams.fromQueryString(ctx.query())
    val balloonUrl = urls.balloonUrl(params.get("balloonUrl"))
    if (balloonUrl == null) {
      return@HttpService textError(HttpStatus.BAD_REQUEST, "balloonUrl is not allowed")
    }
    val serviceUrl = urls.serviceUrl(params.get("serviceUrl"), requestOrigin(ctx, req))
    if (serviceUrl == null) {
      return@HttpService textError(HttpStatus.BAD_REQUEST, "serviceUrl is not allowed")
    }
    val isNetworkLinkMode = params.get("mode")?.trim()?.lowercase() == "networklink"
    val isNetworkLinkTarget = params.get("source")?.trim()?.lowercase() == "networklink"
    val refreshIntervalSeconds =
      params.get("refreshInterval")?.trim()?.toIntOrNull()?.coerceIn(5, 3600)
        ?: KmlBalloonWriter.DEFAULT_REFRESH_INTERVAL_SECONDS

    val caller = HttpCallers.readerOf(req, authenticator)
    HttpResponse.of(
      scope
        .future {
          caller?.let { backend.registerCaller(it) }
          if (isNetworkLinkMode) {
            backend.exportSurveyNetworkLinkKml(
              surveyId = surveyId,
              caller = caller,
              targetKmlUrl = buildNetworkLinkTargetUrl(serviceUrl, surveyId, balloonUrl),
              refreshIntervalSeconds = refreshIntervalSeconds,
            )
          } else {
            backend.exportSurveyKml(
              surveyId = surveyId,
              caller = caller,
              balloonAppUrl = balloonUrl,
              serviceUrl = serviceUrl,
              forNetworkLink = isNetworkLinkTarget,
            )
          }
        }
        .thenApply { exported ->
          buildKmlResponse(req, exported.content, exported.fileName, isPrivate = caller != null)
        }
        .exceptionally { err ->
          val root = (err as? java.util.concurrent.CompletionException)?.cause ?: err
          statusError(StatusMapper.toStatusException(root))
        }
    )
  }

  private fun parseSurveyId(ctx: ServiceRequestContext): String {
    val rawParam = ctx.pathParam("surveyId").orEmpty().trim()
    return if (rawParam.endsWith(".kml", ignoreCase = true)) {
      rawParam.dropLast(4).trim()
    } else {
      rawParam
    }
  }

  private fun buildNetworkLinkTargetUrl(
    serviceUrl: String,
    surveyId: String,
    balloonUrl: String,
  ): String {
    val encodedSurveyId = GoogleEarthDeepLinks.encodeUriComponent(surveyId)
    val targetQuery =
      if (balloonUrl.isBlank()) {
        "?source=networklink"
      } else {
        "?balloonUrl=${GoogleEarthDeepLinks.encodeUriComponent(balloonUrl)}&source=networklink"
      }
    return "$serviceUrl/kml/surveys/$encodedSurveyId.kml$targetQuery"
  }

  /**
   * The response for [content]. What a request is served depends on its credentials, so the
   * response varies by them, and one served to a caller ([isPrivate]) isn't for shared caches.
   */
  private fun buildKmlResponse(
    req: HttpRequest,
    content: String,
    fileName: String,
    isPrivate: Boolean,
  ): HttpResponse {
    val etag = "\"${sha256Hex(content)}\""
    val cacheControl = if (isPrivate) "private, no-cache" else "no-cache"
    if (matchesIfNoneMatch(req.headers().get("if-none-match"), etag)) {
      val notModifiedHeaders =
        ResponseHeaders.builder(HttpStatus.NOT_MODIFIED)
          .add("etag", etag)
          .add("cache-control", cacheControl)
          .add("vary", "authorization")
          .build()
      return HttpResponse.of(notModifiedHeaders)
    }
    val headers =
      ResponseHeaders.builder(HttpStatus.OK)
        .contentType(KML_MEDIA_TYPE)
        .add("content-disposition", "inline; filename=\"${asciiFileName(fileName)}\"")
        .add("etag", etag)
        .add("cache-control", cacheControl)
        .add("vary", "authorization")
        .build()
    return if (req.method() == HttpMethod.HEAD) {
      HttpResponse.of(headers)
    } else {
      HttpResponse.of(headers, HttpData.ofUtf8(content))
    }
  }

  internal fun sha256Hex(content: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(content.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { b -> ((b.toInt() and 0xFF) + 0x100).toString(16).substring(1) }
  }

  internal fun matchesIfNoneMatch(rawHeader: String?, currentEtag: String): Boolean {
    val header = rawHeader?.trim().orEmpty()
    if (header.isEmpty()) return false
    if (header == "*") return true
    return header.split(',').any { candidate ->
      val normalized = candidate.trim().removePrefix("W/").trim()
      normalized == currentEtag
    }
  }

  /**
   * The origin this request was addressed to, from its `Host` (`:authority`) and, behind a proxy
   * that terminates TLS, `X-Forwarded-Proto`. The caller chooses both for its own request only.
   */
  private fun requestOrigin(ctx: ServiceRequestContext, req: HttpRequest): String {
    val forwardedProto =
      req.headers().get("x-forwarded-proto")?.substringBefore(',')?.trim()?.lowercase()
    val scheme =
      when {
        forwardedProto == "https" || forwardedProto == "http" -> forwardedProto
        ctx.sessionProtocol().isTls -> "https"
        else -> "http"
      }
    val authority = req.authority()?.trim().orEmpty()
    return if (authority.isNotEmpty()) "$scheme://$authority" else ""
  }

  private fun statusError(e: StatusException): HttpResponse {
    val httpStatus =
      when (e.status.code) {
        Status.Code.UNAUTHENTICATED -> HttpStatus.UNAUTHORIZED
        Status.Code.PERMISSION_DENIED -> HttpStatus.FORBIDDEN
        Status.Code.NOT_FOUND -> HttpStatus.NOT_FOUND
        Status.Code.INVALID_ARGUMENT -> HttpStatus.BAD_REQUEST
        Status.Code.FAILED_PRECONDITION -> HttpStatus.PRECONDITION_FAILED
        else -> HttpStatus.INTERNAL_SERVER_ERROR
      }
    return textError(httpStatus, e.status.description ?: e.status.code.name)
  }

  private fun textError(status: HttpStatus, message: String): HttpResponse =
    HttpResponse.of(
      ResponseHeaders.builder(status)
        .contentType(MediaType.PLAIN_TEXT_UTF_8)
        .add("cache-control", "no-store")
        .build(),
      HttpData.ofUtf8(message),
    )

  private fun asciiFileName(fileName: String): String =
    fileName
      .map { ch -> if (ch.code in 0x20..0x7E && ch != '"' && ch != '\\') ch else '_' }
      .joinToString("")
}
