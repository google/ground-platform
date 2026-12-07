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
package org.openforis.collectone.app.client.media

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.content.OutgoingContent
import io.ktor.http.isSuccess
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.writeFully
import kotlin.coroutines.cancellation.CancellationException
import okio.Buffer
import okio.use
import org.openforis.collectone.app.data.sync.media.MediaHttpUploader
import org.openforis.collectone.app.data.sync.media.MediaUploadException
import org.openforis.collectone.core.forms.media.MediaContent

/**
 * [MediaHttpUploader] over Ktor. The file is streamed from its [MediaContent] in chunks, so a long
 * video is never loaded into memory.
 */
class KtorMediaHttpUploader(private val httpClient: HttpClient = defaultHttpClient()) :
  MediaHttpUploader {

  // Ktor reports a failed request as an engine-specific exception (and in the browser as a Kotlin
  // Error), so everything but cancellation is reported as a failed upload.
  @Suppress("TooGenericExceptionCaught")
  override suspend fun put(url: String, contentType: String, content: MediaContent) {
    val status =
      try {
        httpClient.put(url) { setBody(StreamedContent(content, contentType)) }.status
      } catch (e: CancellationException) {
        throw e
      } catch (e: Throwable) {
        throw MediaUploadException("The upload didn't reach media storage", e)
      }
    if (!status.isSuccess()) throw MediaUploadException("Media storage answered $status")
  }

  private class StreamedContent(private val content: MediaContent, type: String) :
    OutgoingContent.WriteChannelContent() {
    override val contentType: ContentType = ContentType.parse(type)
    override val contentLength: Long = content.sizeBytes

    override suspend fun writeTo(channel: ByteWriteChannel) {
      content.source().use { source ->
        val buffer = Buffer()
        while (source.read(buffer, CHUNK_BYTES) != -1L) {
          channel.writeFully(buffer.readByteArray())
        }
      }
    }
  }

  private companion object {
    const val CHUNK_BYTES = 64L * 1024
    const val CONNECT_TIMEOUT_MS = 15_000L

    /**
     * No time limit on the whole request: a long video over a slow link takes as long as it takes.
     */
    const val IDLE_TIMEOUT_MS = 60_000L

    fun defaultHttpClient(): HttpClient = HttpClient {
      install(HttpTimeout) {
        connectTimeoutMillis = CONNECT_TIMEOUT_MS
        socketTimeoutMillis = IDLE_TIMEOUT_MS
      }
    }
  }
}
