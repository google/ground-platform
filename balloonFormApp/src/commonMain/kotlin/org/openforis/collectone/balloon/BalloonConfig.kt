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

package org.openforis.collectone.balloon

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.openforis.collectone.proto.forms.FormDef

/** Wire format of one embedded form inside a KML `<BalloonStyle>` configuration payload. */
@Serializable
data class EncodedBalloonForm(
  val id: String,
  val title: String = "",
  val version: String = "1",
  val protoBase64: String,
  val openInGoogleEarth: Boolean = true,
)

/** Decoded form entry available inside the KML balloon runner. */
data class BalloonFormEntry(
  val id: String,
  val title: String,
  val version: String,
  val formDef: FormDef,
)

/** Verified viewer session obtained in memory via the top-level `/balloon-auth.html` handoff. */
data class BalloonViewerSession(
  val authToken: String? = null,
  val devRole: String? = null,
  val devUserId: String = "",
  val devEmail: String = "",
  val devName: String = "",
  val collectorName: String = "",
  val collectorEmail: String = "",
) {
  val isAuthenticated: Boolean
    get() = !authToken.isNullOrBlank() || !devRole.isNullOrBlank() || devUserId.isNotBlank()

  fun devHeadersJson(): String = headersJson(devHeaders())

  /**
   * Every request header that identifies this viewer to the Collect One server (`Authorization` and
   * the development headers) as a JSON object, or empty before sign-in.
   */
  fun authHeadersJson(): String =
    headersJson(
      buildMap {
        authToken?.takeIf { it.isNotBlank() }?.let { put("Authorization", "Bearer $it") }
        putAll(devHeaders())
      }
    )

  private fun devHeaders(): Map<String, String> = buildMap {
    devRole?.takeIf { it.isNotBlank() }?.let { put("x-dev-role", it) }
    if (devUserId.isNotBlank()) put("x-dev-user-id", devUserId)
    if (devEmail.isNotBlank()) put("x-dev-user-email", devEmail)
    if (devName.isNotBlank()) put("x-dev-user-name", devName)
  }

  private fun headersJson(entries: Map<String, String>): String {
    if (entries.isEmpty()) return ""
    return buildJsonObject { entries.forEach { (k, v) -> put(k, v) } }.toString()
  }
}

/**
 * Live entity status and optional in-progress form draft returned by `GET
 * /balloon/state/:surveyId/:entityId`.
 */
data class BalloonEntityLiveState(
  val status: String = "",
  val markerSymbol: String = "",
  val markerColor: String = "",
  val entityLabel: String = "",
  val draftFormId: String = "",
  val draftRecordBase64: String = "",
)

/** Runtime parameters passed to the KML balloon form runner via URL hash, query, or postMessage. */
data class BalloonConfig(
  val surveyId: String = "",
  val surveyTitle: String = "",
  val datasetId: String = "",
  val datasetName: String = "",
  val entityId: String = "",
  val entityName: String = "",
  val geoId: String = "",
  val latitude: String = "",
  val longitude: String = "",
  val status: String = "",
  val markerSymbol: String = "",
  val forms: List<BalloonFormEntry> = emptyList(),
  val serviceUrl: String = "",
  val authToken: String? = null,
  val devRole: String? = null,
  val collectorName: String = "",
  val collectorEmail: String = "",
) {
  /** Whether this balloon targets a live Collect One survey backend (requiring viewer sign-in). */
  val canSyncWithViewerAuth: Boolean
    get() = serviceUrl.isNotBlank() && surveyId.isNotBlank()

  /** Whether live submission sync to the Collect One backend can be attempted immediately. */
  val canSyncToServer: Boolean
    get() = canSyncWithViewerAuth && (!authToken.isNullOrBlank() || !devRole.isNullOrBlank())

  /** Initial viewer session if legacy parameters supplied one, or an unauthenticated session. */
  fun initialViewerSession(): BalloonViewerSession =
    BalloonViewerSession(
      authToken = authToken,
      devRole = devRole,
      collectorName = collectorName,
      collectorEmail = collectorEmail,
    )

  /** Overlays a verified [BalloonViewerSession] onto this [BalloonConfig]. */
  fun withViewerSession(session: BalloonViewerSession): BalloonConfig =
    copy(
      authToken = session.authToken,
      devRole = session.devRole,
      collectorName = session.collectorName.ifBlank { collectorName },
      collectorEmail = session.collectorEmail.ifBlank { collectorEmail },
    )

  /** Overlays live entity status and symbol fetched from `/balloon/state/:surveyId/:entityId`. */
  fun withLiveEntityState(liveState: BalloonEntityLiveState): BalloonConfig =
    copy(
      status = liveState.status.ifBlank { status },
      markerSymbol = liveState.markerSymbol.ifBlank { markerSymbol },
      entityName = entityName.ifBlank { liveState.entityLabel },
    )
}
