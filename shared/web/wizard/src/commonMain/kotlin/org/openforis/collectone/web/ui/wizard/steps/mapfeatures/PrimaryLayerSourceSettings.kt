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
package org.openforis.collectone.web.ui.wizard.steps.mapfeatures

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.plotreview.PlotReviewOptions
import org.openforis.collectone.app.ui.text.UiText
import org.openforis.collectone.app.ui.text.pluralRes
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.ui.BadgeTone
import org.openforis.collectone.ui.TonalBadge
import org.openforis.collectone.ui.controls.OutlinedButton
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.Switch
import org.openforis.collectone.web.domain.model.editor.MapLayerImportPreview
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_plot_review
import org.openforis.collectone.web.resources.wizard_allow_field_creation
import org.openforis.collectone.web.resources.wizard_allow_field_creation_supporting
import org.openforis.collectone.web.resources.wizard_also_allow_field_creation
import org.openforis.collectone.web.resources.wizard_also_allow_field_creation_supporting
import org.openforis.collectone.web.resources.wizard_freeform_example_preview_note
import org.openforis.collectone.web.resources.wizard_geometry_type
import org.openforis.collectone.web.resources.wizard_import_features_choose_file
import org.openforis.collectone.web.resources.wizard_import_features_loaded
import org.openforis.collectone.web.resources.wizard_import_features_supporting
import org.openforis.collectone.web.resources.wizard_import_features_title
import org.openforis.collectone.web.resources.wizard_sample_design_supporting
import org.openforis.collectone.web.resources.wizard_sample_design_title
import org.openforis.collectone.web.ui.common.DropdownSelector
import org.openforis.collectone.web.ui.common.TextFilePickResult
import org.openforis.collectone.web.ui.common.TextFilePicker
import org.openforis.collectone.web.ui.surveyeditor.IssueList
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorActions
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorUiState
import org.openforis.collectone.web.ui.surveyeditor.area.GEOMETRY_FILE_ACCEPT
import org.openforis.collectone.web.ui.surveyeditor.sampling.PlotFieldValidationPanel
import org.openforis.collectone.web.ui.surveyeditor.sampling.SamplingDesignPanel
import org.openforis.collectone.web.ui.surveyeditor.toIssueLine
import org.openforis.collectone.web.ui.wizard.CreateSurveyWizardActions
import org.openforis.collectone.web.ui.wizard.CreateSurveyWizardUiState
import org.openforis.collectone.web.ui.wizard.WizardMapFeaturesState
import org.openforis.collectone.web.ui.wizard.steps.WizardSectionTitle

// ---------------------------------------------------------------------------------------------
// Step 4: Map features
// ---------------------------------------------------------------------------------------------

/** Settings of a layer whose features are drawn in the field. */
@Composable
internal fun FreeformLayerSettings(
  uiState: WizardMapFeaturesState,
  actions: CreateSurveyWizardActions,
  primaryLayer: EntityDataset,
  requiresEudrGuardrail: Boolean,
  showingExampleFeatures: Boolean = false,
) {
  val allowedGeometries =
    if (requiresEudrGuardrail && !uiState.eudrPlotsUnderFourHaConfirmed) {
      listOf(GeometryType.POLYGON)
    } else {
      GeometryType.entries
    }
  DropdownSelector(
    label = stringResource(Res.string.wizard_geometry_type),
    selectedText = stringResource(primaryLayer.geometryType.pluralRes),
    options = allowedGeometries,
    optionText = { stringResource(it.pluralRes) },
    onSelect = actions::updatePrimaryLayerGeometryType,
  )
  if (showingExampleFeatures) {
    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      shape = MaterialTheme.shapes.small,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
      ) {
        Icon(
          Icons.Outlined.Info,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text =
            stringResource(
              Res.string.wizard_freeform_example_preview_note,
              stringResource(primaryLayer.geometryType.pluralRes).lowercase(),
            ),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = stringResource(Res.string.wizard_allow_field_creation),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
      )
      Text(
        text = stringResource(Res.string.wizard_allow_field_creation_supporting),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = primaryLayer.fieldCreationEnabled,
      onCheckedChange = actions::updatePrimaryLayerFieldCreation,
    )
  }
}

/** Settings of a layer of generated sample plots: the sample design and plot review. */
@Composable
internal fun SamplePlotsLayerSettings(
  uiState: CreateSurveyWizardUiState,
  actions: CreateSurveyWizardActions,
  editorUiState: SurveyEditorUiState,
  editorActions: SurveyEditorActions,
  primaryLayer: EntityDataset,
  pickTextFile: TextFilePicker,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    WizardSectionTitle(stringResource(Res.string.wizard_sample_design_title))
    TonalBadge(
      text = "Collect Earth Online",
      tone = BadgeTone.PRIMARY,
    )
  }
  Text(
    text = stringResource(Res.string.wizard_sample_design_supporting),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
  SamplingDesignPanel(
    uiState = editorUiState,
    actions = editorActions,
    dataset = primaryLayer,
    pickTextFile = pickTextFile,
  )
  val deskForm = uiState.formQuestions.primaryForm
  if (uiState.mapFeatures.offersPlotFieldValidation && deskForm != null) {
    WizardSectionTitle(stringResource(Res.string.surveyeditor_plot_review))
    PlotFieldValidationPanel(
      dataset = primaryLayer,
      options = uiState.mapFeatures.plotReview?.options ?: PlotReviewOptions(),
      deskFormTitle = deskForm.form.title,
      onFieldValidationChange = actions::setPlotFieldValidation,
      onOptionsChange = actions::updatePlotFieldValidation,
    )
  }
}

/** Settings of a layer whose features are imported from a file. */
@Composable
internal fun ImportedLayerSettings(
  actions: CreateSurveyWizardActions,
  editorActions: SurveyEditorActions,
  primaryLayer: EntityDataset,
  pickTextFile: TextFilePicker,
  importPreview: MapLayerImportPreview?,
  onImportPreviewChange: (MapLayerImportPreview?) -> Unit,
  importError: UiText?,
  onImportErrorChange: (UiText?) -> Unit,
) {
  WizardSectionTitle(stringResource(Res.string.wizard_import_features_title))
  Text(
    text = stringResource(Res.string.wizard_import_features_supporting),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    OutlinedButton(
      onClick = {
        onImportErrorChange(null)
        pickTextFile(GEOMETRY_FILE_ACCEPT) { result ->
          when (result) {
            is TextFilePickResult.Picked -> {
              val preview = editorActions.previewMapLayerImport(result.fileName, result.text)
              onImportPreviewChange(preview)
              preview.plan?.let(actions::importPrimaryMapLayer)
            }
            is TextFilePickResult.Failed -> onImportErrorChange(result.message)
            TextFilePickResult.Cancelled -> Unit
          }
        }
      }
    ) {
      Icon(
        Icons.Outlined.UploadFile,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(6.dp))
      Text(stringResource(Res.string.wizard_import_features_choose_file))
    }
    if (primaryLayer.rows.isNotEmpty()) {
      TonalBadge(
        text =
          pluralStringResource(
            Res.plurals.wizard_import_features_loaded,
            primaryLayer.rows.size,
            primaryLayer.rows.size,
            stringResource(primaryLayer.geometryType.pluralRes).lowercase(),
          ),
        tone = BadgeTone.PRIMARY,
      )
    }
  }
  importError?.let { msg ->
    Text(
      text = msg.resolve(),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.error,
    )
  }
  importPreview?.let { preview ->
    IssueList(preview.result.issues.map { it.toIssueLine() })
  }
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = stringResource(Res.string.wizard_also_allow_field_creation),
        style = MaterialTheme.typography.bodyMedium,
      )
      Text(
        text = stringResource(Res.string.wizard_also_allow_field_creation_supporting),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = primaryLayer.fieldCreationEnabled,
      onCheckedChange = actions::updatePrimaryLayerFieldCreation,
    )
  }
}
