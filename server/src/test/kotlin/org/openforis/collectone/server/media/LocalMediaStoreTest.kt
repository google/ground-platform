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

import com.linecorp.armeria.server.Server
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** Media on the server's own disk, served at signed URLs ([LocalMediaStore]). */
class LocalMediaStoreTest {
  private class MutableClock(var now: Instant) : Clock() {
    override fun instant() = now

    override fun getZone() = ZoneOffset.UTC

    override fun withZone(zone: java.time.ZoneId?) = this
  }

  private val directory = Files.createTempDirectory("collect-one-local-media")
  private val clock = MutableClock(Instant.parse("2026-12-01T10:00:00Z"))
  // HTTP/1.1: the server answers a refused upload without reading its body. Over HTTP/2 it then
  // resets the stream, and this client reports a reset that arrives while it is still sending the
  // body as an IOException in place of the status the server sent.
  private val http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()
  private var server: Server? = null
  private val key = "surveys/survey-1/" + "ab".repeat(32)

  /** A store served by a server on a free port. */
  private fun startStore(): LocalMediaStore {
    // The store needs the server's URL and the server needs the store's service: reserve the port.
    val port = java.net.ServerSocket(0).use { it.localPort }
    val store = LocalMediaStore(directory, "http://127.0.0.1:$port", clock, Duration.ofMinutes(15))
    server =
      Server.builder()
        .http(port)
        .route()
        .pathPrefix(LocalMediaStore.PATH_PREFIX)
        .maxRequestLength(LocalMediaStore.MAX_UPLOAD_BYTES)
        .build(store.httpService)
        .build()
        .also { it.start().join() }
    return store
  }

  private val extraServers = mutableListOf<Server>()

  @AfterTest
  fun stop() {
    extraServers.forEach { it.stop().join() }
    server?.stop()?.join()
    directory.toFile().deleteRecursively()
  }

  private fun put(url: String, body: String, contentType: String = "image/jpeg"): Int =
    http
      .send(
        HttpRequest.newBuilder(URI(url))
          .header("Content-Type", contentType)
          .PUT(HttpRequest.BodyPublishers.ofString(body))
          .build(),
        HttpResponse.BodyHandlers.discarding(),
      )
      .statusCode()

  private fun get(url: String): HttpResponse<String> =
    http.send(HttpRequest.newBuilder(URI(url)).GET().build(), HttpResponse.BodyHandlers.ofString())

  @Test
  fun anUploadedObject_isStoredAndServedWithItsType() = runTest {
    val store = startStore()
    assertNull(store.sizeOf(key))

    assertEquals(200, put(store.uploadUrl(key, "image/jpeg"), "jpeg bytes"))

    assertEquals(10L, store.sizeOf(key))
    val response = get(store.downloadUrl(key))
    assertEquals(200, response.statusCode())
    assertEquals("jpeg bytes", response.body())
    assertEquals("image/jpeg", response.headers().firstValue("content-type").orElse(""))
    assertEquals("*", response.headers().firstValue("access-control-allow-origin").orElse(""))
  }

  @Test
  fun uploadingAgain_replacesTheObject() = runTest {
    val store = startStore()
    put(store.uploadUrl(key, "image/jpeg"), "cut sho")

    assertEquals(200, put(store.uploadUrl(key, "image/jpeg"), "the whole file"))

    assertEquals("the whole file", get(store.downloadUrl(key)).body())
  }

  @Test
  fun aUrlOnlyAllowsWhatItWasSignedFor() = runTest {
    val store = startStore()
    val upload = store.uploadUrl(key, "image/jpeg")
    put(upload, "jpeg bytes")
    val download = store.downloadUrl(key)

    // Another object, another method, another content type, or a changed expiry.
    assertEquals(403, get(download.replace("abab", "cdcd")).statusCode())
    assertEquals(403, put(download, "overwritten"))
    assertEquals(403, get(upload).statusCode())
    assertEquals(400, put(upload, "html", contentType = "text/html"))
    assertEquals(
      403,
      put(upload.replace("type=image%2Fjpeg", "type=text%2Fhtml"), "html", "text/html"),
    )
    assertEquals(
      403,
      get(download.replace(Regex("expires=\\d+"), "expires=99999999999")).statusCode(),
    )
    assertEquals(403, get(download.substringBefore("&signature=")).statusCode())
    assertEquals("jpeg bytes", get(download).body())
  }

  @Test
  fun urlsExpire() = runTest {
    val store = startStore()
    val upload = store.uploadUrl(key, "image/jpeg")
    put(upload, "jpeg bytes")
    val download = store.downloadUrl(key)

    clock.now = clock.now.plus(Duration.ofMinutes(16))

    assertEquals(403, get(download).statusCode())
    assertEquals(403, put(upload, "late"))
    assertEquals("jpeg bytes", get(store.downloadUrl(key)).body())
  }

  @Test
  fun urlsOfAnotherStoreInstance_areRefused() = runTest {
    // Each store signs with its own key.
    val store = startStore()
    val other = LocalMediaStore(directory, store.downloadUrl(key).substringBefore("/media/"), clock)

    assertEquals(403, put(other.uploadUrl(key, "image/jpeg"), "forged"))
    assertNull(store.sizeOf(key))
  }

  @Test
  fun keysCannotLeaveTheDirectory() = runTest {
    val store = startStore()
    val outside = "../outside.txt"

    assertNull(store.sizeOf(outside))
    // Refused by the store, or before it by the server, which rejects paths with `..`.
    val status = put(store.uploadUrl(outside, "text/plain"), "escaped", "text/plain")
    assertTrue(status == 403 || status == 400, "status $status")
    assertEquals(false, Files.exists(directory.resolveSibling("outside.txt")))
  }

  @Test
  fun aDownloadOfAMissingObject_isNotFound() = runTest {
    val store = startStore()

    assertEquals(404, get(store.downloadUrl(key)).statusCode())
  }

  @Test
  fun delete_removesTheObject() = runTest {
    val store = startStore()
    put(store.uploadUrl(key, "image/jpeg"), "jpeg bytes")

    store.delete(key)
    store.delete(key)

    assertNull(store.sizeOf(key))
    assertEquals(404, get(store.downloadUrl(key)).statusCode())
  }

  @Test
  fun selfCheck_passesOnAWorkingStore_andLeavesNothingBehind() = runTest {
    val store = startStore()

    val result = MediaStoreSelfCheck(store).run()

    assertNull(result.problem)
    assertEquals(
      emptyList(),
      Files.walk(directory).use { files -> files.filter(Files::isRegularFile).toList() },
    )
  }

  @Test
  fun selfCheck_reportsAStoreThatServesObjectsWithoutASignedUrl() = runTest {
    val store = startStore()

    val result = MediaStoreSelfCheck(PublicReads(store, directory)).run()

    assertEquals("the object is readable without a signed URL", result.problem)
  }

  @Test
  fun selfCheck_reportsAStoreThatCannotBeReached() = runTest {
    // Nothing listens at this store's URL.
    val unreachable = LocalMediaStore(directory, "http://127.0.0.1:1", clock)

    val result = MediaStoreSelfCheck(unreachable).run()

    assertTrue(result.problem.orEmpty().contains("Exception"), result.problem)
  }

  @Test
  fun selfCheck_reportsAStoreThatCannotSign() = runTest {
    val store = startStore()
    val cannotSign =
      object : MediaStore by store {
        override suspend fun uploadUrl(key: String, contentType: String): String =
          error("Signing key not provided")
      }

    val result = MediaStoreSelfCheck(cannotSign).run()

    assertEquals("IllegalStateException: Signing key not provided", result.problem)
  }

  /**
   * [store], except that its download URLs point at a second server that serves the directory's
   * files to anyone, signed or not: what a publicly readable bucket does.
   */
  private inner class PublicReads(
    private val store: LocalMediaStore,
    directory: java.nio.file.Path,
  ) : MediaStore by store {
    private val publicPort = java.net.ServerSocket(0).use { it.localPort }

    init {
      extraServers +=
        Server.builder()
          .http(publicPort)
          .serviceUnder("/", com.linecorp.armeria.server.file.FileService.of(directory))
          .build()
          .also { it.start().join() }
    }

    override suspend fun downloadUrl(key: String) =
      "http://127.0.0.1:$publicPort/$key?" + store.downloadUrl(key).substringAfter('?')
  }

  @Test
  fun uris_roundTripToKeys() {
    val store = LocalMediaStore(directory, "http://localhost:1", clock)

    assertEquals(key, store.keyOf(store.uriOf(key)))
    assertNull(store.keyOf("gs://bucket/$key"))
  }
}
