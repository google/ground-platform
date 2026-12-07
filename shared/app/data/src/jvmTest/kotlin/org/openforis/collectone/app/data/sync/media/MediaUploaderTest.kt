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
package org.openforis.collectone.app.data.sync.media

import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.openforis.collectone.app.client.grpc.GrpcWebException
import org.openforis.collectone.app.data.datasource.local.attachments.FileSubmissionAttachmentRepository
import org.openforis.collectone.app.domain.repository.PendingMediaUpload
import org.openforis.collectone.core.forms.media.MediaAttachment
import org.openforis.collectone.core.forms.media.MediaContent

/** Uploading the media of submissions from the device ([MediaUploader]). */
class MediaUploaderTest {
  private val directory = Files.createTempDirectory("collect-one-media-uploader").toFile()
  private val repository =
    FileSubmissionAttachmentRepository(FileSystem.SYSTEM, directory.toOkioPath() / "media")

  /** A server and its storage: files by hash, as their bytes. */
  private class FakeStorage : MediaUploadPreparer, MediaHttpUploader {
    val stored = mutableMapOf<String, String>()
    val calls = mutableListOf<String>()
    var prepareFailure: GrpcWebException? = null
    var putFailure: MediaUploadException? = null

    /** Whether a `PUT` stores the file; false models an upload the storage silently drops. */
    var storesUploads = true

    override suspend fun prepare(upload: PendingMediaUpload): PreparedMediaUpload {
      calls += "prepare ${upload.fileName}"
      prepareFailure?.let { throw it }
      val exists = stored[upload.sha256]?.length?.toLong() == upload.sizeBytes
      return PreparedMediaUpload(if (exists) "" else "https://storage/${upload.sha256}", exists)
    }

    override suspend fun put(url: String, contentType: String, content: MediaContent) {
      calls += "put $url as $contentType"
      putFailure?.let { throw it }
      if (storesUploads) stored[url.substringAfterLast('/')] = content.readByteString().utf8()
    }
  }

  private val storage = FakeStorage()
  private val uploader = MediaUploader(repository, storage, storage)

  @AfterTest
  fun deleteFiles() {
    directory.deleteRecursively()
  }

  private fun save(submissionId: String, vararg files: Pair<String, String>) = runBlocking {
    repository.save(
      submissionId,
      "survey-1",
      files.map { (name, text) -> MediaAttachment(name, "image/jpeg", text.encodeUtf8()) },
    )
  }

  private fun pending() = runBlocking { repository.pendingUploads().map { it.fileName } }

  @Test
  fun aFile_isPrepared_sent_confirmed_andThenDeletedFromTheDevice() = runBlocking {
    save("sub-1", "leaf.jpg" to "jpeg bytes")
    val sha = repository.pendingUploads().single().sha256

    assertEquals(1, uploader.uploadPending())

    assertEquals(mapOf(sha to "jpeg bytes"), storage.stored)
    assertEquals(
      listOf("prepare leaf.jpg", "put https://storage/$sha as image/jpeg", "prepare leaf.jpg"),
      storage.calls,
    )
    assertTrue(pending().isEmpty())
    assertTrue(repository.attachmentsOf("sub-1").isEmpty())
  }

  @Test
  fun aFileTheServerAlreadyHolds_isNotSentAgain() = runBlocking {
    // An earlier run uploaded it but was interrupted before recording that.
    save("sub-1", "leaf.jpg" to "jpeg bytes")
    storage.stored[repository.pendingUploads().single().sha256] = "jpeg bytes"

    assertEquals(1, uploader.uploadPending())

    assertEquals(listOf("prepare leaf.jpg"), storage.calls)
    assertTrue(pending().isEmpty())
  }

  @Test
  fun everyWaitingFile_isUploaded() = runBlocking {
    save("sub-1", "leaf.jpg" to "one", "bark.jpg" to "two")
    save("sub-2", "leaf.jpg" to "three")

    assertEquals(3, uploader.uploadPending())

    assertEquals(setOf("one", "two", "three"), storage.stored.values.toSet())
    assertTrue(pending().isEmpty())
    assertEquals(0, uploader.uploadPending())
  }

  @Test
  fun aServerThatRefuses_leavesTheFilesForTheNextRun() = runBlocking {
    save("sub-1", "leaf.jpg" to "one", "bark.jpg" to "two")
    storage.prepareFailure = GrpcWebException(status = 14, path = "/PrepareMediaUpload", null)

    assertEquals(0, uploader.uploadPending())

    // One failure ends the run.
    assertEquals(1, storage.calls.size)
    assertEquals(2, pending().size)
    storage.prepareFailure = null
    assertEquals(2, uploader.uploadPending())
    assertTrue(pending().isEmpty())
  }

  @Test
  fun aFailedUpload_keepsTheFileOnTheDevice() = runBlocking {
    save("sub-1", "leaf.jpg" to "jpeg bytes")
    storage.putFailure = MediaUploadException("No connection")

    assertEquals(0, uploader.uploadPending())

    assertEquals(listOf("leaf.jpg"), pending())
    assertEquals("jpeg bytes", repository.attachmentsOf("sub-1").single().bytes.utf8())
  }

  @Test
  fun anUploadTheServerDoesNotConfirm_keepsTheFileOnTheDevice() = runBlocking {
    // The storage answered OK but holds nothing (or a truncated file).
    save("sub-1", "leaf.jpg" to "jpeg bytes")
    storage.storesUploads = false

    assertEquals(0, uploader.uploadPending())

    assertEquals(listOf("leaf.jpg"), pending())
    assertEquals(3, storage.calls.size)
  }

  @Test
  fun filesUploadedBeforeAFailure_stayUploaded() = runBlocking {
    save("sub-1", "leaf.jpg" to "one")
    assertEquals(1, uploader.uploadPending())
    save("sub-2", "leaf.jpg" to "two")
    storage.putFailure = MediaUploadException("No connection")

    assertEquals(0, uploader.uploadPending())

    assertEquals(listOf("one"), storage.stored.values.toList())
    assertEquals(listOf("leaf.jpg"), pending())
  }
}
