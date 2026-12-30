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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.web.ui.common.SidePanelSeparator
import org.openforis.collectone.web.ui.common.SidePanelSeparatorWidth
import org.openforis.collectone.web.ui.formeditor.FormEditorPage
import org.openforis.collectone.web.ui.formeditor.FormEditorViewModels
import org.openforis.collectone.web.ui.surveyeditor.dataset.EntityDatasetEditor
import org.openforis.collectone.web.ui.surveyeditor.details.SurveyDetailsPane
import org.openforis.collectone.web.ui.surveyeditor.details.SurveyImageryPane
import org.openforis.collectone.web.ui.surveyeditor.details.SurveyPurposesPane
import org.openforis.collectone.web.ui.surveyeditor.sharing.SharingPane
import org.openforis.collectone.web.ui.surveyoutcome.SurveyOutcomeActions
import org.openforis.collectone.web.ui.surveyoutcome.SurveyOutcomeCard

/** Aggregated UI state collected from the split Survey editor ViewModels. */
data class SurveyEditorPageState(
  val editor: SurveyEditorUiState,
  val details: SurveyDetailsUiState,
  val sharing: SurveySharingUiState,
  val datasets: SurveyDatasetsUiState,
)

/** Survey-level navigation, lifecycle, and outcome actions. */
data class SurveyEditorShellActions(
  val navigation: SurveyNavigationActions,
  val lifecycle: SurveyLifecycleActions,
  val outcome: SurveyOutcomeActions,
)

/** Actions for editing survey details, purpose, and sharing settings. */
data class SurveyEditorMetadataActions(
  val details: SurveyDetailsActions,
  val purpose: PurposeActions,
  val sharing: SharingActions,
)

/** Actions for editing survey datasets, sample plots, plot reviews, and forms. */
data class SurveyEditorContentActions(
  val dataset: DatasetActions,
  val samplePlot: SamplePlotActions,
  val plotReview: PlotReviewActions,
  val formCatalog: FormCatalogActions,
  val formDatasetLink: FormDatasetLinkActions,
)

/** Convenience entry point collecting all 5 split Survey editor ViewModels. */
@Composable
fun SurveyEditorPage(
  viewModels: SurveyEditorViewModels,
  isDarkTheme: Boolean,
  modifier: Modifier = Modifier,
  isLoading: Boolean = false,
  header: @Composable (SurveyEditorHeaderSlots) -> Unit,
) {
  val uiState by viewModels.editor.uiState.collectAsState()
  val detailsUiState by viewModels.details.uiState.collectAsState()
  val sharingUiState by viewModels.sharing.uiState.collectAsState()
  val datasetsUiState by viewModels.datasets.uiState.collectAsState()
  SurveyEditorPage(
    state =
      SurveyEditorPageState(
        editor = uiState,
        details = detailsUiState,
        sharing = sharingUiState,
        datasets = datasetsUiState,
      ),
    shellActions =
      SurveyEditorShellActions(
        navigation = viewModels.editor,
        lifecycle = viewModels.editor,
        outcome = viewModels.editor,
      ),
    metadataActions =
      SurveyEditorMetadataActions(
        details = viewModels.details,
        purpose = viewModels.details,
        sharing = viewModels.sharing,
      ),
    contentActions =
      SurveyEditorContentActions(
        dataset = viewModels.datasets,
        samplePlot = viewModels.datasets,
        plotReview = viewModels.datasets,
        formCatalog = viewModels.forms,
        formDatasetLink = viewModels.forms,
      ),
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
  state: SurveyEditorPageState,
  shellActions: SurveyEditorShellActions,
  metadataActions: SurveyEditorMetadataActions,
  contentActions: SurveyEditorContentActions,
  isDarkTheme: Boolean,
  modifier: Modifier = Modifier,
  isLoading: Boolean = false,
  header: @Composable (SurveyEditorHeaderSlots) -> Unit,
) {
  val uiState = state.editor
  val selectedForm = uiState.selectedForm
  val activeFormEditor = selectedForm?.let { entry ->
    remember(entry.key, uiState.survey.surveyId) { shellActions.navigation.formEditor(entry.key) }
  }
  val selectedDataset = uiState.selectedDataset
  var datasetUndoRedoGeneration by remember(selectedDataset?.key) { mutableIntStateOf(0) }
  val topBarSection =
    rememberTopBarSection(
      state = state,
      selectedFormKey = selectedForm?.key,
      activeFormEditor = activeFormEditor,
      selectedDataset = selectedDataset,
      contentActions = contentActions,
      onDatasetUndoRedo = { datasetUndoRedoGeneration++ },
    )
  Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
    Column(modifier = Modifier.fillMaxSize()) {
      SurveyEditorTopBar(uiState, shellActions.lifecycle, topBarSection, header)
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      uiState.readOnlyMessage?.let { message ->
        ReadOnlyBanner(stringResource(message), uiState.survey, shellActions.lifecycle)
      }
      uiState.session.outcomeCard?.let { card ->
        SurveyOutcomeCard(
          card = card,
          actions = shellActions.outcome,
          modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp).widthIn(max = 760.dp),
        )
      }
      val choiceDatasetCreation = rememberChoiceDatasetCreationState()
      ChoiceDatasetCreationDialogs(
        state = choiceDatasetCreation,
        uiState = state.datasets,
        library = uiState.context.library,
        datasetActions = contentActions.dataset,
        samplePlotActions = contentActions.samplePlot,
        plotReviewActions = contentActions.plotReview,
        formCatalogActions = contentActions.formCatalog,
        formDatasetLinkActions = contentActions.formDatasetLink,
        navigationActions = shellActions.navigation,
      )

      if (isLoading && uiState.survey.surveyId.isBlank()) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      } else {
        SurveyEditorWorkspaceBody(
          state = state,
          shellActions = shellActions,
          metadataActions = metadataActions,
          contentActions = contentActions,
          choiceDatasetCreation = choiceDatasetCreation,
          activeFormEditor = activeFormEditor,
          datasetUndoRedoGeneration = datasetUndoRedoGeneration,
          isDarkTheme = isDarkTheme,
          modifier = Modifier.weight(1f).fillMaxWidth(),
        )
      }
    }
  }
}

@Composable
private fun SurveyEditorWorkspaceBody(
  state: SurveyEditorPageState,
  shellActions: SurveyEditorShellActions,
  metadataActions: SurveyEditorMetadataActions,
  contentActions: SurveyEditorContentActions,
  choiceDatasetCreation: ChoiceDatasetCreationState,
  activeFormEditor: FormEditorViewModels?,
  datasetUndoRedoGeneration: Int,
  isDarkTheme: Boolean,
  modifier: Modifier = Modifier,
) {
  val uiState = state.editor
  Row(modifier = modifier) {
    SurveyNavigation(
      uiState = uiState,
      navigationActions = shellActions.navigation,
      formCatalogActions = contentActions.formCatalog,
      datasetActions = contentActions.dataset,
      samplePlotActions = contentActions.samplePlot,
      modifier = Modifier.width(uiState.session.sidePanelWidthDp.dp).fillMaxHeight(),
    )
    SidePanelSeparator(
      widthDp = uiState.session.sidePanelWidthDp,
      onWidthChange = shellActions.navigation::updateSidePanelWidth,
      modifier = Modifier.width(SidePanelSeparatorWidth).fillMaxHeight(),
    )
    Surface(
      modifier = Modifier.weight(1f).fillMaxHeight(),
      color = MaterialTheme.colorScheme.surface,
    ) {
      SurveyEditorSectionContent(
        state = state,
        shellActions = shellActions,
        metadataActions = metadataActions,
        contentActions = contentActions,
        choiceDatasetCreation = choiceDatasetCreation,
        activeFormEditor = activeFormEditor,
        datasetUndoRedoGeneration = datasetUndoRedoGeneration,
        isDarkTheme = isDarkTheme,
      )
    }
  }
}

@Composable
private fun rememberTopBarSection(
  state: SurveyEditorPageState,
  selectedFormKey: String?,
  activeFormEditor: FormEditorViewModels?,
  selectedDataset: EntityDataset?,
  contentActions: SurveyEditorContentActions,
  onDatasetUndoRedo: () -> Unit,
): SurveyEditorTopBarSection {
  val uiState = state.editor
  if (selectedFormKey != null && activeFormEditor != null) {
    val formUiState by activeFormEditor.editor.uiState.collectAsState()
    return SurveyEditorTopBarSection.Form(
      formKey = selectedFormKey,
      uiState = formUiState,
      selectionActions = activeFormEditor.editor,
      undoRedoActions = activeFormEditor.editor,
      previewActions = activeFormEditor.preview,
      templateActions = activeFormEditor.editor,
      onCreateDataset =
        if (uiState.isReadOnly) null
        else ({ contentActions.formDatasetLink.createDatasetForForm(selectedFormKey) }),
      onDelete =
        if (uiState.isReadOnly) null
        else ({ contentActions.formCatalog.deleteForm(selectedFormKey) }),
    )
  }
  if (selectedDataset != null) {
    return SurveyEditorTopBarSection.Dataset(
      dataset = selectedDataset,
      issueCount = uiState.datasetIssueCount(selectedDataset),
      canUndo = state.datasets.canUndoDataset(selectedDataset.key),
      canRedo = state.datasets.canRedoDataset(selectedDataset.key),
      onUndo = {
        if (state.datasets.canUndoDataset(selectedDataset.key)) {
          onDatasetUndoRedo()
          contentActions.dataset.undoDataset(selectedDataset.key)
        }
      },
      onRedo = {
        if (state.datasets.canRedoDataset(selectedDataset.key)) {
          onDatasetUndoRedo()
          contentActions.dataset.redoDataset(selectedDataset.key)
        }
      },
      onDelete = { contentActions.dataset.deleteDataset(selectedDataset.key) },
    )
  }
  return SurveyEditorTopBarSection.SurveyLevel
}

@Composable
private fun SurveyEditorSectionContent(
  state: SurveyEditorPageState,
  shellActions: SurveyEditorShellActions,
  metadataActions: SurveyEditorMetadataActions,
  contentActions: SurveyEditorContentActions,
  choiceDatasetCreation: ChoiceDatasetCreationState,
  activeFormEditor: FormEditorViewModels?,
  datasetUndoRedoGeneration: Int,
  isDarkTheme: Boolean,
) {
  val uiState = state.editor
  when (val section = uiState.session.section) {
    SurveyEditorSection.Details ->
      SurveyDetailsPane(
        uiState = state.details,
        issueCount = uiState.issueCount,
        detailsActions = metadataActions.details,
        lifecycleActions = shellActions.lifecycle,
        navigationActions = shellActions.navigation,
      )
    SurveyEditorSection.Purposes ->
      SurveyPurposesPane(uiState = state.details, actions = metadataActions.purpose)
    SurveyEditorSection.ImagerySources ->
      SurveyImageryPane(uiState = state.details, actions = metadataActions.details)
    SurveyEditorSection.Sharing -> SharingPane(state.sharing, metadataActions.sharing)
    is SurveyEditorSection.Form ->
      uiState.selectedForm?.let { entry ->
        SurveyFormSectionContent(
          entryKey = entry.key,
          formEditor = activeFormEditor ?: shellActions.navigation.formEditor(entry.key),
          uiState = uiState,
          navigationActions = shellActions.navigation,
          formCatalogActions = contentActions.formCatalog,
          formDatasetLinkActions = contentActions.formDatasetLink,
          choiceDatasetCreation = choiceDatasetCreation,
          isDarkTheme = isDarkTheme,
        )
      }
    is SurveyEditorSection.Dataset ->
      uiState.selectedDataset?.let { dataset ->
        key(section.key) {
          EntityDatasetEditor(
            uiState = state.datasets,
            dataset = dataset,
            datasetActions = contentActions.dataset,
            samplePlotActions = contentActions.samplePlot,
            plotReviewActions = contentActions.plotReview,
            formDatasetLinkActions = contentActions.formDatasetLink,
            navigationActions = shellActions.navigation,
            showHeader = false,
            undoRedoGeneration = datasetUndoRedoGeneration,
          )
        }
      }
  }
}

@Composable
private fun SurveyFormSectionContent(
  entryKey: String,
  formEditor: FormEditorViewModels,
  uiState: SurveyEditorUiState,
  navigationActions: SurveyNavigationActions,
  formCatalogActions: FormCatalogActions,
  formDatasetLinkActions: FormDatasetLinkActions,
  choiceDatasetCreation: ChoiceDatasetCreationState,
  isDarkTheme: Boolean,
) {
  key(entryKey) {
    FormEditorPage(
      viewModels = formEditor,
      isDarkTheme = isDarkTheme,
      showToolbar = false,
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
