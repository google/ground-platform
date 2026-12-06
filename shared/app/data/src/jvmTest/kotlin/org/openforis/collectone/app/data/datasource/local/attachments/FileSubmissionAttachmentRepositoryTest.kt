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
      .save("sub-1", listOf(captured("leaf.jpg", "jpeg"), captured("walk.mp4", "mp4", 4_200L)))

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

    launch().save("sub-1", listOf(attachment))

    assertTrue(captureFiles().isEmpty())
    // The attachment the form still holds reads from the store, and no longer owns the file.
    assertEquals("a long video", attachment.bytes.utf8())
    attachment.content.discard()
    assertEquals("a long video", launch().attachmentsOf("sub-1").single().bytes.utf8())
  }

  @Test
  fun save_copiesContentThatIsNotAFile() = runBlocking {
    launch().save("sub-1", listOf(inMemory("leaf.jpg", "jpeg in memory")))

    assertEquals("jpeg in memory", launch().attachmentsOf("sub-1").single().bytes.utf8())
  }

  @Test
  fun submissions_keepTheirOwnAttachments() = runBlocking {
    val repository = launch()
    repository.save("sub-1", listOf(captured("leaf.jpg", "first")))
    repository.save("sub-2", listOf(captured("leaf.jpg", "second")))

    assertEquals("first", repository.attachmentsOf("sub-1").single().bytes.utf8())
    assertEquals("second", repository.attachmentsOf("sub-2").single().bytes.utf8())
    assertTrue(repository.attachmentsOf("sub-3").isEmpty())
  }

  @Test
  fun savingAgain_replacesWhatWasSaved() = runBlocking {
    val repository = launch()
    repository.save("sub-1", listOf(captured("old.jpg", "old"), captured("kept.jpg", "v1")))

    repository.save("sub-1", listOf(captured("kept.jpg", "v2"), captured("new.jpg", "new")))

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
    repository.save("sub-1", attachments)

    repository.save("sub-1", attachments)

    assertEquals("jpeg", repository.attachmentsOf("sub-1").single().bytes.utf8())
  }

  @Test
  fun delete_removesOneSubmissionsAttachments() = runBlocking {
    val repository = launch()
    repository.save("sub-1", listOf(captured("leaf.jpg", "first")))
    repository.save("sub-2", listOf(captured("leaf.jpg", "second")))

    repository.delete("sub-1")
    repository.delete("never-saved")

    assertTrue(launch().attachmentsOf("sub-1").isEmpty())
    assertFalse(fileSystem.exists(root / "sub-1"))
    assertEquals("second", launch().attachmentsOf("sub-2").single().bytes.utf8())
  }

  @Test
  fun deleteAll_removesEverySubmissionsAttachments() = runBlocking {
    val repository = launch()
    repository.save("sub-1", listOf(captured("leaf.jpg", "first")))
    repository.save("sub-2", listOf(captured("leaf.jpg", "second")))

    repository.deleteAll()
    repository.deleteAll()

    assertTrue(repository.attachmentsOf("sub-1").isEmpty())
    assertTrue(repository.attachmentsOf("sub-2").isEmpty())
    // And it keeps working afterwards.
    repository.save("sub-3", listOf(captured("leaf.jpg", "third")))
    assertEquals("third", repository.attachmentsOf("sub-3").single().bytes.utf8())
  }

  @Test
  fun aSaveThatDidNotFinish_readsAsNoMedia() = runBlocking {
    val repository = launch()
    repository.save("sub-1", listOf(captured("leaf.jpg", "jpeg")))
    fileSystem.delete(root / "sub-1" / "manifest.json")

    assertTrue(repository.attachmentsOf("sub-1").isEmpty())
  }

  @Test
  fun anUnreadableManifest_readsAsNoMedia() = runBlocking {
    val repository = launch()
    repository.save("sub-1", listOf(captured("leaf.jpg", "jpeg")))
    fileSystem.write(root / "sub-1" / "manifest.json") { writeUtf8("not json {") }

    assertTrue(repository.attachmentsOf("sub-1").isEmpty())
  }

  @Test
  fun submissionIds_cannotReachOutsideTheRepository() = runBlocking {
    val repository = launch()

    repository.save("../../escape", listOf(captured("leaf.jpg", "jpeg")))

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
        repository.save("sub-1", listOf(attachment))
      }
    }
    assertFailsWith<IllegalArgumentException> {
      repository.save("sub-1", listOf(inMemory("leaf.jpg", "a"), inMemory("leaf.jpg", "b")))
    }

    assertTrue(repository.attachmentsOf("sub-1").isEmpty())
    assertFalse(fileSystem.exists(directory.toOkioPath() / "leaf.jpg"))
  }
}
