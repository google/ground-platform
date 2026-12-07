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
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.runBlocking
import okio.Buffer
import okio.Source
import org.openforis.collectone.app.data.sync.media.MediaUploadException
import org.openforis.collectone.core.forms.media.MediaContent

/** Sending a file to a signed upload URL ([KtorMediaHttpUploader]). */
class KtorMediaHttpUploaderTest {
  /** A megabyte-sized file that can only be read as a stream. */
  private class StreamOnlyContent(private val size: Int) : MediaContent {
    override val sizeBytes: Long = size.toLong()

    override fun source(): Source = Buffer().write(ByteArray(size) { (it % 251).toByte() })

    override fun readByteString() = error("An upload must stream its content")
  }

  @Test
  fun put_streamsTheFileWithItsTypeAndLength() = runBlocking {
    var received: ByteArray? = null
    var method: HttpMethod? = null
    var type: String? = null
    var length: String? = null
    val engine = MockEngine { request ->
      method = request.method
      type = request.body.contentType?.toString()
      length = request.body.contentLength?.toString()
      received = request.body.toByteArray()
      respond("", HttpStatusCode.OK)
    }
    val size = 1_000_003

    KtorMediaHttpUploader(HttpClient(engine))
      .put("https://storage.example.org/object?signature=abc", "video/mp4", StreamOnlyContent(size))

    assertEquals(HttpMethod.Put, method)
    assertEquals("video/mp4", type)
    assertEquals(size.toString(), length)
    assertEquals(size, received?.size)
    assertEquals(ByteArray(size) { (it % 251).toByte() }.toList(), received?.toList())
    assertEquals(
      "https://storage.example.org/object?signature=abc",
      engine.requestHistory.single().url.toString(),
    )
    assertEquals(null, engine.requestHistory.single().headers[HttpHeaders.Authorization])
  }

  @Test
  fun aRefusal_isAFailedUpload() = runBlocking {
    val engine = MockEngine { respond("SignatureDoesNotMatch", HttpStatusCode.Forbidden) }

    val failure =
      assertFailsWith<MediaUploadException> {
        KtorMediaHttpUploader(HttpClient(engine))
          .put("https://storage.example.org/object", "image/jpeg", StreamOnlyContent(10))
      }

    assertEquals("Media storage answered 403 Forbidden", failure.message)
  }

  @Test
  fun aConnectionThatFails_isAFailedUpload() = runBlocking {
    val engine = MockEngine { throw IOException("Connection reset") }

    val failure =
      assertFailsWith<MediaUploadException> {
        KtorMediaHttpUploader(HttpClient(engine))
          .put("https://storage.example.org/object", "image/jpeg", StreamOnlyContent(10))
      }

    assertEquals("Connection reset", failure.cause?.message)
  }
}
