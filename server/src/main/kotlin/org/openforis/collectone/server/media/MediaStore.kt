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

/**
 * Where the server keeps the media of submissions (photos, video, audio, files), and how clients
 * reach it: through short-lived signed URLs, so that media goes straight between the client and the
 * storage and never through an RPC.
 *
 * Objects are named by a [key] that the server builds ([MediaTransfers]); implementations only
 * store and sign.
 */
interface MediaStore {
  /** The URI that names the object [key] in this store, as records and clients refer to it. */
  fun uriOf(key: String): String

  /** The key of the object [uri] names, or null if [uri] isn't one of this store's. */
  fun keyOf(uri: String): String?

  /** The size in bytes of the stored object [key], or null if there is none. */
  suspend fun sizeOf(key: String): Long?

  /**
   * A URL that accepts one `PUT` of the object [key], with the `Content-Type` header set to
   * [contentType], until it expires.
   */
  suspend fun uploadUrl(key: String, contentType: String): String

  /** A URL that answers `GET` with the object [key], until it expires. */
  suspend fun downloadUrl(key: String): String

  /** Deletes the object [key], if it is stored. */
  suspend fun delete(key: String)
}
