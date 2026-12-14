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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.ui.controls.TextButton
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_add_form_empty
import org.openforis.collectone.web.resources.surveyeditor_add_form_empty_body
import org.openforis.collectone.web.resources.surveyeditor_add_form_for_purpose
import org.openforis.collectone.web.resources.surveyeditor_add_form_for_purpose_body
import org.openforis.collectone.web.resources.surveyeditor_add_form_from_template
import org.openforis.collectone.web.resources.surveyeditor_add_form_no_purposes
import org.openforis.collectone.web.resources.surveyeditor_add_form_no_templates
import org.openforis.collectone.web.resources.surveyeditor_add_form_templates_body
import org.openforis.collectone.web.resources.surveyeditor_add_form_title
import org.openforis.collectone.web.resources.surveyeditor_cancel
import org.openforis.collectone.web.ui.formeditor.FormLibraryContext
import org.openforis.collectone.web.ui.surveyeditor.FormCatalogActions
import org.openforis.collectone.web.ui.surveyeditor.dataset.AddOption

/**
 * Asks how to add a Form: start from an empty form, copy a template from the survey's resolved
 * [library], add the Forms of a purpose's starting template (which also adds the purpose and its
 * programs to the survey).
 */
@Composable
fun AddFormDialog(
  actions: FormCatalogActions,
  onDismiss: () -> Unit,
  library: FormLibraryContext = FormLibraryContext(),
) {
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

  AddFormChooserDialog(
    library = library,
    onAddEmpty = {
      actions.addForm()
      onDismiss()
    },
    onChooseTemplate = { choosingTemplate = true },
    onChoosePurpose = { choosingPurpose = true },
    onDismiss = onDismiss,
  )
}

@Composable
private fun AddFormChooserDialog(
  library: FormLibraryContext,
  onAddEmpty: () -> Unit,
  onChooseTemplate: () -> Unit,
  onChoosePurpose: () -> Unit,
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
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(Res.string.surveyeditor_cancel)) }
    },
  )
}
