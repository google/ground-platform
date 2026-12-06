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
package org.openforis.collectone.app.client.storage

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import okio.FileSystem
import okio.Path.Companion.toPath
import org.openforis.collectone.app.data.datasource.local.attachments.FileSubmissionAttachmentRepository
import org.openforis.collectone.app.domain.repository.SubmissionAttachmentRepository
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUserDomainMask

/**
 * The media of submissions, in `submission_media/` of the app's Application Support directory: kept
 * until the app deletes it and never shown to the user in Files, unlike `Documents`.
 */
fun iosSubmissionAttachmentRepository(): SubmissionAttachmentRepository {
  val directories =
    NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true)
  val applicationSupport =
    (directories.firstOrNull() as? String)?.takeIf { it.isNotBlank() } ?: NSTemporaryDirectory()
  return FileSubmissionAttachmentRepository(
    fileSystem = FileSystem.SYSTEM,
    root = applicationSupport.toPath() / "submission_media",
    ioContext = Dispatchers.IO,
  )
}
