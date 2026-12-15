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
package org.openforis.collectone.web.ui.surveyeditor.dataset

import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.ui.text.displayLabel
import org.openforis.collectone.ui.controls.Button
import org.openforis.collectone.ui.controls.TextButton
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_cancel
import org.openforis.collectone.web.resources.surveyeditor_dataset_delete_map_layer
import org.openforis.collectone.web.resources.surveyeditor_dataset_delete_map_layer_body
import org.openforis.collectone.web.resources.surveyeditor_dataset_delete_map_layer_menu
import org.openforis.collectone.web.resources.surveyeditor_dataset_delete_map_layer_title
import org.openforis.collectone.web.resources.surveyeditor_dataset_untitled

@Composable
internal fun ConfirmDeleteDatasetDialog(
  dataset: EntityDataset,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  val name = dataset.displayLabel(Res.string.surveyeditor_dataset_untitled)
  val count = dataset.rows.size
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(Res.string.surveyeditor_dataset_delete_map_layer_title)) },
    text = {
      Text(
        pluralStringResource(
          Res.plurals.surveyeditor_dataset_delete_map_layer_body,
          count,
          name,
          count,
        )
      )
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
          ),
      ) {
        Text(stringResource(Res.string.surveyeditor_dataset_delete_map_layer))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(Res.string.surveyeditor_cancel)) }
    },
  )
}

// ---------------------------------------------------------------------------------------------
// Rows / features table
// ---------------------------------------------------------------------------------------------

/** "Delete map layer…". */
@Composable
internal fun deleteDatasetMenuLabel(): String =
  stringResource(Res.string.surveyeditor_dataset_delete_map_layer_menu)
