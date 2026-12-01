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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.core.forms.ui.controls.AssistChip
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_create_form_data_table
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_create_form_map_layer
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_edit_form
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_field_collection
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_linked_form_data_table
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_linked_form_map_layer
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_linked_to
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_no_form_data_table
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_no_form_map_layer
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_unlink_form
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_updated_by
import org.openforis.collectone.v2.web.ui.common.SectionLabel
import org.openforis.collectone.v2.web.ui.surveyeditor.FormDatasetLinkActions
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyDatasetsUiState
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyNavigationActions

@Composable
internal fun FieldCollectionSettingsSection(
  uiState: SurveyDatasetsUiState,
  formDatasetLinkActions: FormDatasetLinkActions,
  navigationActions: SurveyNavigationActions,
  dataset: EntityDataset,
) {
  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    SectionLabel(stringResource(Res.string.surveyeditor_dataset_field_collection))
    val linkedForm = uiState.forms.firstOrNull { it.key == dataset.linkedFormKey }
    if (linkedForm != null) {
      LinkedFormCard(
        dataset = dataset,
        formTitle = linkedForm.form.title,
        isReadOnly = uiState.isReadOnly,
        onEditForm = { navigationActions.select(SurveyEditorSection.Form(linkedForm.key)) },
        onUnlink = { formDatasetLinkActions.unlinkDataset(dataset.key) },
      )
    } else {
      UnlinkedFormCard(
        datasetKind = dataset.kind,
        isReadOnly = uiState.isReadOnly,
        onCreateForm = { formDatasetLinkActions.createFormForDataset(dataset.key) },
      )
    }
    val updatingForms = uiState.formsUpdating(dataset)
    if (updatingForms.isNotEmpty()) {
      Text(
        stringResource(Res.string.surveyeditor_dataset_updated_by),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      updatingForms.forEach { form ->
        AssistChip(
          onClick = { navigationActions.select(SurveyEditorSection.Form(form.key)) },
          label = { Text(form.form.title) },
          leadingIcon = {
            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
          },
        )
      }
    }
  }
}

@Composable
private fun LinkedFormCard(
  dataset: EntityDataset,
  formTitle: String,
  isReadOnly: Boolean,
  onEditForm: () -> Unit,
  onUnlink: () -> Unit,
) {
  val isMap = dataset.kind == DatasetKind.MAP_LAYER
  // The same neutral surface as the card shown when no form is linked: a linked form is ordinary
  // layer configuration, not a status to call out.
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor = MaterialTheme.colorScheme.onSurface,
    shape = MaterialTheme.shapes.small,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          Icons.Outlined.Link,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
          stringResource(Res.string.surveyeditor_dataset_linked_to, formTitle),
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      Text(
        stringResource(
          if (isMap) Res.string.surveyeditor_dataset_linked_form_map_layer
          else Res.string.surveyeditor_dataset_linked_form_data_table
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onEditForm) {
          Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(stringResource(Res.string.surveyeditor_dataset_edit_form))
        }
        if (!isReadOnly) {
          OutlinedButton(onClick = onUnlink) {
            Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(Res.string.surveyeditor_dataset_unlink_form))
          }
        }
      }
    }
  }
}

@Composable
private fun UnlinkedFormCard(
  datasetKind: DatasetKind,
  isReadOnly: Boolean,
  onCreateForm: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor = MaterialTheme.colorScheme.onSurface,
    shape = MaterialTheme.shapes.small,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        stringResource(
          when (datasetKind) {
            DatasetKind.MAP_LAYER -> Res.string.surveyeditor_dataset_no_form_map_layer
            DatasetKind.DATA_TABLE -> Res.string.surveyeditor_dataset_no_form_data_table
          }
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (!isReadOnly) {
        Button(onClick = onCreateForm) {
          Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(
            stringResource(
              when (datasetKind) {
                DatasetKind.MAP_LAYER -> Res.string.surveyeditor_dataset_create_form_map_layer
                DatasetKind.DATA_TABLE -> Res.string.surveyeditor_dataset_create_form_data_table
              }
            )
          )
        }
      }
    }
  }
}
