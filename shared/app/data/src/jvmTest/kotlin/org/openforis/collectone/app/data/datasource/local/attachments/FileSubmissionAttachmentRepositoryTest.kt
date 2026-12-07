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
package org.openforis.collectone.app.data.datasource.local.attachments

import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toOkioPath
import org.openforis.collectone.core.forms.media.FileMediaContent
import org.openforis.collectone.core.forms.media.MediaAttachment

/** Submission media kept in the device's file system ([FileSubmissionAttachmentRepository]). */
class FileSubmissionAttachmentRepositoryTest {
  private val fileSystem = FileSystem.SYSTEM
  private val directory = Files.createTempDirectory("collect-one-attachments").toFile()
  private val root: Path = directory.toOkioPath() / "submission_media"
  private val captures: Path = directory.toOkioPath() / "media_capture"

  @AfterTest
  fun deleteFiles() {
    directory.deleteRecursively()
  }

  /** The repository as a new app launch sees it. */
  private fun launch() = FileSubmissionAttachmentRepository(fileSystem, root)

  /** A capture in a file the attachment owns, as the Android and iOS apps make them. */
  private fun captured(name: String, text: String, durationMillis: Long? = null): MediaAttachment {
    fileSystem.createDirectories(captures)
    val file = captures / "capture_$name"
    fileSystem.write(file) { writeUtf8(text) }
    return MediaAttachment(
      fileName = name,
      mimeType = if (name.endsWith(".mp4")) "video/mp4" else "image/jpeg",
      content = FileMediaContent(fileSystem, file, ownsFile = true),
      capturedAtEpochMillis = 1_767_225_600_000L,
      durationMillis = durationMillis,
      widthPx = 1024,
      heightPx = 768,
    )
  }

  private fun inMemory(name: String, text: String) =
    MediaAttachment(name, "image/jpeg", text.encodeUtf8())

  private fun captureFiles(): List<Path> =
    if (fileSystem.exists(captures)) fileSystem.list(captures) else emptyList()

  @Test
  fun savedAttachments_surviveARestartWithTheirMetadata() = runBlocking {
    launch()
      .save(
        "sub-1",
        SURVEY,
        listOf(captured("leaf.jpg", "jpeg"), captured("walk.mp4", "mp4", 4_200L)),
      )

    val restored = launch().attachmentsOf("sub-1")

    assertEquals(listOf("leaf.jpg", "walk.mp4"), restored.map { it.fileName })
    assertEquals(listOf("image/jpeg", "video/mp4"), restored.map { it.mimeType })
    assertEquals(listOf("jpeg", "mp4"), restored.map { it.bytes.utf8() })
    val video = restored.last()
    assertEquals(1_767_225_600_000L, video.capturedAtEpochMillis)
    assertEquals(4_200L, video.durationMillis)
    assertEquals(1024 to 768, video.widthPx to video.heightPx)
    assertEquals(null, restored.first().durationMillis)
  }

  @Test
  fun save_movesCaptureFilesInsteadOfCopyingThem() = runBlocking {
    val attachment = captured("walk.mp4", "a long video")

    launch().save("sub-1", SURVEY, listOf(attachment))

    assertTrue(captureFiles().isEmpty())
    // The attachment the form still holds reads from the store, and no longer owns the file.
    assertEquals("a long video", attachment.bytes.utf8())
    attachment.content.discard()
    assertEquals("a long video", launch().attachmentsOf("sub-1").single().bytes.utf8())
  }

  @Test
  fun savedFiles_waitToBeUploaded_withTheirHashAndSize() = runBlocking {
    launch().save("sub-1", SURVEY, listOf(captured("leaf.jpg", "abc"), captured("walk.mp4", "mp4")))

    val pending = launch().pendingUploads()

    assertEquals(listOf("leaf.jpg", "walk.mp4"), pending.map { it.fileName })
    val leaf = pending.first()
    assertEquals("sub-1", leaf.submissionId)
    assertEquals(SURVEY, leaf.surveyId)
    assertEquals("image/jpeg", leaf.mimeType)
    assertEquals(3L, leaf.sizeBytes)
    // SHA-256 of "abc".
    assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", leaf.sha256)
    assertEquals("abc", leaf.content.readByteString().utf8())
  }

  @Test
  fun anUploadedFile_isDeletedHere_andNoLongerWaits() = runBlocking {
    val repository = launch()
    repository.save(
      "sub-1",
      SURVEY,
      listOf(captured("leaf.jpg", "jpeg"), captured("walk.mp4", "mp4")),
    )

    repository.markUploaded("sub-1", "leaf.jpg")
    repository.markUploaded("sub-1", "leaf.jpg")
    repository.markUploaded("sub-1", "no-such-file.jpg")
    repository.markUploaded("no-such-submission", "leaf.jpg")

    assertFalse(fileSystem.exists(root / "sub-1" / "leaf.jpg"))
    assertEquals(listOf("walk.mp4"), launch().pendingUploads().map { it.fileName })
    assertEquals(listOf("walk.mp4"), launch().attachmentsOf("sub-1").map { it.fileName })
    // Once everything is uploaded nothing waits, and the manifest stays as a record.
    repository.markUploaded("sub-1", "walk.mp4")
    assertTrue(launch().pendingUploads().isEmpty())
    assertTrue(fileSystem.exists(root / "sub-1" / "manifest.json"))
  }

  @Test
  fun pendingUploads_coverEverySubmission_andSkipUnreadableOnes() = runBlocking {
    val repository = launch()
    assertTrue(repository.pendingUploads().isEmpty())
    repository.save("sub-1", SURVEY, listOf(captured("leaf.jpg", "first")))
    repository.save("sub-2", "survey-2", listOf(captured("leaf.jpg", "second")))
    repository.save("sub-3", SURVEY, listOf(captured("leaf.jpg", "third")))
    fileSystem.write(root / "sub-3" / "manifest.json") { writeUtf8("not json {") }

    val pending = repository.pendingUploads()

    assertEquals(
      setOf("sub-1" to SURVEY, "sub-2" to "survey-2"),
      pending.map { it.submissionId to it.surveyId }.toSet(),
    )
  }

  @Test
  fun mediaSavedBeforeUploadsExisted_staysOnTheDevice() = runBlocking {
    // A manifest of an earlier version: no survey, no hashes.
    fileSystem.createDirectories(root / "sub-old")
    fileSystem.write(root / "sub-old" / "leaf.jpg") { writeUtf8("jpeg") }
    fileSystem.write(root / "sub-old" / "manifest.json") {
      writeUtf8("""{"attachments":[{"fileName":"leaf.jpg","mimeType":"image/jpeg"}]}""")
    }

    assertTrue(launch().pendingUploads().isEmpty())
    assertEquals("jpeg", launch().attachmentsOf("sub-old").single().bytes.utf8())
  }

  @Test
  fun save_copiesContentThatIsNotAFile() = runBlocking {
    launch().save("sub-1", SURVEY, listOf(inMemory("leaf.jpg", "jpeg in memory")))

    assertEquals("jpeg in memory", launch().attachmentsOf("sub-1").single().bytes.utf8())
  }

  @Test
  fun submissions_keepTheirOwnAttachments() = runBlocking {
    val repository = launch()
    repository.save("sub-1", SURVEY, listOf(captured("leaf.jpg", "first")))
    repository.save("sub-2", SURVEY, listOf(captured("leaf.jpg", "second")))

    assertEquals("first", repository.attachmentsOf("sub-1").single().bytes.utf8())
    assertEquals("second", repository.attachmentsOf("sub-2").single().bytes.utf8())
    assertTrue(repository.attachmentsOf("sub-3").isEmpty())
  }

  @Test
  fun savingAgain_replacesWhatWasSaved() = runBlocking {
    val repository = launch()
    repository.save("sub-1", SURVEY, listOf(captured("old.jpg", "old"), captured("kept.jpg", "v1")))

    repository.save("sub-1", SURVEY, listOf(captured("kept.jpg", "v2"), captured("new.jpg", "new")))

    val saved = repository.attachmentsOf("sub-1")
    assertEquals(listOf("kept.jpg", "new.jpg"), saved.map { it.fileName })
    assertEquals(listOf("v2", "new"), saved.map { it.bytes.utf8() })
    assertFalse(fileSystem.exists(root / "sub-1" / "old.jpg"))
  }

  @Test
  fun savingTheSameAttachmentsAgain_keepsThem() = runBlocking {
    // A submission that is retried after its media was already moved in.
    val repository = launch()
    val attachments = listOf(captured("leaf.jpg", "jpeg"))
    repository.save("sub-1", SURVEY, attachments)

    repository.save("sub-1", SURVEY, attachments)

    assertEquals("jpeg", repository.attachmentsOf("sub-1").single().bytes.utf8())
  }

  @Test
  fun delete_removesOneSubmissionsAttachments() = runBlocking {
    val repository = launch()
    repository.save("sub-1", SURVEY, listOf(captured("leaf.jpg", "first")))
    repository.save("sub-2", SURVEY, listOf(captured("leaf.jpg", "second")))

    repository.delete("sub-1")
    repository.delete("never-saved")

    assertTrue(launch().attachmentsOf("sub-1").isEmpty())
    assertFalse(fileSystem.exists(root / "sub-1"))
    assertEquals("second", launch().attachmentsOf("sub-2").single().bytes.utf8())
  }

  @Test
  fun deleteAll_removesEverySubmissionsAttachments() = runBlocking {
    val repository = launch()
    repository.save("sub-1", SURVEY, listOf(captured("leaf.jpg", "first")))
    repository.save("sub-2", SURVEY, listOf(captured("leaf.jpg", "second")))

    repository.deleteAll()
    repository.deleteAll()

    assertTrue(repository.attachmentsOf("sub-1").isEmpty())
    assertTrue(repository.attachmentsOf("sub-2").isEmpty())
    // And it keeps working afterwards.
    repository.save("sub-3", SURVEY, listOf(captured("leaf.jpg", "third")))
    assertEquals("third", repository.attachmentsOf("sub-3").single().bytes.utf8())
  }

  @Test
  fun aSaveThatDidNotFinish_readsAsNoMedia() = runBlocking {
    val repository = launch()
    repository.save("sub-1", SURVEY, listOf(captured("leaf.jpg", "jpeg")))
    fileSystem.delete(root / "sub-1" / "manifest.json")

    assertTrue(repository.attachmentsOf("sub-1").isEmpty())
  }

  @Test
  fun anUnreadableManifest_readsAsNoMedia() = runBlocking {
    val repository = launch()
    repository.save("sub-1", SURVEY, listOf(captured("leaf.jpg", "jpeg")))
    fileSystem.write(root / "sub-1" / "manifest.json") { writeUtf8("not json {") }

    assertTrue(repository.attachmentsOf("sub-1").isEmpty())
  }

  @Test
  fun submissionIds_cannotReachOutsideTheRepository() = runBlocking {
    val repository = launch()

    repository.save("../../escape", SURVEY, listOf(captured("leaf.jpg", "jpeg")))

    assertFalse(fileSystem.exists(directory.toOkioPath() / "escape"))
    assertEquals(1, fileSystem.list(root).size)
    assertEquals("jpeg", repository.attachmentsOf("../../escape").single().bytes.utf8())
    // A different ID that would read the same once slashes are dropped is a different submission.
    assertTrue(repository.attachmentsOf("....escape").isEmpty())
    assertFailsWith<IllegalArgumentException> { repository.attachmentsOf(" ") }
    Unit
  }

  @Test
  fun fileNamesThatAreNotPlainNames_areRejectedBeforeAnythingIsSaved() = runBlocking {
    val repository = launch()
    for (name in listOf("../leaf.jpg", "a/b.jpg", "a\\b.jpg", "..", "", "manifest.json")) {
      val attachment = captured("leaf.jpg", "jpeg").copy(fileName = name)
      assertFailsWith<IllegalArgumentException>(name) {
        repository.save("sub-1", SURVEY, listOf(attachment))
      }
    }
    assertFailsWith<IllegalArgumentException> {
      repository.save("sub-1", SURVEY, listOf(inMemory("leaf.jpg", "a"), inMemory("leaf.jpg", "b")))
    }

    assertTrue(repository.attachmentsOf("sub-1").isEmpty())
    assertFalse(fileSystem.exists(directory.toOkioPath() / "leaf.jpg"))
  }

  private companion object {
    const val SURVEY = "survey-1"
  }
}
