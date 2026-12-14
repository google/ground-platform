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
package org.openforis.collectone.web.ui.text

import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.openforis.collectone.app.domain.model.CountedMessageKey
import org.openforis.collectone.app.domain.model.DomainMessage
import org.openforis.collectone.app.domain.model.MessageKey
import org.openforis.collectone.web.domain.model.editor.DataTableImportCountedNote
import org.openforis.collectone.web.domain.model.editor.DataTableImportNote
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_import_ambiguous_dates
import org.openforis.collectone.web.resources.surveyeditor_import_file_empty
import org.openforis.collectone.web.resources.surveyeditor_import_id_column_not_unique
import org.openforis.collectone.web.resources.surveyeditor_import_no_data_rows
import org.openforis.collectone.web.resources.surveyeditor_import_ragged_rows

// Localizes the DomainMessages of web-only domain code, whose keys shared/app's
// DomainMessage.toUiText() doesn't know, into the web console's presentation text types.

/** This Survey editor message as [EditorText]. */
fun DomainMessage.toEditorText(): EditorText =
  when (this) {
    is DomainMessage.Text -> EditorText.Resource(key.resource(), args)
    is DomainMessage.Counted -> EditorText.Plural(key.resource(), quantity, args)
    else -> throw IllegalArgumentException("No editor text for the message $this")
  }

private fun MessageKey.resource(): StringResource =
  when (this) {
    is DataTableImportNote -> resource
    else -> throw IllegalArgumentException("No string resource for the message $this")
  }

private fun CountedMessageKey.resource(): PluralStringResource =
  when (this) {
    is DataTableImportCountedNote -> resource
    else -> throw IllegalArgumentException("No plural resource for the message $this")
  }

private val DataTableImportNote.resource: StringResource
  get() =
    when (this) {
      DataTableImportNote.FILE_EMPTY -> Res.string.surveyeditor_import_file_empty
      DataTableImportNote.NO_DATA_ROWS -> Res.string.surveyeditor_import_no_data_rows
      DataTableImportNote.ID_COLUMN_NOT_UNIQUE ->
        Res.string.surveyeditor_import_id_column_not_unique
      DataTableImportNote.AMBIGUOUS_DATES -> Res.string.surveyeditor_import_ambiguous_dates
    }

private val DataTableImportCountedNote.resource: PluralStringResource
  get() =
    when (this) {
      DataTableImportCountedNote.RAGGED_ROWS -> Res.plurals.surveyeditor_import_ragged_rows
    }
