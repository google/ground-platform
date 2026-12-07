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

import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.buffer
import okio.use
import org.openforis.collectone.app.domain.repository.SubmissionAttachmentRepository
import org.openforis.collectone.core.forms.media.FileMediaContent
import org.openforis.collectone.core.forms.media.MediaAttachment

/**
 * [SubmissionAttachmentRepository] in a directory of the device's file system: one subdirectory per
 * submission, holding its media files and a manifest of what they are.
 *
 * ```
 * <root>/<submission ID>/manifest.json     type, capture time, duration, and size of each file
 * <root>/<submission ID>/leaf_1767225600000.jpg
 * ```
 *
 * A capture that is already a file on [fileSystem] is moved in rather than copied, so saving a long
 * video costs a rename. The manifest is written last, and atomically: a directory without one is a
 * save that didn't finish, and reads as no media.
 *
 * File access runs on [ioContext].
 */
class FileSubmissionAttachmentRepository(
  private val fileSystem: FileSystem,
  private val root: Path,
  private val ioContext: CoroutineContext = Dispatchers.Default,
) : SubmissionAttachmentRepository {

  override suspend fun save(submissionId: String, attachments: List<MediaAttachment>) =
    withContext(ioContext) {
      val directory = directoryOf(submissionId)
      val fileNames = attachments.map { checkedFileName(it.fileName) }
      require(fileNames.toSet().size == fileNames.size) {
        "Attachments of a submission need distinct file names: $fileNames"
      }
      fileSystem.createDirectories(directory)
      // Without a manifest the directory reads as empty until every file is in place.
      fileSystem.delete(directory / MANIFEST_NAME, mustExist = false)
      attachments.forEach { attachment -> take(attachment, directory / attachment.fileName) }
      // Files of an earlier save that this one replaces.
      fileSystem.list(directory).filter { it.name !in fileNames }.forEach(fileSystem::delete)
      writeManifest(directory, attachments)
    }

  /** Brings the content of [attachment] to [target], then releases the storage it owned. */
  private fun take(attachment: MediaAttachment, target: Path) {
    val content = attachment.content
    when {
      // Already in place: a save that is being retried.
      content is FileMediaContent && content.isOn(fileSystem) && content.path == target -> Unit
      content is FileMediaContent && content.isOn(fileSystem) && content.ownsFile ->
        content.moveTo(target)
      else -> {
        val parent =
          checkNotNull(target.parent) { "Attachment target path has no parent directory: $target" }
        val partial = parent / (target.name + PARTIAL_SUFFIX)
        fileSystem.write(partial) { content.source().use { writeAll(it) } }
        fileSystem.atomicMove(partial, target)
        content.discard()
      }
    }
  }

  private fun writeManifest(directory: Path, attachments: List<MediaAttachment>) {
    val manifest = buildJsonObject {
      put(
        KEY_ATTACHMENTS,
        buildJsonArray {
          attachments.forEach { attachment ->
            add(
              buildJsonObject {
                put(KEY_FILE_NAME, attachment.fileName)
                put(KEY_MIME_TYPE, attachment.mimeType)
                put(KEY_CAPTURED_AT, attachment.capturedAtEpochMillis)
                attachment.durationMillis?.let { put(KEY_DURATION, it) }
                attachment.widthPx?.let { put(KEY_WIDTH, it) }
                attachment.heightPx?.let { put(KEY_HEIGHT, it) }
              }
            )
          }
        },
      )
    }
    val partial = directory / (MANIFEST_NAME + PARTIAL_SUFFIX)
    fileSystem.write(partial) { writeUtf8(manifest.toString()) }
    fileSystem.atomicMove(partial, directory / MANIFEST_NAME)
  }

  override suspend fun attachmentsOf(submissionId: String): List<MediaAttachment> =
    withContext(ioContext) {
      val directory = directoryOf(submissionId)
      val manifest = readManifest(directory) ?: return@withContext emptyList()
      manifest.mapNotNull { entry ->
        val fileName = entry.string(KEY_FILE_NAME) ?: return@mapNotNull null
        val file = directory / fileName
        if (fileName != file.name || !fileSystem.exists(file)) return@mapNotNull null
        MediaAttachment(
          fileName = fileName,
          mimeType = entry.string(KEY_MIME_TYPE).orEmpty(),
          content = FileMediaContent(fileSystem, file),
          capturedAtEpochMillis = entry[KEY_CAPTURED_AT]?.jsonPrimitive?.longOrNull ?: 0L,
          durationMillis = entry[KEY_DURATION]?.jsonPrimitive?.longOrNull,
          widthPx = entry[KEY_WIDTH]?.jsonPrimitive?.intOrNull,
          heightPx = entry[KEY_HEIGHT]?.jsonPrimitive?.intOrNull,
        )
      }
    }

  /** The entries of the manifest in [directory], or null if there is none that can be read. */
  private fun readManifest(directory: Path): List<JsonObject>? {
    val file = directory / MANIFEST_NAME
    if (!fileSystem.exists(file)) return null
    return try {
      val text = fileSystem.source(file).buffer().use { it.readUtf8() }
      (Json.parseToJsonElement(text).jsonObject[KEY_ATTACHMENTS] as? JsonArray)?.map {
        it.jsonObject
      }
    } catch (_: IOException) {
      null
    } catch (_: IllegalArgumentException) {
      // Not JSON, or not a manifest.
      null
    }
  }

  override suspend fun delete(submissionId: String) =
    withContext(ioContext) {
      fileSystem.deleteRecursively(directoryOf(submissionId), mustExist = false)
    }

  override suspend fun deleteAll() =
    withContext(ioContext) { fileSystem.deleteRecursively(root, mustExist = false) }

  /** The directory of [submissionId], named so that no ID can reach outside [root]. */
  private fun directoryOf(submissionId: String): Path {
    require(submissionId.isNotBlank()) { "A submission's attachments need its ID" }
    val name = buildString {
      submissionId.forEach { char ->
        if (char.isLetterOrDigit() || char == '-' || char == '_') {
          append(char)
        } else {
          append('~').append(char.code.toString(HEX))
        }
      }
    }
    return root / name
  }

  private fun checkedFileName(fileName: String): String {
    val isPlainName =
      fileName.isNotBlank() &&
        fileName != "." &&
        fileName != ".." &&
        fileName.none { it == '/' || it == '\\' } &&
        fileName != MANIFEST_NAME &&
        !fileName.endsWith(PARTIAL_SUFFIX)
    require(isPlainName) { "Invalid attachment file name '$fileName'" }
    return fileName
  }

  private fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

  private companion object {
    const val MANIFEST_NAME = "manifest.json"
    const val PARTIAL_SUFFIX = ".partial"
    const val KEY_ATTACHMENTS = "attachments"
    const val KEY_FILE_NAME = "fileName"
    const val KEY_MIME_TYPE = "mimeType"
    const val KEY_CAPTURED_AT = "capturedAtEpochMillis"
    const val KEY_DURATION = "durationMillis"
    const val KEY_WIDTH = "widthPx"
    const val KEY_HEIGHT = "heightPx"
    const val HEX = 16
  }
}
