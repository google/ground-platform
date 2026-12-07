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

import com.google.cloud.storage.BlobId
import com.google.cloud.storage.BlobInfo
import com.google.cloud.storage.HttpMethod
import com.google.cloud.storage.Storage
import com.google.cloud.storage.Storage.SignUrlOption
import com.google.cloud.storage.StorageOptions
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A [MediaStore] in a Cloud Storage [bucket], under [prefix] (so the bucket can hold other data):
 * the object of key `surveys/<survey ID>/<hash>` is `<prefix>/surveys/<survey ID>/<hash>`.
 *
 * URLs are V4 signed URLs. Signing needs credentials that can sign: a service account key, or, as
 * on Cloud Run, a service account allowed to sign as itself (`iam.serviceAccounts.signBlob`, which
 * the Service Account Token Creator role on itself grants). Without that, the first URL fails.
 */
class GcsMediaStore(
  private val bucket: String,
  prefix: String,
  private val storage: Storage = StorageOptions.getDefaultInstance().service,
  private val urlLifetimeMinutes: Long = DEFAULT_URL_LIFETIME_MINUTES,
) : MediaStore {
  private val objectPrefix = prefix.trim('/').let { if (it.isEmpty()) "" else "$it/" }
  private val uriPrefix = "gs://$bucket/$objectPrefix"

  override fun uriOf(key: String): String = uriPrefix + key

  override fun keyOf(uri: String): String? =
    uri.takeIf { it.startsWith(uriPrefix) }?.removePrefix(uriPrefix)

  override suspend fun sizeOf(key: String): Long? =
    withContext(Dispatchers.IO) { storage.get(blobId(key))?.size }

  override suspend fun uploadUrl(key: String, contentType: String): String =
    withContext(Dispatchers.IO) {
      storage
        .signUrl(
          BlobInfo.newBuilder(blobId(key)).setContentType(contentType).build(),
          urlLifetimeMinutes,
          TimeUnit.MINUTES,
          SignUrlOption.httpMethod(HttpMethod.PUT),
          // The upload must declare the content type the URL was signed for.
          SignUrlOption.withContentType(),
          SignUrlOption.withV4Signature(),
        )
        .toString()
    }

  override suspend fun downloadUrl(key: String): String =
    withContext(Dispatchers.IO) {
      storage
        .signUrl(
          BlobInfo.newBuilder(blobId(key)).build(),
          urlLifetimeMinutes,
          TimeUnit.MINUTES,
          SignUrlOption.httpMethod(HttpMethod.GET),
          SignUrlOption.withV4Signature(),
        )
        .toString()
    }

  override suspend fun delete(key: String) {
    withContext(Dispatchers.IO) { storage.delete(blobId(key)) }
  }

  private fun blobId(key: String): BlobId = BlobId.of(bucket, objectPrefix + key)

  private companion object {
    const val DEFAULT_URL_LIFETIME_MINUTES = 15L
  }
}
