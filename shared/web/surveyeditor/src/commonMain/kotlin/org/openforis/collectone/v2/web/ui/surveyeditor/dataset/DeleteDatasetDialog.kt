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
package org.openforis.collectone.v2.web.ui.surveyeditor.dataset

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
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.surveyeditor_cancel
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_delete_data_table
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_delete_data_table_body
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_delete_data_table_menu
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_delete_data_table_title
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_delete_map_layer
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_delete_map_layer_body
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_delete_map_layer_menu
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_delete_map_layer_title
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_untitled
import org.openforis.collectone.v2.web.ui.surveyeditor.area.text

@Composable
internal fun ConfirmDeleteDatasetDialog(
  dataset: EntityDataset,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  val isMap = dataset.kind == DatasetKind.MAP_LAYER
  val name =
    dataset.displayName.ifBlank { stringResource(Res.string.surveyeditor_dataset_untitled) }
  val count = dataset.rows.size
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        stringResource(
          if (isMap) Res.string.surveyeditor_dataset_delete_map_layer_title
          else Res.string.surveyeditor_dataset_delete_data_table_title
        )
      )
    },
    text = {
      Text(
        pluralStringResource(
          if (isMap) Res.plurals.surveyeditor_dataset_delete_map_layer_body
          else Res.plurals.surveyeditor_dataset_delete_data_table_body,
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
        Text(
          stringResource(
            if (isMap) Res.string.surveyeditor_dataset_delete_map_layer
            else Res.string.surveyeditor_dataset_delete_data_table
          )
        )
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

/** "Delete map layer…" or "Delete data table…". */
@Composable
internal fun deleteDatasetMenuLabel(kind: DatasetKind): String =
  stringResource(
    when (kind) {
      DatasetKind.MAP_LAYER -> Res.string.surveyeditor_dataset_delete_map_layer_menu
      DatasetKind.DATA_TABLE -> Res.string.surveyeditor_dataset_delete_data_table_menu
    }
  )
