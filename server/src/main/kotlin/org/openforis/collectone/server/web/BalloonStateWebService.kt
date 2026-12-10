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
import com.linecorp.armeria.common.ResponseHeaders
import com.linecorp.armeria.server.HttpService
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import io.grpc.Status
import io.grpc.StatusException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.future.future
import org.openforis.collectone.server.auth.Authenticator
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.service.CollectOneBackend

/**
 * HTTP JSON endpoint (`/balloon/state/:surveyId/:entityId`) serving live entity status and
 * in-progress form draft persistence for Google Earth KML balloon iframes. Callers are identified
 * as on the gRPC services (`Authorization: Bearer <token>`).
 * - `GET`: Returns live entity `status`, `markerSymbol`, `markerColor`, and `entityLabel` under the
 *   rule of the KML export: without credentials only for surveys readable without signing in,
 *   otherwise to a caller who can view the survey, and never an entity the caller couldn't read
 *   through `GetEntity` (the fields are then empty, as for an entity that doesn't exist). Any other
 *   survey gets the same `404` as one that doesn't exist. The caller's own draft (`draftFormId`,
 *   `draftRecordBase64`) is included only for a caller who may collect data in the survey; a
 *   request without credentials never gets a draft.
 * - `POST`: Saves or clears the caller's in-progress `RecordInstance` draft (`formId`,
 *   `recordBase64`).
 * - `DELETE`: Clears the caller's draft for `(surveyId, entityId)`.
 *
 * `POST` and `DELETE` answer `401` without a valid caller and `403` to a caller who may not collect
 * data in the survey (or for a survey that doesn't exist). Drafts are stored per user
 * ([BalloonDraftStore]), so no caller reads, replaces, or clears another's.
 */
object BalloonStateWebService {
  private val moshi = Moshi.Builder().build()
  private val stringMapAdapter =
    moshi.adapter<Map<String, String>>(
      Types.newParameterizedType(Map::class.java, String::class.java, String::class.java)
    )

  fun service(
    backend: CollectOneBackend,
    authenticator: Authenticator,
    draftStore: BalloonDraftStore,
    scope: CoroutineScope,
  ): HttpService = HttpService { ctx, req ->
    val surveyId = ctx.pathParam("surveyId").orEmpty().trim()
    val entityId = ctx.pathParam("entityId").orEmpty().trim()
    if (surveyId.isEmpty() || entityId.isEmpty()) {
      return@HttpService jsonResponse(
        HttpStatus.BAD_REQUEST,
        mapOf("status" to "invalid_request", "message" to "Missing surveyId or entityId"),
      )
    }

    when (req.method()) {
      HttpMethod.GET -> {
        val caller = HttpCallers.readerOf(req, authenticator)
        HttpResponse.of(
          scope
            .future { readState(backend, draftStore, caller, surveyId, entityId) }
            .exceptionally(::errorResponse)
        )
      }
      HttpMethod.POST ->
        withDraftOwner(backend, authenticator, scope, req, surveyId) { owner ->
          req.aggregate().thenApply { agg ->
            val body = parseJsonMap(agg.contentUtf8())
            val formId = body["formId"].orEmpty().trim()
            val recordBase64 = body["recordBase64"].orEmpty().trim()
            val ok = draftStore.saveDraft(owner.userId, surveyId, entityId, formId, recordBase64)
            if (!ok) {
              jsonResponse(
                HttpStatus.BAD_REQUEST,
                mapOf("status" to "invalid_request", "message" to "Invalid draft payload"),
              )
            } else {
              jsonResponse(
                HttpStatus.OK,
                mapOf("status" to if (recordBase64.isEmpty()) "cleared" else "saved"),
              )
            }
          }
        }
      HttpMethod.DELETE ->
        withDraftOwner(backend, authenticator, scope, req, surveyId) { owner ->
          draftStore.clearDraft(owner.userId, surveyId, entityId)
          CompletableFuture.completedFuture(
            jsonResponse(HttpStatus.OK, mapOf("status" to "cleared"))
          )
        }
      else -> HttpResponse.of(HttpStatus.METHOD_NOT_ALLOWED)
    }
  }

  private suspend fun readState(
    backend: CollectOneBackend,
    draftStore: BalloonDraftStore,
    caller: Caller?,
    surveyId: String,
    entityId: String,
  ): HttpResponse {
    caller?.let { backend.registerCaller(it) }
    val entity = backend.readEntityForBalloon(surveyId, entityId, caller)
    val draft =
      caller
        ?.takeIf { backend.mayKeepBalloonDrafts(surveyId, it) }
        ?.let { draftStore.getDraft(it.userId, surveyId, entityId) }
    val props = entity?.properties.orEmpty()
    val liveStatus = props["status"]?.string_value.orEmpty()
    val liveSymbol = props["marker-symbol"]?.string_value.orEmpty()
    val liveColor = props["marker-color"]?.string_value.orEmpty()
    val entityLabel =
      entity?.label?.ifBlank { entity.geo_id.ifBlank { entity.entity_id } }.orEmpty()
    return jsonResponse(
      HttpStatus.OK,
      mapOf(
        "surveyId" to surveyId,
        "entityId" to entityId,
        "entityLabel" to entityLabel,
        "status" to liveStatus,
        "markerSymbol" to liveSymbol,
        "markerColor" to liveColor,
        "draftFormId" to draft?.formId.orEmpty(),
        "draftRecordBase64" to draft?.recordBase64.orEmpty(),
      ),
    )
  }

  /**
   * Answers [req] with [respond] once its caller is known to be someone who may keep drafts for
   * survey [surveyId]: `401` without a valid caller, `403` for a caller who may not collect data
   * there. The request body isn't read before that.
   */
  private fun withDraftOwner(
    backend: CollectOneBackend,
    authenticator: Authenticator,
    scope: CoroutineScope,
    req: HttpRequest,
    surveyId: String,
    respond: (Caller) -> CompletableFuture<HttpResponse>,
  ): HttpResponse {
    val caller =
      try {
        HttpCallers.require(req, authenticator)
      } catch (e: StatusException) {
        return errorResponse(e)
      }
    return HttpResponse.of(
      scope
        .future {
          backend.registerCaller(caller)
          if (!backend.mayKeepBalloonDrafts(surveyId, caller)) {
            throw permissionDenied("No access to survey $surveyId")
          }
        }
        .thenCompose { respond(caller) }
        .exceptionally(::errorResponse)
    )
  }

  private fun parseJsonMap(raw: String): Map<String, String> {
    if (raw.isBlank()) return emptyMap()
    return runCatching { stringMapAdapter.fromJson(raw).orEmpty() }.getOrElse { emptyMap() }
  }

  private fun jsonResponse(status: HttpStatus, payload: Map<String, String>): HttpResponse =
    HttpResponse.of(
      ResponseHeaders.builder(status)
        .contentType(MediaType.JSON_UTF_8)
        .add("cache-control", "no-store")
        .build(),
      HttpData.ofUtf8(stringMapAdapter.toJson(payload)),
    )

  private fun errorResponse(err: Throwable): HttpResponse {
    val root = (err as? CompletionException)?.cause ?: err
    val statusEx = StatusMapper.toStatusException(root)
    val (httpStatus, status) =
      when (statusEx.status.code) {
        Status.Code.UNAUTHENTICATED -> HttpStatus.UNAUTHORIZED to "unauthenticated"
        Status.Code.PERMISSION_DENIED -> HttpStatus.FORBIDDEN to "permission_denied"
        Status.Code.NOT_FOUND -> HttpStatus.NOT_FOUND to "not_found"
        else -> HttpStatus.INTERNAL_SERVER_ERROR to "error"
      }
    return jsonResponse(
      httpStatus,
      mapOf(
        "status" to status,
        "message" to (statusEx.status.description ?: statusEx.status.code.name),
      ),
    )
  }
}
