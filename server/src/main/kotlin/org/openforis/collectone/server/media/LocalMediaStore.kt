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

import com.linecorp.armeria.common.HttpMethod
import com.linecorp.armeria.common.HttpRequest
import com.linecorp.armeria.common.HttpResponse
import com.linecorp.armeria.common.HttpStatus
import com.linecorp.armeria.common.MediaType
import com.linecorp.armeria.common.ResponseHeaders
import com.linecorp.armeria.server.HttpService
import com.linecorp.armeria.server.ServiceRequestContext
import com.linecorp.armeria.server.file.HttpFile
import java.net.URLEncoder
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.time.Duration
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A [MediaStore] in a directory of the server's own disk, for servers without cloud storage: local
 * development and tests. The server serves the objects itself ([httpService], mounted under
 * [PATH_PREFIX]) at URLs that carry an expiry time and an HMAC signature of what they allow, like
 * the signed URLs of cloud storage.
 *
 * The signing key is made up when the store is created, so URLs don't outlive the server process;
 * they are short-lived anyway.
 */
class LocalMediaStore(
  private val directory: Path,
  /** The URL clients reach this server at, without a trailing slash. */
  private val serverUrl: String,
  private val clock: Clock = Clock.systemUTC(),
  private val urlLifetime: Duration = Duration.ofMinutes(15),
  private val signingKey: ByteArray = ByteArray(KEY_BYTES).also(SecureRandom()::nextBytes),
) : MediaStore {

  override fun uriOf(key: String): String = URI_PREFIX + key

  override fun keyOf(uri: String): String? =
    uri.takeIf { it.startsWith(URI_PREFIX) }?.removePrefix(URI_PREFIX)

  override suspend fun sizeOf(key: String): Long? =
    withContext(Dispatchers.IO) { fileOf(key)?.takeIf(Files::isRegularFile)?.let(Files::size) }

  override suspend fun uploadUrl(key: String, contentType: String): String =
    signedUrl(HttpMethod.PUT, key, contentType)

  override suspend fun downloadUrl(key: String): String = signedUrl(HttpMethod.GET, key, "")

  override suspend fun delete(key: String) {
    withContext(Dispatchers.IO) {
      fileOf(key)?.let { file ->
        Files.deleteIfExists(file)
        Files.deleteIfExists(typeFileOf(file))
      }
    }
  }

  private fun signedUrl(method: HttpMethod, key: String, contentType: String): String {
    val expires = clock.instant().plus(urlLifetime).epochSecond
    val signature = sign(method, key, contentType, expires)
    val type = URLEncoder.encode(contentType, UTF_8)
    return "$serverUrl$PATH_PREFIX$key?expires=$expires&type=$type&signature=$signature"
  }

  private fun sign(method: HttpMethod, key: String, contentType: String, expires: Long): String {
    val mac = Mac.getInstance(HMAC).apply { init(SecretKeySpec(signingKey, HMAC)) }
    val text = listOf(method.name, key, contentType, expires.toString()).joinToString("\n")
    return mac.doFinal(text.toByteArray(UTF_8)).joinToString("") { "%02x".format(it) }
  }

  /** The file of the object [key], or null for a key that would leave the [directory]. */
  private fun fileOf(key: String): Path? {
    val root = directory.toAbsolutePath().normalize()
    return root.resolve(key).normalize().takeIf { it.startsWith(root) && it != root }
  }

  private fun typeFileOf(file: Path): Path = file.resolveSibling(file.fileName.toString() + ".type")

  /**
   * Serves the objects: `PUT` stores the request body as the object the URL names, `GET` and `HEAD`
   * answer with it. Mount it under [PATH_PREFIX]. A URL that is expired, or whose signature doesn't
   * match its method, object, and content type, is refused with `403`.
   */
  val httpService: HttpService = HttpService { ctx, request -> serve(ctx, request) }

  private fun serve(ctx: ServiceRequestContext, request: HttpRequest): HttpResponse {
    val key = ctx.path().removePrefix(PATH_PREFIX)
    val query = ctx.queryParams()
    val contentType = query.get("type").orEmpty()
    val expires = query.get("expires")?.toLongOrNull() ?: 0L
    // A download URL also serves HEAD.
    val signedMethod = if (request.method() == HttpMethod.HEAD) HttpMethod.GET else request.method()
    val expected = sign(signedMethod, key, contentType, expires)
    val isSigned =
      MessageDigest.isEqual(
        expected.toByteArray(UTF_8),
        query.get("signature").orEmpty().toByteArray(UTF_8),
      )
    val file = fileOf(key)
    return when {
      !isSigned || expires < clock.instant().epochSecond || file == null ->
        HttpResponse.of(HttpStatus.FORBIDDEN)
      request.method() == HttpMethod.PUT -> store(ctx, request, file, contentType)
      else -> read(ctx, request, file)
    }
  }

  private fun store(
    ctx: ServiceRequestContext,
    request: HttpRequest,
    file: Path,
    contentType: String,
  ): HttpResponse {
    if (request.contentType()?.toString() != contentType) {
      return HttpResponse.of(HttpStatus.BAD_REQUEST, MediaType.PLAIN_TEXT_UTF_8, WRONG_TYPE)
    }
    Files.createDirectories(file.parent)
    val partial = Files.createTempFile(file.parent, "upload", ".partial")
    // Streamed to disk, so a long video doesn't have to fit in memory.
    val stored =
      request
        .split()
        .body()
        .writeTo({ it }, partial)
        .thenApplyAsync(
          {
            Files.writeString(typeFileOf(file), contentType)
            Files.move(partial, file, StandardCopyOption.REPLACE_EXISTING)
            HttpResponse.of(HttpStatus.OK)
          },
          ctx.blockingTaskExecutor(),
        )
    return HttpResponse.of(
      stored.exceptionally {
        Files.deleteIfExists(partial)
        HttpResponse.of(HttpStatus.INTERNAL_SERVER_ERROR)
      }
    )
  }

  private fun read(ctx: ServiceRequestContext, request: HttpRequest, file: Path): HttpResponse {
    if (!Files.isRegularFile(file)) return HttpResponse.of(HttpStatus.NOT_FOUND)
    val typeFile = typeFileOf(file)
    val contentType =
      if (Files.isRegularFile(typeFile)) Files.readString(typeFile) else OCTET_STREAM
    return HttpFile.builder(file)
      .setHeader("content-type", contentType)
      .build()
      .asService()
      .serve(ctx, request)
      .mapHeaders { headers ->
        // Web clients on other origins read media with fetch().
        ResponseHeaders.builder().add(headers).add("access-control-allow-origin", "*").build()
      }
  }

  companion object {
    /** The path this store's [httpService] is mounted under. */
    const val PATH_PREFIX = "/media/objects/"

    /** The largest upload the service accepts; the route's request length limit. */
    const val MAX_UPLOAD_BYTES = MediaTransfers.MAX_BYTE_SIZE

    private const val URI_PREFIX = "local-media://"
    private const val HMAC = "HmacSHA256"
    private const val KEY_BYTES = 32
    private const val OCTET_STREAM = "application/octet-stream"
    private const val WRONG_TYPE = "Content-Type doesn't match the upload URL"
  }
}
