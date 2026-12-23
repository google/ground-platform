/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.core.forms.media

import okio.Buffer
import okio.ByteString
import okio.FileSystem
import okio.Path
import okio.Source
import okio.buffer
import okio.use

/**
 * The bytes of a [MediaAttachment], wherever they are kept: in memory ([InMemoryMediaContent]) or
 * in a file ([FileMediaContent]). A video can be far larger than the memory an app may use, so code
 * that moves media around (saving it, uploading it) streams it from [source] rather than loading
 * it; only small media that must be decoded whole, such as a photo to preview, is read with
 * [readByteString].
 */
public interface MediaContent {
  /** The size of the content in bytes. */
  public val sizeBytes: Long

  /** Opens the content for reading from its start. The caller closes the source. */
  public fun source(): Source

  /** Reads the whole content into memory. */
  public fun readByteString(): ByteString = source().buffer().use { it.readByteString() }

  /**
   * Releases the storage this content owns, once nothing needs the content any more: a file that
   * holds a capture is deleted. Content that owns no storage (bytes in memory, a file someone else
   * manages) ignores it. The content must not be read afterwards.
   */
  public fun discard() {}
}

/** Media held in memory: what a browser hands over, and what tests and previews make up. */
public data class InMemoryMediaContent(val bytes: ByteString) : MediaContent {
  override val sizeBytes: Long
    get() = bytes.size.toLong()

  override fun source(): Source = Buffer().write(bytes)

  override fun readByteString(): ByteString = bytes

  override fun toString(): String = "InMemoryMediaContent(sizeBytes=$sizeBytes)"
}

/**
 * Media in the file at [path] of [fileSystem], read only when needed.
 *
 * A capture starts as a file this content owns ([ownsFile]): discarding the attachment deletes it.
 * When an attachment store takes the attachment over, it moves the file into its own directory with
 * [moveTo]; the content then reads from there and no longer owns the file, so the store alone
 * decides when to delete it.
 */
public class FileMediaContent(
  private val fileSystem: FileSystem,
  path: Path,
  ownsFile: Boolean = false,
) : MediaContent {
  /** Where the content is now. */
  public var path: Path = path
    private set

  /** Whether [discard] deletes the file. */
  public var ownsFile: Boolean = ownsFile
    private set

  // Read once: a capture's file doesn't change after it is written.
  override val sizeBytes: Long = fileSystem.metadataOrNull(path)?.size ?: 0L

  override fun source(): Source = fileSystem.source(path)

  override fun discard() {
    if (!ownsFile) return
    ownsFile = false
    fileSystem.delete(path, mustExist = false)
  }

  /** Whether the file is on [fileSystem], so that it can be moved within it. */
  public fun isOn(fileSystem: FileSystem): Boolean = this.fileSystem === fileSystem

  /**
   * Moves the file to [target] on the same file system, handing it to whoever manages [target]:
   * this content reads from there from now on and [discard] no longer deletes it.
   */
  public fun moveTo(target: Path) {
    fileSystem.atomicMove(path, target)
    path = target
    ownsFile = false
  }

  override fun equals(other: Any?): Boolean =
    other is FileMediaContent && other.fileSystem === fileSystem && other.path == path

  override fun hashCode(): Int = path.hashCode()

  override fun toString(): String = "FileMediaContent(path=$path, sizeBytes=$sizeBytes)"
}
