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
package org.openforis.collectone.server.media

import com.google.auth.ServiceAccountSigner
import com.google.cloud.BaseServiceException
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Checks, with a small probe object, that a [MediaStore] works the way clients will use it: that
 * the server can sign URLs, that an upload through a signed URL arrives, that it downloads again
 * through a signed URL, and that it can't be read without one. The probe is deleted afterwards.
 *
 * The server runs this once when it starts, so a missing permission or a publicly readable bucket
 * shows in the log then, rather than as failed uploads in the field.
 */
class MediaStoreSelfCheck(
  private val store: MediaStore,
  private val http: HttpClient = HttpClient.newBuilder().connectTimeout(TIMEOUT).build(),
) {
  /** What the check found: [problem] is null when the store works. */
  data class Result(val problem: String?) {
    val isOk: Boolean
      get() = problem == null
  }

  suspend fun run(): Result {
    val key = "$PROBE_PREFIX${UUID.randomUUID()}"
    return try {
      Result(uploadProblem(key) ?: downloadProblem(key))
    } catch (e: IOException) {
      // The storage can't be reached.
      Result(describe(e))
    } catch (e: BaseServiceException) {
      // Cloud Storage refused: no access to the bucket, no such bucket, ...
      Result(describe(e))
    } catch (e: ServiceAccountSigner.SigningException) {
      // The service account isn't allowed to sign as itself.
      Result(describe(e))
    } catch (e: IllegalStateException) {
      // The credentials can't sign at all (for example a user's, in local development).
      Result(describe(e))
    } finally {
      withContext(NonCancellable) { runCatching { store.delete(key) } }
    }
  }

  private fun describe(e: Exception) = "${e.javaClass.simpleName}: ${e.message}"

  /** What doesn't work when uploading the probe [key] through a signed URL, or null. */
  private suspend fun uploadProblem(key: String): String? {
    val upload = send(put(store.uploadUrl(key, PROBE_TYPE)))
    return when {
      upload.statusCode() !in SUCCESS -> "upload answered ${upload.statusCode()}"
      store.sizeOf(key) != PROBE_BODY.length.toLong() -> "the uploaded object isn't stored"
      else -> null
    }
  }

  /** What doesn't work when downloading the probe [key], or null. */
  private suspend fun downloadProblem(key: String): String? {
    val signedUrl = store.downloadUrl(key)
    val download = send(get(signedUrl))
    val unsigned = send(get(signedUrl.substringBefore('?')))
    return when {
      download.statusCode() !in SUCCESS || download.body() != PROBE_BODY ->
        "download answered ${download.statusCode()}"
      unsigned.statusCode() in SUCCESS -> "the object is readable without a signed URL"
      else -> null
    }
  }

  private fun put(url: String): HttpRequest =
    HttpRequest.newBuilder(URI(url))
      .timeout(TIMEOUT)
      .header("Content-Type", PROBE_TYPE)
      .PUT(HttpRequest.BodyPublishers.ofString(PROBE_BODY))
      .build()

  private fun get(url: String): HttpRequest =
    HttpRequest.newBuilder(URI(url)).timeout(TIMEOUT).GET().build()

  private suspend fun send(request: HttpRequest): HttpResponse<String> =
    withContext(Dispatchers.IO) { http.send(request, HttpResponse.BodyHandlers.ofString()) }

  companion object {
    /** Probe objects are named under this, apart from the media of surveys. */
    const val PROBE_PREFIX = "self-check/"

    private const val PROBE_TYPE = "text/plain"
    private const val PROBE_BODY = "collect-one media self-check"
    private val SUCCESS = 200..299
    private val TIMEOUT: Duration = Duration.ofSeconds(20)
  }
}
