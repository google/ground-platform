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
@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package org.openforis.collectone.v2.balloon

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.openforis.collectone.v2.core.geo.io.GoogleEarthDeepLinks
import org.openforis.collectone.v2.core.ids.RecordIds

/** Ephemeral RFC 7636 PKCE (`S256`) session generated inside a sandboxed KML balloon iframe. */
data class BalloonPkceSession(
  val sessionId: String,
  val codeVerifier: String,
  val codeChallenge: String,
)

/** Result of polling `POST /balloon/auth/claim` for an active [BalloonPkceSession]. */
sealed interface BalloonClaimPollResult {
  data object Pending : BalloonClaimPollResult

  data class Authenticated(val session: BalloonViewerSession) : BalloonClaimPollResult

  data class Failed(val message: String) : BalloonClaimPollResult
}

/** Generates a single-use RFC 7636 PKCE (`S256`) session for top-level tab auth handoff. */
fun createBalloonPkceSession(
  sessionId: String = RecordIds.newId(),
  codeVerifier: String = "${RecordIds.newId()}${RecordIds.newId()}".replace("-", ""),
): BalloonPkceSession {
  val digest = RecordIds.sha256(codeVerifier.encodeToByteArray())
  return BalloonPkceSession(
    sessionId = sessionId,
    codeVerifier = codeVerifier,
    codeChallenge = encodeBase64Url(digest),
  )
}

/**
 * Builds the top-level `/balloon-auth.html#...` URL (using `#` fragment so the PKCE session ID and
 * challenge are never leaked via HTTP `Referer` headers).
 */
fun buildBalloonAuthBridgeUrl(
  authPageUrl: String,
  pkce: BalloonPkceSession,
  config: BalloonConfig,
): String {
  val base = authPageUrl.substringBefore('#').ifBlank { "/balloon-auth.html" }
  val parts = buildList {
    add("session" to pkce.sessionId)
    add("challenge" to pkce.codeChallenge)
    if (config.serviceUrl.isNotBlank()) add("serviceUrl" to config.serviceUrl)
    if (config.surveyTitle.isNotBlank()) add("surveyTitle" to config.surveyTitle)
    if (config.entityName.isNotBlank()) add("entityLabel" to config.entityName)
  }
  val hash =
    parts.joinToString("&") { (k, v) ->
      "${GoogleEarthDeepLinks.encodeUriComponent(k)}=${GoogleEarthDeepLinks.encodeUriComponent(v)}"
    }
  return "$base#$hash"
}

/** Parses an HTTP response from `POST /balloon/auth/claim`. */
fun parseBalloonClaimResponse(
  httpStatus: Int,
  responseBody: String,
  networkError: String = "",
): BalloonClaimPollResult {
  if (networkError.isNotBlank() || httpStatus == 0) {
    return BalloonClaimPollResult.Pending
  }
  if (httpStatus == 202) return BalloonClaimPollResult.Pending
  val obj = runCatching { balloonJson.parseToJsonElement(responseBody) as? JsonObject }.getOrNull()
  val statusField = obj?.get("status")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
  if (httpStatus == 200 && statusField == "authenticated") {
    fun field(name: String): String =
      obj[name]?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }.orEmpty()
    val session =
      BalloonViewerSession(
        authToken = field("token").takeIf { it.isNotBlank() },
        devRole = field("devRole").takeIf { it.isNotBlank() },
        devUserId = field("devUserId"),
        devEmail = field("devEmail"),
        devName = field("devName"),
        collectorName = field("collectorName"),
        collectorEmail = field("collectorEmail"),
      )
    return if (session.isAuthenticated) {
      BalloonClaimPollResult.Authenticated(session)
    } else {
      BalloonClaimPollResult.Failed("Received empty credentials from Collect One sign-in.")
    }
  }
  if (httpStatus == 403 || statusField == "invalid_verifier") {
    return BalloonClaimPollResult.Failed("Verification session expired. Click Sign in to retry.")
  }
  return BalloonClaimPollResult.Pending
}
