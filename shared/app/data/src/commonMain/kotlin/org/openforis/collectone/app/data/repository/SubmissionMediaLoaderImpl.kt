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
package org.openforis.collectone.app.data.repository

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.http.isSuccess
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import org.openforis.collectone.app.client.grpc.CollectOneGrpcClient
import org.openforis.collectone.app.client.places.createThumbnailHttpClient
import org.openforis.collectone.app.domain.repository.ResolvedMediaSource
import org.openforis.collectone.app.domain.repository.SubmissionAttachmentRepository
import org.openforis.collectone.app.domain.repository.SubmissionMediaLoader
import org.openforis.collectone.app.domain.repository.SurveyRepository
import org.openforis.collectone.core.forms.media.FileMediaContent
import org.openforis.collectone.core.forms.media.MediaCapture
import org.openforis.collectone.core.forms.media.MediaCaptureKind
import org.openforis.collectone.proto.data.GetMediaDownloadUrlRequest

/**
 * Resolves submission media attachments from local device storage first (supporting offline
 * previews immediately after capture), falling back to `DataService.GetMediaDownloadUrl` when the
 * media lives on the server.
 */
class SubmissionMediaLoaderImpl(
  private val surveyRepository: SurveyRepository,
  private val attachments: SubmissionAttachmentRepository? = null,
  private val client: CollectOneGrpcClient? = null,
) : SubmissionMediaLoader {
  private val httpClient: HttpClient? by lazy { createThumbnailHttpClient() }

  override suspend fun resolve(
    submissionId: String,
    fileName: String,
    mimeType: String,
    sha256: String,
  ): ResolvedMediaSource? {
    val effectiveMime = mimeType.ifBlank { MediaCapture.mimeTypeForFileName(fileName).orEmpty() }
    if (fileName.startsWith("https://") || fileName.startsWith("http://")) {
      return ResolvedMediaSource(
        fileName = fileName.substringAfterLast('/').ifBlank { fileName },
        mimeType = effectiveMime,
        downloadUrl = fileName,
      )
    }
    resolveLocal(submissionId, fileName, effectiveMime)?.let {
      return it
    }
    return resolveRemote(submissionId, fileName, effectiveMime, sha256)
  }

  private suspend fun resolveLocal(
    submissionId: String,
    fileName: String,
    fallbackMime: String,
  ): ResolvedMediaSource? {
    if (submissionId.isBlank()) return null
    val local =
      try {
        attachments?.attachmentsOf(submissionId)?.firstOrNull { it.fileName == fileName }
      } catch (e: CancellationException) {
        throw e
      } catch (_: Throwable) {
        null
      } ?: return null
    val mime = local.mimeType.ifBlank { fallbackMime }
    val content = local.content
    return if (content is FileMediaContent) {
      val bytes =
        if (MediaCapture.kindForMediaType(mime) == MediaCaptureKind.PHOTO) {
          runCatching { local.toByteArray() }.getOrNull()
        } else {
          null
        }
      ResolvedMediaSource(
        fileName = local.fileName,
        mimeType = mime,
        localBytes = bytes,
        localFilePath = content.path.toString(),
      )
    } else {
      ResolvedMediaSource(
        fileName = local.fileName,
        mimeType = mime,
        localBytes = runCatching { local.toByteArray() }.getOrNull(),
      )
    }
  }

  private suspend fun resolveRemote(
    submissionId: String,
    fileName: String,
    mimeType: String,
    sha256: String,
  ): ResolvedMediaSource? {
    val grpc = client ?: return null
    if (submissionId.isBlank() || sha256.isBlank()) return null
    return try {
      val surveyId = surveyRepository.getActiveSurveyId()
      if (surveyId.isBlank()) return null
      val response =
        grpc.getMediaDownloadUrl(
          GetMediaDownloadUrlRequest(
            survey_id = surveyId,
            submission_id = submissionId,
            sha256_hash = sha256,
          )
        )
      response.download_url
        .takeIf { it.isNotBlank() }
        ?.let { url ->
          ResolvedMediaSource(fileName = fileName, mimeType = mimeType, downloadUrl = url)
        }
    } catch (e: CancellationException) {
      throw e
    } catch (_: Throwable) {
      null
    }
  }

  override suspend fun fetchBytes(downloadUrl: String): ByteArray? {
    val http = httpClient ?: return null
    return try {
      withTimeoutOrNull(FETCH_TIMEOUT_MS) {
        val response = http.get(downloadUrl)
        if (response.status.isSuccess()) response.body<ByteArray>() else null
      }
    } catch (e: CancellationException) {
      throw e
    } catch (_: Throwable) {
      null
    }
  }

  private companion object {
    const val FETCH_TIMEOUT_MS = 15_000L
  }
}
