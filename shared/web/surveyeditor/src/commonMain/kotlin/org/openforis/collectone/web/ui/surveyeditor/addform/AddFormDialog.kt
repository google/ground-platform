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
package org.openforis.collectone.web.ui.surveyeditor.addform

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.importer.FormImport
import org.openforis.collectone.app.domain.importer.ImportedForm
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.FormDatasetLinks
import org.openforis.collectone.app.domain.model.editor.SaveToMode
import org.openforis.collectone.app.ui.text.UiText
import org.openforis.collectone.core.forms.ui.controls.TextButton
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_add_form_adds_to_dataset
import org.openforis.collectone.web.resources.surveyeditor_add_form_adds_to_new_data_table
import org.openforis.collectone.web.resources.surveyeditor_add_form_adds_to_new_map_layer
import org.openforis.collectone.web.resources.surveyeditor_add_form_empty
import org.openforis.collectone.web.resources.surveyeditor_add_form_empty_body
import org.openforis.collectone.web.resources.surveyeditor_add_form_for_purpose
import org.openforis.collectone.web.resources.surveyeditor_add_form_for_purpose_body
import org.openforis.collectone.web.resources.surveyeditor_add_form_from_template
import org.openforis.collectone.web.resources.surveyeditor_add_form_import_file
import org.openforis.collectone.web.resources.surveyeditor_add_form_import_file_body
import org.openforis.collectone.web.resources.surveyeditor_add_form_no_purposes
import org.openforis.collectone.web.resources.surveyeditor_add_form_no_questions
import org.openforis.collectone.web.resources.surveyeditor_add_form_no_templates
import org.openforis.collectone.web.resources.surveyeditor_add_form_questions_count
import org.openforis.collectone.web.resources.surveyeditor_add_form_templates_body
import org.openforis.collectone.web.resources.surveyeditor_add_form_title
import org.openforis.collectone.web.resources.surveyeditor_add_form_updates_dataset
import org.openforis.collectone.web.resources.surveyeditor_add_form_updates_existing
import org.openforis.collectone.web.resources.surveyeditor_back
import org.openforis.collectone.web.resources.surveyeditor_cancel
import org.openforis.collectone.web.resources.surveyeditor_import
import org.openforis.collectone.web.resources.surveyeditor_import_file
import org.openforis.collectone.web.ui.common.TextFilePickResult
import org.openforis.collectone.web.ui.common.TextFilePicker
import org.openforis.collectone.web.ui.common.openPlatformTextFilePicker
import org.openforis.collectone.web.ui.formeditor.FormLibraryContext
import org.openforis.collectone.web.ui.surveyeditor.FormCatalogActions
import org.openforis.collectone.web.ui.surveyeditor.dataset.AddOption
import org.openforis.collectone.web.ui.surveyeditor.sampling.InfoLine

/** File types offered by the XForms XML / Collect Earth file picker. */
internal const val XFORMS_FILE_ACCEPT = ".xml,.xhtml,.cep,.zip,.ced"

/** A file read for import as a Form, with the parsed [ImportedForm] (`null` if unreadable). */
data class FormImportPreview(val fileName: String, val imported: ImportedForm?) {
  companion object {
    fun of(fileName: String, text: String): FormImportPreview {
      val fallbackTitle = fileName.substringBeforeLast('.').ifBlank { "Imported form" }
      val imported =
        FormImport.fromXml(xml = text, fallbackTitle = fallbackTitle)?.takeIf {
          it.form.questions.isNotEmpty()
        }
      return FormImportPreview(fileName, imported)
    }
  }
}

/**
 * Asks how to add a Form: start from an empty form, copy a template from the survey's resolved
 * [library], add the Forms of a purpose's starting template (which also adds the purpose and its
 * programs to the survey), or import from an XForms XML file. Imports are previewed (with any notes
 * from the importer) before the Form is created.
 */
@Composable
fun AddFormDialog(
  actions: FormCatalogActions,
  onDismiss: () -> Unit,
  library: FormLibraryContext = FormLibraryContext(),
  pickTextFile: TextFilePicker = ::openPlatformTextFilePicker,
) {
  var preview by remember { mutableStateOf<FormImportPreview?>(null) }
  var message by remember { mutableStateOf<UiText?>(null) }
  var choosingTemplate by remember { mutableStateOf(false) }
  var choosingPurpose by remember { mutableStateOf(false) }

  if (choosingPurpose) {
    PurposeFormsDialog(
      library = library,
      onAdd = { packId, starterTemplateId, programIds ->
        actions.addFormsForPurpose(packId, starterTemplateId, programIds)
        onDismiss()
      },
      onBack = { choosingPurpose = false },
    )
    return
  }

  if (choosingTemplate) {
    TemplatePickerDialog(
      library = library,
      onPick = { templateId ->
        actions.addFormFromTemplate(templateId)
        onDismiss()
      },
      onBack = { choosingTemplate = false },
    )
    return
  }

  val current = preview
  if (current != null) {
    FormImportPreviewDialog(
      preview = current,
      onImport = { imported ->
        actions.importForm(imported)
        onDismiss()
      },
      onBack = { preview = null },
    )
    return
  }

  AddFormChooserDialog(
    library = library,
    message = message,
    onAddEmpty = {
      actions.addForm()
      onDismiss()
    },
    onChooseTemplate = { choosingTemplate = true },
    onChoosePurpose = { choosingPurpose = true },
    onImportFile = {
      message = null
      pickTextFile(XFORMS_FILE_ACCEPT) { result ->
        when (result) {
          is TextFilePickResult.Picked ->
            preview = FormImportPreview.of(result.fileName, result.text)
          is TextFilePickResult.Failed -> message = result.message
          TextFilePickResult.Cancelled -> Unit
        }
      }
    },
    onDismiss = onDismiss,
  )
}

@Composable
private fun AddFormChooserDialog(
  library: FormLibraryContext,
  message: UiText?,
  onAddEmpty: () -> Unit,
  onChooseTemplate: () -> Unit,
  onChoosePurpose: () -> Unit,
  onImportFile: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(Res.string.surveyeditor_add_form_title)) },
    text = {
      Column(
        modifier = Modifier.widthIn(max = 480.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        AddOption(
          icon = Icons.Outlined.Add,
          title = stringResource(Res.string.surveyeditor_add_form_empty),
          body = stringResource(Res.string.surveyeditor_add_form_empty_body),
          onClick = onAddEmpty,
        )
        val templateCount = library.library.pickableFormTemplates.size
        AddOption(
          icon = Icons.Outlined.Description,
          title = stringResource(Res.string.surveyeditor_add_form_from_template),
          body =
            stringResource(
              if (templateCount == 0) Res.string.surveyeditor_add_form_no_templates
              else Res.string.surveyeditor_add_form_templates_body
            ),
          enabled = templateCount > 0,
          onClick = onChooseTemplate,
        )
        val purposeCount = library.library.pickablePurposePacks.size
        AddOption(
          icon = Icons.Outlined.Flag,
          title = stringResource(Res.string.surveyeditor_add_form_for_purpose),
          body =
            stringResource(
              if (purposeCount == 0) Res.string.surveyeditor_add_form_no_purposes
              else Res.string.surveyeditor_add_form_for_purpose_body
            ),
          enabled = purposeCount > 0,
          onClick = onChoosePurpose,
        )
        AddOption(
          icon = Icons.Outlined.UploadFile,
          title = stringResource(Res.string.surveyeditor_add_form_import_file),
          body = stringResource(Res.string.surveyeditor_add_form_import_file_body),
          onClick = onImportFile,
        )
        message?.let { InfoLine(it.resolve()) }
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(Res.string.surveyeditor_cancel)) }
    },
  )
}

@Composable
private fun FormImportPreviewDialog(
  preview: FormImportPreview,
  onImport: (ImportedForm) -> Unit,
  onBack: () -> Unit,
) {
  val imported = preview.imported
  AlertDialog(
    onDismissRequest = onBack,
    title = { Text(stringResource(Res.string.surveyeditor_import_file, preview.fileName)) },
    text = {
      Column(
        modifier =
          Modifier.widthIn(max = 520.dp)
            .heightIn(max = 480.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (imported == null) {
          Text(
            stringResource(Res.string.surveyeditor_add_form_no_questions),
            style = MaterialTheme.typography.bodyMedium,
          )
        } else {
          val form = imported.form
          val count = form.questions.size
          Text(form.title, style = MaterialTheme.typography.titleSmall)
          Text(
            pluralStringResource(Res.plurals.surveyeditor_add_form_questions_count, count, count) +
              " • " +
              saveToSummary(imported),
            style = MaterialTheme.typography.bodyMedium,
          )
          imported.notes.forEach { note -> InfoLine(note) }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = { imported?.let(onImport) }, enabled = imported != null) {
        Text(stringResource(Res.string.surveyeditor_import))
      }
    },
    dismissButton = {
      TextButton(onClick = onBack) { Text(stringResource(Res.string.surveyeditor_back)) }
    },
  )
}

@Composable
private fun saveToSummary(imported: ImportedForm): String {
  val form = imported.form
  return if (form.saveTo.mode == SaveToMode.UPDATE) {
    val target = form.saveTo.targetDatasetId
    if (target != null) stringResource(Res.string.surveyeditor_add_form_updates_dataset, target)
    else stringResource(Res.string.surveyeditor_add_form_updates_existing)
  } else {
    val target = imported.createDatasetId
    if (target != null) {
      stringResource(Res.string.surveyeditor_add_form_adds_to_dataset, target)
    } else {
      stringResource(
        when (FormDatasetLinks.datasetKindFor(form)) {
          DatasetKind.MAP_LAYER -> Res.string.surveyeditor_add_form_adds_to_new_map_layer
          DatasetKind.DATA_TABLE -> Res.string.surveyeditor_add_form_adds_to_new_data_table
        }
      )
    }
  }
}
