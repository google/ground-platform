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

import android.content.Context
import java.io.File
import kotlinx.coroutines.Dispatchers
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.openforis.collectone.app.data.datasource.local.attachments.FileSubmissionAttachmentRepository
import org.openforis.collectone.app.domain.repository.SubmissionAttachmentRepository

/**
 * The media of submissions, in `submission_media/` of the app's private files directory: kept until
 * the app deletes it, unlike the cache directory, and removed with the app.
 */
fun androidSubmissionAttachmentRepository(context: Context): SubmissionAttachmentRepository =
  FileSubmissionAttachmentRepository(
    fileSystem = FileSystem.SYSTEM,
    root = File(context.filesDir, "submission_media").toOkioPath(),
    ioContext = Dispatchers.IO,
  )
