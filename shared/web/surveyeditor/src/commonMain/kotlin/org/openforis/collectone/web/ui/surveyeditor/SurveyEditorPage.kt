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
package org.openforis.collectone.web.ui.surveyeditor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.web.ui.common.SidePanelSeparator
import org.openforis.collectone.web.ui.common.SidePanelSeparatorWidth
import org.openforis.collectone.web.ui.formeditor.FormEditorPage
import org.openforis.collectone.web.ui.surveyeditor.dataset.EntityDatasetEditor
import org.openforis.collectone.web.ui.surveyeditor.details.SurveyDetailsPane
import org.openforis.collectone.web.ui.surveyeditor.sharing.SharingPane
import org.openforis.collectone.web.ui.surveyoutcome.SurveyOutcomeActions
import org.openforis.collectone.web.ui.surveyoutcome.SurveyOutcomeCard

/** Convenience entry point collecting all 5 split Survey editor ViewModels. */
@Composable
fun SurveyEditorPage(
  viewModels: SurveyEditorViewModels,
  isDarkTheme: Boolean,
  modifier: Modifier = Modifier,
  isLoading: Boolean = false,
  header:
    @Composable
    (
      navigationIcon: @Composable () -> Unit,
      context: @Composable () -> Unit,
      headerActions: @Composable () -> Unit,
    ) -> Unit,
) {
  val uiState by viewModels.editor.uiState.collectAsState()
  val detailsUiState by viewModels.details.uiState.collectAsState()
  val sharingUiState by viewModels.sharing.uiState.collectAsState()
  val datasetsUiState by viewModels.datasets.uiState.collectAsState()
  SurveyEditorPage(
    uiState = uiState,
    detailsUiState = detailsUiState,
    sharingUiState = sharingUiState,
    datasetsUiState = datasetsUiState,
    navigationActions = viewModels.editor,
    lifecycleActions = viewModels.editor,
    outcomeActions = viewModels.editor,
    detailsActions = viewModels.details,
    purposeActions = viewModels.details,
    sharingActions = viewModels.sharing,
    datasetActions = viewModels.datasets,
    samplePlotActions = viewModels.datasets,
    plotReviewActions = viewModels.datasets,
    formCatalogActions = viewModels.forms,
    formDatasetLinkActions = viewModels.forms,
    isDarkTheme = isDarkTheme,
    modifier = modifier,
    isLoading = isLoading,
    header = header,
  )
}

/**
 * Survey editor page: the app header with publishing controls, a resizable left-hand navigation
 * list (Survey details, Sharing, Forms, Map layers, Data tables; drag its right border to resize it
 * via [SidePanelSeparator]), and a content pane showing the editor for the selected item.
 */
@Composable
fun SurveyEditorPage(
  uiState: SurveyEditorUiState,
  detailsUiState: SurveyDetailsUiState,
  sharingUiState: SurveySharingUiState,
  datasetsUiState: SurveyDatasetsUiState,
  navigationActions: SurveyNavigationActions,
  lifecycleActions: SurveyLifecycleActions,
  outcomeActions: SurveyOutcomeActions,
  detailsActions: SurveyDetailsActions,
  purposeActions: PurposeActions,
  sharingActions: SharingActions,
  datasetActions: DatasetActions,
  samplePlotActions: SamplePlotActions,
  plotReviewActions: PlotReviewActions,
  formCatalogActions: FormCatalogActions,
  formDatasetLinkActions: FormDatasetLinkActions,
  isDarkTheme: Boolean,
  modifier: Modifier = Modifier,
  isLoading: Boolean = false,
  header:
    @Composable
    (
      navigationIcon: @Composable () -> Unit,
      context: @Composable () -> Unit,
      headerActions: @Composable () -> Unit,
    ) -> Unit,
) {
  Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
    Column(modifier = Modifier.fillMaxSize()) {
      SurveyEditorTopBar(uiState, lifecycleActions, header)
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      uiState.readOnlyMessage?.let { message ->
        ReadOnlyBanner(stringResource(message), uiState, lifecycleActions)
      }
      uiState.outcomeCard?.let { card ->
        SurveyOutcomeCard(
          card = card,
          actions = outcomeActions,
          modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp).widthIn(max = 760.dp),
        )
      }
      val choiceDatasetCreation = rememberChoiceDatasetCreationState()
      ChoiceDatasetCreationDialogs(
        state = choiceDatasetCreation,
        uiState = datasetsUiState,
        library = uiState.library,
        datasetActions = datasetActions,
        samplePlotActions = samplePlotActions,
        plotReviewActions = plotReviewActions,
        formCatalogActions = formCatalogActions,
        formDatasetLinkActions = formDatasetLinkActions,
        navigationActions = navigationActions,
      )

      if (isLoading && uiState.surveyId.isBlank()) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      } else {
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
          SurveyNavigation(
            uiState = uiState,
            navigationActions = navigationActions,
            formCatalogActions = formCatalogActions,
            datasetActions = datasetActions,
            samplePlotActions = samplePlotActions,
            modifier = Modifier.width(uiState.sidePanelWidthDp.dp).fillMaxHeight(),
          )
          SidePanelSeparator(
            widthDp = uiState.sidePanelWidthDp,
            onWidthChange = navigationActions::updateSidePanelWidth,
            modifier = Modifier.width(SidePanelSeparatorWidth).fillMaxHeight(),
          )
          Surface(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            color = MaterialTheme.colorScheme.surface,
          ) {
            SurveyEditorSectionContent(
              uiState = uiState,
              detailsUiState = detailsUiState,
              sharingUiState = sharingUiState,
              datasetsUiState = datasetsUiState,
              navigationActions = navigationActions,
              lifecycleActions = lifecycleActions,
              detailsActions = detailsActions,
              purposeActions = purposeActions,
              sharingActions = sharingActions,
              datasetActions = datasetActions,
              samplePlotActions = samplePlotActions,
              plotReviewActions = plotReviewActions,
              formCatalogActions = formCatalogActions,
              formDatasetLinkActions = formDatasetLinkActions,
              choiceDatasetCreation = choiceDatasetCreation,
              isDarkTheme = isDarkTheme,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SurveyEditorSectionContent(
  uiState: SurveyEditorUiState,
  detailsUiState: SurveyDetailsUiState,
  sharingUiState: SurveySharingUiState,
  datasetsUiState: SurveyDatasetsUiState,
  navigationActions: SurveyNavigationActions,
  lifecycleActions: SurveyLifecycleActions,
  detailsActions: SurveyDetailsActions,
  purposeActions: PurposeActions,
  sharingActions: SharingActions,
  datasetActions: DatasetActions,
  samplePlotActions: SamplePlotActions,
  plotReviewActions: PlotReviewActions,
  formCatalogActions: FormCatalogActions,
  formDatasetLinkActions: FormDatasetLinkActions,
  choiceDatasetCreation: ChoiceDatasetCreationState,
  isDarkTheme: Boolean,
) {
  when (val section = uiState.section) {
    SurveyEditorSection.Details ->
      SurveyDetailsPane(
        uiState = detailsUiState,
        issueCount = uiState.issueCount,
        detailsActions = detailsActions,
        purposeActions = purposeActions,
        lifecycleActions = lifecycleActions,
        navigationActions = navigationActions,
      )
    SurveyEditorSection.Sharing -> SharingPane(sharingUiState, sharingActions)
    is SurveyEditorSection.Form ->
      uiState.selectedForm?.let { entry ->
        SurveyFormSectionContent(
          entryKey = entry.key,
          uiState = uiState,
          navigationActions = navigationActions,
          formCatalogActions = formCatalogActions,
          formDatasetLinkActions = formDatasetLinkActions,
          choiceDatasetCreation = choiceDatasetCreation,
          isDarkTheme = isDarkTheme,
        )
      }
    is SurveyEditorSection.Dataset ->
      uiState.selectedDataset?.let { dataset ->
        key(section.key) {
          EntityDatasetEditor(
            uiState = datasetsUiState,
            dataset = dataset,
            datasetActions = datasetActions,
            samplePlotActions = samplePlotActions,
            plotReviewActions = plotReviewActions,
            formDatasetLinkActions = formDatasetLinkActions,
            navigationActions = navigationActions,
          )
        }
      }
  }
}

@Composable
private fun SurveyFormSectionContent(
  entryKey: String,
  uiState: SurveyEditorUiState,
  navigationActions: SurveyNavigationActions,
  formCatalogActions: FormCatalogActions,
  formDatasetLinkActions: FormDatasetLinkActions,
  choiceDatasetCreation: ChoiceDatasetCreationState,
  isDarkTheme: Boolean,
) {
  key(entryKey) {
    val formEditor = remember(entryKey) { navigationActions.formEditor(entryKey) }
    FormEditorPage(
      viewModels = formEditor,
      isDarkTheme = isDarkTheme,
      onCreateDataset =
        if (uiState.isReadOnly) null
        else ({ formDatasetLinkActions.createDatasetForForm(entryKey) }),
      onDelete = if (uiState.isReadOnly) null else ({ formCatalogActions.deleteForm(entryKey) }),
      onSaveToModeChange = { formDatasetLinkActions.setFormSaveToMode(entryKey, it) },
      onOpenDataset = { id ->
        uiState.datasets
          .firstOrNull { it.id == id }
          ?.let { navigationActions.select(SurveyEditorSection.Dataset(it.key)) }
      },
      onUnlinkDataset =
        if (uiState.isReadOnly) null
        else ({ datasetKey -> formDatasetLinkActions.unlinkDataset(datasetKey) }),
      onCreateFormForDataset =
        if (uiState.isReadOnly) null
        else
          ({ datasetKey -> formDatasetLinkActions.createFormForDataset(datasetKey, open = false) }),
      onOpenForm = { formKey -> navigationActions.select(SurveyEditorSection.Form(formKey)) },
      onCreateChoiceDataset =
        if (uiState.isReadOnly) null
        else ({ kind, questionKey -> choiceDatasetCreation.request(entryKey, questionKey, kind) }),
    )
  }
}
