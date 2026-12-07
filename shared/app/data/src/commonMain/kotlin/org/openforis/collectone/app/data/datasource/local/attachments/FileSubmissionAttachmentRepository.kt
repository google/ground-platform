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
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okio.FileSystem
import okio.HashingSink
import okio.IOException
import okio.Path
import okio.blackholeSink
import okio.buffer
import okio.use
import org.openforis.collectone.app.domain.repository.PendingMediaUpload
import org.openforis.collectone.app.domain.repository.SubmissionAttachmentRepository
import org.openforis.collectone.core.forms.media.FileMediaContent
import org.openforis.collectone.core.forms.media.MediaAttachment

/**
 * [SubmissionAttachmentRepository] in a directory of the device's file system: one subdirectory per
 * submission, holding its media files and a manifest of what they are.
 *
 * ```
 * <root>/<submission ID>/manifest.json     the submission and survey; per file its type, capture
 *                                          time, duration, size, SHA-256, and whether it's uploaded
 * <root>/<submission ID>/leaf_1767225600000.jpg
 * ```
 *
 * A capture that is already a file on [fileSystem] is moved in rather than copied, so saving a long
 * video costs a rename plus one pass over it to compute its SHA-256, which names it in the server's
 * storage. The manifest is written last, and atomically: a directory without one is a save that
 * didn't finish, and reads as no media. An uploaded file is deleted and stays in the manifest,
 * marked as uploaded.
 *
 * File access runs on [ioContext].
 */
class FileSubmissionAttachmentRepository(
  private val fileSystem: FileSystem,
  private val root: Path,
  private val ioContext: CoroutineContext = Dispatchers.Default,
) : SubmissionAttachmentRepository {

  /** One file of a manifest. */
  private data class Entry(
    val fileName: String,
    val mimeType: String,
    val capturedAtEpochMillis: Long,
    val durationMillis: Long?,
    val widthPx: Int?,
    val heightPx: Int?,
    val sha256: String,
    val sizeBytes: Long,
    val isUploaded: Boolean,
  )

  private data class Manifest(
    val submissionId: String,
    val surveyId: String,
    val entries: List<Entry>,
  )

  override suspend fun save(
    submissionId: String,
    surveyId: String,
    attachments: List<MediaAttachment>,
  ) =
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
      val entries = attachments.map { attachment ->
        val file = directory / attachment.fileName
        Entry(
          fileName = attachment.fileName,
          mimeType = attachment.mimeType,
          capturedAtEpochMillis = attachment.capturedAtEpochMillis,
          durationMillis = attachment.durationMillis,
          widthPx = attachment.widthPx,
          heightPx = attachment.heightPx,
          sha256 = sha256Of(file),
          sizeBytes = fileSystem.metadata(file).size ?: 0L,
          isUploaded = false,
        )
      }
      writeManifest(directory, Manifest(submissionId, surveyId, entries))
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
        val parent = requireNotNull(target.parent) { "Target path $target has no parent directory" }
        val partial = parent / (target.name + PARTIAL_SUFFIX)
        fileSystem.write(partial) { content.source().use { writeAll(it) } }
        fileSystem.atomicMove(partial, target)
        content.discard()
      }
    }
  }

  /** The SHA-256 of [file], read in one pass without loading it. */
  private fun sha256Of(file: Path): String {
    val hashing = HashingSink.sha256(blackholeSink())
    fileSystem.source(file).use { source -> hashing.buffer().use { it.writeAll(source) } }
    return hashing.hash.hex()
  }

  override suspend fun attachmentsOf(submissionId: String): List<MediaAttachment> =
    withContext(ioContext) {
      val directory = directoryOf(submissionId)
      readManifest(directory)?.entries.orEmpty().mapNotNull { entry ->
        val file = fileOf(directory, entry) ?: return@mapNotNull null
        MediaAttachment(
          fileName = entry.fileName,
          mimeType = entry.mimeType,
          content = FileMediaContent(fileSystem, file),
          capturedAtEpochMillis = entry.capturedAtEpochMillis,
          durationMillis = entry.durationMillis,
          widthPx = entry.widthPx,
          heightPx = entry.heightPx,
        )
      }
    }

  override suspend fun pendingUploads(): List<PendingMediaUpload> =
    withContext(ioContext) {
      if (!fileSystem.exists(root)) return@withContext emptyList()
      fileSystem
        .list(root)
        .mapNotNull { directory -> readManifest(directory)?.let { directory to it } }
        // Manifests of before uploads existed name no survey; their media stays on the device.
        .filter { (_, manifest) -> manifest.surveyId.isNotEmpty() }
        .flatMap { (directory, manifest) ->
          manifest.entries
            .filter { !it.isUploaded && it.sha256.isNotEmpty() }
            .mapNotNull { entry ->
              val file = fileOf(directory, entry) ?: return@mapNotNull null
              PendingMediaUpload(
                submissionId = manifest.submissionId,
                surveyId = manifest.surveyId,
                fileName = entry.fileName,
                mimeType = entry.mimeType,
                sha256 = entry.sha256,
                sizeBytes = entry.sizeBytes,
                content = FileMediaContent(fileSystem, file),
              )
            }
        }
        .sortedBy { it.content.let { c -> (c as FileMediaContent).path.parent?.let(::createdAt) } }
    }

  private fun createdAt(directory: Path): Long =
    fileSystem.metadataOrNull(directory / MANIFEST_NAME)?.lastModifiedAtMillis ?: 0L

  override suspend fun markUploaded(submissionId: String, fileName: String) =
    withContext(ioContext) {
      val directory = directoryOf(submissionId)
      val manifest = readManifest(directory) ?: return@withContext
      val entry = manifest.entries.firstOrNull { it.fileName == fileName } ?: return@withContext
      // The manifest first: a crash in between leaves a file nothing refers to, not a lost upload.
      writeManifest(
        directory,
        manifest.copy(
          entries = manifest.entries.map { if (it === entry) it.copy(isUploaded = true) else it }
        ),
      )
      fileOf(directory, entry)?.let { fileSystem.delete(it, mustExist = false) }
      Unit
    }

  /** The file of [entry] in [directory], or null if it's gone or its name isn't a plain name. */
  private fun fileOf(directory: Path, entry: Entry): Path? {
    val file = directory / entry.fileName
    return file.takeIf { entry.fileName == file.name && fileSystem.exists(file) }
  }

  private fun writeManifest(directory: Path, manifest: Manifest) {
    val json = buildJsonObject {
      put(KEY_SUBMISSION_ID, manifest.submissionId)
      put(KEY_SURVEY_ID, manifest.surveyId)
      put(
        KEY_ATTACHMENTS,
        buildJsonArray {
          manifest.entries.forEach { entry ->
            add(
              buildJsonObject {
                put(KEY_FILE_NAME, entry.fileName)
                put(KEY_MIME_TYPE, entry.mimeType)
                put(KEY_CAPTURED_AT, entry.capturedAtEpochMillis)
                entry.durationMillis?.let { put(KEY_DURATION, it) }
                entry.widthPx?.let { put(KEY_WIDTH, it) }
                entry.heightPx?.let { put(KEY_HEIGHT, it) }
                put(KEY_SHA256, entry.sha256)
                put(KEY_SIZE, entry.sizeBytes)
                put(KEY_UPLOADED, entry.isUploaded)
              }
            )
          }
        },
      )
    }
    val partial = directory / (MANIFEST_NAME + PARTIAL_SUFFIX)
    fileSystem.write(partial) { writeUtf8(json.toString()) }
    fileSystem.atomicMove(partial, directory / MANIFEST_NAME)
  }

  /** The manifest in [directory], or null if there is none that can be read. */
  private fun readManifest(directory: Path): Manifest? {
    val file = directory / MANIFEST_NAME
    if (!fileSystem.exists(file)) return null
    return try {
      val text = fileSystem.source(file).buffer().use { it.readUtf8() }
      val json = Json.parseToJsonElement(text).jsonObject
      val entries =
        (json[KEY_ATTACHMENTS] as? JsonArray)?.mapNotNull { element ->
          val entry = element.jsonObject
          val fileName = entry.string(KEY_FILE_NAME) ?: return@mapNotNull null
          Entry(
            fileName = fileName,
            mimeType = entry.string(KEY_MIME_TYPE).orEmpty(),
            capturedAtEpochMillis = entry[KEY_CAPTURED_AT]?.jsonPrimitive?.longOrNull ?: 0L,
            durationMillis = entry[KEY_DURATION]?.jsonPrimitive?.longOrNull,
            widthPx = entry[KEY_WIDTH]?.jsonPrimitive?.intOrNull,
            heightPx = entry[KEY_HEIGHT]?.jsonPrimitive?.intOrNull,
            sha256 = entry.string(KEY_SHA256).orEmpty(),
            sizeBytes = entry[KEY_SIZE]?.jsonPrimitive?.longOrNull ?: 0L,
            isUploaded = entry[KEY_UPLOADED]?.jsonPrimitive?.booleanOrNull ?: false,
          )
        }
      entries?.let {
        Manifest(
          submissionId = json.string(KEY_SUBMISSION_ID).orEmpty(),
          surveyId = json.string(KEY_SURVEY_ID).orEmpty(),
          entries = it,
        )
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
    const val KEY_SUBMISSION_ID = "submissionId"
    const val KEY_SURVEY_ID = "surveyId"
    const val KEY_ATTACHMENTS = "attachments"
    const val KEY_FILE_NAME = "fileName"
    const val KEY_MIME_TYPE = "mimeType"
    const val KEY_CAPTURED_AT = "capturedAtEpochMillis"
    const val KEY_DURATION = "durationMillis"
    const val KEY_WIDTH = "widthPx"
    const val KEY_HEIGHT = "heightPx"
    const val KEY_SHA256 = "sha256"
    const val KEY_SIZE = "sizeBytes"
    const val KEY_UPLOADED = "uploaded"
    const val HEX = 16
  }
}
