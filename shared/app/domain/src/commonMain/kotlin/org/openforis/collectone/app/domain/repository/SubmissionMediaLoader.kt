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
package org.openforis.collectone.app.domain.repository

/**
 * Resolved media source ready for previewing or playback.
 * - [localBytes]: encoded bytes available locally (e.g. captured on this device or browser).
 * - [downloadUrl]: short-lived signed HTTP(S) URL for streaming/downloading from the server.
 * - [localFilePath]: absolute path on the local filesystem (Android/iOS), avoiding loading large
 *   videos into memory.
 */
data class ResolvedMediaSource(
  val fileName: String,
  val mimeType: String,
  val localBytes: ByteArray? = null,
  val downloadUrl: String? = null,
  val localFilePath: String? = null,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is ResolvedMediaSource) return false
    return fileName == other.fileName &&
      mimeType == other.mimeType &&
      downloadUrl == other.downloadUrl &&
      localFilePath == other.localFilePath &&
      (localBytes?.contentEquals(other.localBytes) ?: (other.localBytes == null))
  }

  override fun hashCode(): Int {
    var result = fileName.hashCode()
    result = HASH_MULTIPLIER * result + mimeType.hashCode()
    result = HASH_MULTIPLIER * result + (localBytes?.contentHashCode() ?: 0)
    result = HASH_MULTIPLIER * result + (downloadUrl?.hashCode() ?: 0)
    result = HASH_MULTIPLIER * result + (localFilePath?.hashCode() ?: 0)
    return result
  }

  private companion object {
    const val HASH_MULTIPLIER = 31
  }
}

/**
 * Resolves submission media attachments (photos, videos, audio) for previewing and playback,
 * checking local device storage first and falling back to `DataService.GetMediaDownloadUrl`.
 */
interface SubmissionMediaLoader {
  /** Resolves local bytes/path or a remote signed download URL for an attachment. Never throws. */
  suspend fun resolve(
    submissionId: String,
    fileName: String,
    mimeType: String,
    sha256: String,
  ): ResolvedMediaSource?

  /** Downloads the raw bytes of a remote URL (for photo thumbnails and lightbox). Never throws. */
  suspend fun fetchBytes(downloadUrl: String): ByteArray?

  /** A [SubmissionMediaLoader] that loads nothing (used in tests and offline previews). */
  object None : SubmissionMediaLoader {
    override suspend fun resolve(
      submissionId: String,
      fileName: String,
      mimeType: String,
      sha256: String,
    ): ResolvedMediaSource? = null

    override suspend fun fetchBytes(downloadUrl: String): ByteArray? = null
  }
}
