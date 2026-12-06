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
package org.openforis.collectone.core.forms.media

import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toOkioPath
import okio.buffer
import okio.use

/** Media kept in a file ([FileMediaContent]). */
class FileMediaContentTest {
  private val fileSystem = FileSystem.SYSTEM
  private val directory = Files.createTempDirectory("collect-one-media-content").toFile()

  @AfterTest
  fun deleteFiles() {
    directory.deleteRecursively()
  }

  private fun file(name: String, text: String): Path {
    val path = directory.toOkioPath() / name
    fileSystem.write(path) { writeUtf8(text) }
    return path
  }

  @Test
  fun readsTheFileAndReportsItsSize() {
    val content = FileMediaContent(fileSystem, file("clip.mp4", "a long video"))

    assertEquals(12L, content.sizeBytes)
    assertEquals("a long video".encodeUtf8(), content.readByteString())
    // Streams from the start each time it is opened.
    assertEquals("a long", content.source().buffer().use { it.readUtf8(6) })
    assertEquals("a long video", content.source().buffer().use { it.readUtf8() })
  }

  @Test
  fun discard_deletesAFileTheContentOwns() {
    val path = file("capture.jpg", "jpeg")
    val content = FileMediaContent(fileSystem, path, ownsFile = true)

    content.discard()
    content.discard()

    assertFalse(fileSystem.exists(path))
    assertFalse(content.ownsFile)
  }

  @Test
  fun discard_leavesAFileSomeoneElseManages() {
    val path = file("stored.jpg", "jpeg")

    FileMediaContent(fileSystem, path).discard()

    assertTrue(fileSystem.exists(path))
  }

  @Test
  fun moveTo_handsTheFileOverAndKeepsReadingIt() {
    val capture = file("capture.jpg", "jpeg")
    val stored = directory.toOkioPath() / "stored.jpg"
    val content = FileMediaContent(fileSystem, capture, ownsFile = true)

    content.moveTo(stored)

    assertFalse(fileSystem.exists(capture))
    assertEquals(stored, content.path)
    assertEquals("jpeg".encodeUtf8(), content.readByteString())
    // Whoever it was handed to decides when to delete it.
    content.discard()
    assertTrue(fileSystem.exists(stored))
  }

  @Test
  fun attachment_takesItsSizeAndBytesFromItsContent() {
    val attachment =
      MediaAttachment("clip.mp4", "video/mp4", FileMediaContent(fileSystem, file("c.mp4", "mp4!")))

    assertEquals(4L, attachment.sizeBytes)
    assertEquals("mp4!", attachment.bytes.utf8())
    assertEquals(MediaCaptureKind.VIDEO, attachment.kind)
  }

  @Test
  fun contentsOfTheSameFile_areEqual() {
    val path = file("a.jpg", "jpeg")

    assertEquals(FileMediaContent(fileSystem, path), FileMediaContent(fileSystem, path))
    assertFalse(
      FileMediaContent(fileSystem, path) == FileMediaContent(fileSystem, file("b.jpg", "x"))
    )
  }
}
