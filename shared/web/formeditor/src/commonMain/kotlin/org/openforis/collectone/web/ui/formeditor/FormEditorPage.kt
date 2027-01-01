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
package org.openforis.collectone.web.ui.formeditor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key as eventKey
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.app.domain.model.editor.SaveToMode
import org.openforis.collectone.ui.FormRunnerViewModel
import org.openforis.collectone.ui.controls.FilledTonalButton
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_add_question
import org.openforis.collectone.web.ui.formeditor.canvas.CanvasStatusOverlay
import org.openforis.collectone.web.ui.formeditor.canvas.FlowCanvasPanel
import org.openforis.collectone.web.ui.formeditor.concepts.ConceptSearchDialog
import org.openforis.collectone.web.ui.formeditor.concepts.ImportMatchesCard
import org.openforis.collectone.web.ui.formeditor.concepts.TemplateUpdateReviewCard
import org.openforis.collectone.web.ui.formeditor.properties.QuestionPropertiesPanel
import org.openforis.collectone.web.ui.formeditor.webpreview.WebLayoutCanvasPanel

/** Aggregated UI state collected from the split Form editor ViewModels. */
data class FormEditorPageState(
  val editor: FormEditorUiState,
  val preview: FormPreviewUiState = FormPreviewUiState(),
  val conceptLinks: FormConceptLinkUiState = FormConceptLinkUiState(),
)

/** Core Form editor shell actions (selection, settings, undo/redo, templates). */
data class FormEditorShellActions(
  val selection: FormSelectionActions,
  val settings: FormSettingsActions,
  val undoRedo: FormUndoRedoActions,
  val template: TemplateActions,
)

/** Actions for editing questions, sections, choices, and save-to / status rules. */
data class FormEditorSchemaActions(
  val question: QuestionActions,
  val section: SectionActions,
  val choice: ChoiceActions,
  val saveTo: SaveToActions,
  val statusRule: StatusRuleActions,
)

/** Actions for previewing the form and linking vocabulary concepts. */
data class FormEditorToolActions(
  val preview: PreviewActions,
  val conceptLink: ConceptLinkActions,
)

/** Host-provided callbacks bridging the Form editor to the enclosing survey or library. */
data class FormEditorHostCallbacks(
  val onCreateDataset: (() -> Unit)? = null,
  val onDelete: (() -> Unit)? = null,
  val onSaveToModeChange: ((SaveToMode) -> Unit)? = null,
  val onOpenDataset: ((String) -> Unit)? = null,
  val onUnlinkDataset: ((String) -> Unit)? = null,
  val onCreateFormForDataset: ((String) -> Unit)? = null,
  val onOpenForm: ((String) -> Unit)? = null,
  val onCreateChoiceDataset: ((kind: DatasetKind, questionKey: String) -> Unit)? = null,
)

/**
 * Visual Form editor page: a flow canvas previewing every screen of the Form, connected by arrows
 * for each potential transition implied by display logic, plus a properties panel for the selected
 * screen and an in-browser preview that runs the generated XForms through [MobileFormRunner].
 *
 * The same page edits a survey's Forms and an organization's library templates
 * ([FormEditorUiState.isTemplate]); for a template, the host passes its metadata fields as
 * [templateDetails] and no dataset callbacks.
 */
@Composable
fun FormEditorPage(
  viewModels: FormEditorViewModels,
  isDarkTheme: Boolean,
  modifier: Modifier = Modifier,
  onCreateDataset: (() -> Unit)? = null,
  onDelete: (() -> Unit)? = null,
  onSaveToModeChange: ((SaveToMode) -> Unit)? = null,
  onOpenDataset: ((String) -> Unit)? = null,
  onUnlinkDataset: ((String) -> Unit)? = null,
  onCreateFormForDataset: ((String) -> Unit)? = null,
  onOpenForm: ((String) -> Unit)? = null,
  onCreateChoiceDataset: ((kind: DatasetKind, questionKey: String) -> Unit)? = null,
  templateDetails: (@Composable () -> Unit)? = null,
) {
  val uiState by viewModels.editor.uiState.collectAsState()
  val previewUiState by viewModels.preview.uiState.collectAsState()
  val conceptLinkUiState by viewModels.conceptLinks.uiState.collectAsState()
  val previewController by viewModels.preview.previewController.collectAsState()
  FormEditorPage(
    state =
      FormEditorPageState(
        editor = uiState,
        preview = previewUiState,
        conceptLinks = conceptLinkUiState,
      ),
    shellActions =
      FormEditorShellActions(
        selection = viewModels.editor,
        settings = viewModels.editor,
        undoRedo = viewModels.editor,
        template = viewModels.editor,
      ),
    schemaActions =
      FormEditorSchemaActions(
        question = viewModels.questions,
        section = viewModels.questions,
        choice = viewModels.choices,
        saveTo = viewModels.saveTo,
        statusRule = viewModels.saveTo,
      ),
    toolActions =
      FormEditorToolActions(
        preview = viewModels.preview,
        conceptLink = viewModels.conceptLinks,
      ),
    isDarkTheme = isDarkTheme,
    modifier = modifier,
    previewController = previewController,
    hostCallbacks =
      FormEditorHostCallbacks(
        onCreateDataset = onCreateDataset,
        onDelete = onDelete,
        onSaveToModeChange = onSaveToModeChange,
        onOpenDataset = onOpenDataset,
        onUnlinkDataset = onUnlinkDataset,
        onCreateFormForDataset = onCreateFormForDataset,
        onOpenForm = onOpenForm,
        onCreateChoiceDataset = onCreateChoiceDataset,
      ),
    templateDetails = templateDetails,
  )
}

@Composable
fun FormEditorPage(
  state: FormEditorPageState,
  shellActions: FormEditorShellActions,
  schemaActions: FormEditorSchemaActions,
  toolActions: FormEditorToolActions,
  isDarkTheme: Boolean,
  modifier: Modifier = Modifier,
  /** Runner of the open preview ([FormPreviewViewModel.previewController]). */
  previewController: FormRunnerViewModel? = null,
  hostCallbacks: FormEditorHostCallbacks = FormEditorHostCallbacks(),
  /**
   * Template metadata fields (description, purposes) that the host of a template's Form editor
   * ([FormEditorUiState.isTemplate]) shows in Form properties, in place of the survey's submission
   * settings.
   */
  templateDetails: (@Composable () -> Unit)? = null,
) {
  val uiState = state.editor
  val linkedDataset = uiState.datasets.firstOrNull { it.isLinkedToThisForm }
  val createDatasetAction =
    hostCallbacks.onCreateDataset.takeIf {
      !uiState.isReadOnly && uiState.form.saveTo.mode == SaveToMode.CREATE && linkedDataset == null
    }
  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.surface)
        .undoRedoShortcuts(uiState, shellActions.undoRedo)
  ) {
    FormEditorContent(
      state = state,
      shellActions = shellActions,
      schemaActions = schemaActions,
      toolActions = toolActions,
      isDarkTheme = isDarkTheme,
      previewController = previewController,
      createDatasetAction = createDatasetAction,
      hostCallbacks = hostCallbacks,
      templateDetails = templateDetails,
    )
  }
}

@Composable
private fun FormEditorContent(
  state: FormEditorPageState,
  shellActions: FormEditorShellActions,
  schemaActions: FormEditorSchemaActions,
  toolActions: FormEditorToolActions,
  isDarkTheme: Boolean,
  previewController: FormRunnerViewModel?,
  createDatasetAction: (() -> Unit)?,
  hostCallbacks: FormEditorHostCallbacks,
  templateDetails: (@Composable () -> Unit)?,
) {
  val uiState = state.editor
  val fieldFocusCoordinator = rememberEditorFieldFocusCoordinator(uiState.selectedKey)
  Column(modifier = Modifier.fillMaxSize()) {
    FormEditorToolbar(
      uiState,
      shellActions.selection,
      shellActions.undoRedo,
      toolActions.preview,
      shellActions.template,
      createDatasetAction,
      hostCallbacks.onDelete.takeIf { !uiState.isReadOnly },
    )
    ImportMatchesCard(
      uiState,
      state.conceptLinks,
      toolActions.conceptLink,
      Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
    )
    TemplateUpdateReviewCard(
      uiState,
      shellActions.template,
      Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    // The canvas and the properties panel fill the page edge to edge: a white canvas, the
    // draggable divider, then the panel on the page's own surface.
    CompositionLocalProvider(LocalEditorFieldFocusCoordinator provides fieldFocusCoordinator) {
      Row(modifier = Modifier.fillMaxSize()) {
        FormCanvasBox(
          uiState,
          shellActions.selection,
          shellActions.settings,
          schemaActions.question,
          schemaActions.section,
          schemaActions.choice,
          Modifier.weight(1f)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
        )
        FormEditorPanelSeparator(
          widthDp = uiState.sidePanelWidthDp,
          onWidthChange = shellActions.selection::updateSidePanelWidth,
          modifier = Modifier.fillMaxHeight(),
        )
        QuestionPropertiesPanel(
          uiState,
          state.conceptLinks,
          shellActions.selection,
          shellActions.settings,
          schemaActions.question,
          schemaActions.section,
          schemaActions.choice,
          schemaActions.saveTo,
          schemaActions.statusRule,
          toolActions.conceptLink,
          hostCallbacks.onSaveToModeChange ?: schemaActions.saveTo::setSaveToMode,
          hostCallbacks.onOpenDataset,
          createDatasetAction,
          hostCallbacks.onUnlinkDataset.takeIf { !uiState.isReadOnly },
          hostCallbacks.onCreateFormForDataset.takeIf { !uiState.isReadOnly },
          hostCallbacks.onOpenForm,
          hostCallbacks.onCreateChoiceDataset.takeIf { !uiState.isReadOnly },
          templateDetails,
          Modifier.width(uiState.sidePanelWidthDp.dp).fillMaxHeight(),
        )
      }
    }
  }

  if (state.preview.isPreviewOpen) {
    FormPreviewOverlay(
      uiState,
      state.preview,
      toolActions.preview,
      shellActions.selection,
      previewController,
      isDarkTheme,
    )
  }
  ConceptSearchDialog(uiState, state.conceptLinks, toolActions.conceptLink)
}

private fun Modifier.undoRedoShortcuts(
  uiState: FormEditorUiState,
  actions: FormUndoRedoActions,
): Modifier = onPreviewKeyEvent { event ->
  if (event.type != KeyEventType.KeyDown || (!event.isCtrlPressed && !event.isMetaPressed)) {
    return@onPreviewKeyEvent false
  }
  when {
    event.eventKey == Key.Z && event.isShiftPressed -> {
      if (uiState.canRedo) actions.redo()
      true
    }
    event.eventKey == Key.Z && !event.isShiftPressed -> {
      if (uiState.canUndo) actions.undo()
      true
    }
    event.eventKey == Key.Y && !event.isShiftPressed -> {
      if (uiState.canRedo) actions.redo()
      true
    }
    else -> false
  }
}

@Composable
private fun FormCanvasBox(
  uiState: FormEditorUiState,
  selectionActions: FormSelectionActions,
  settingsActions: FormSettingsActions,
  questionActions: QuestionActions,
  sectionActions: SectionActions,
  choiceActions: ChoiceActions,
  modifier: Modifier = Modifier,
) {
  CompositionLocalProvider(
    LocalDisabledQuestionTypes provides uiState.disabledQuestionTypes,
    LocalQuestionTypeAvailability provides uiState::isQuestionTypeAvailable,
  ) {
    Box(modifier = modifier) {
      when (uiState.previewTarget) {
        FormPreviewTarget.MOBILE ->
          FlowCanvasPanel(
            uiState = uiState,
            selectionActions = selectionActions,
            settingsActions = settingsActions,
            questionActions = questionActions,
            sectionActions = sectionActions,
            choiceActions = choiceActions,
            modifier = Modifier.fillMaxSize(),
          )
        FormPreviewTarget.WEB ->
          WebLayoutCanvasPanel(
            uiState = uiState,
            selectionActions = selectionActions,
            settingsActions = settingsActions,
            questionActions = questionActions,
            sectionActions = sectionActions,
            choiceActions = choiceActions,
            modifier = Modifier.fillMaxSize(),
          )
      }
      CanvasStatusOverlay(
        uiState = uiState,
        actions = selectionActions,
        modifier =
          Modifier.align(Alignment.BottomStart)
            .padding(start = 20.dp, bottom = 24.dp, end = 220.dp),
      )
      if (!uiState.isReadOnly) {
        FloatingAddQuestionButton(
          onAdd = { type, idx -> questionActions.addQuestion(type, idx) },
          onAddSection = { idx ->
            val secId = sectionActions.addSection("Section", repeatable = false, atIndex = idx)
            selectionActions.selectSection(secId)
          },
          onAddRepeatedSection = { idx ->
            val secId = sectionActions.addSection("Section", repeatable = true, atIndex = idx)
            selectionActions.selectSection(secId)
          },
          modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 24.dp),
        )
      }
    }
  }
}

@Composable
private fun FloatingAddQuestionButton(
  onAdd: (EditorQuestionType, Int?) -> Unit,
  onAddSection: ((Int?) -> Unit)? = null,
  onAddRepeatedSection: ((Int?) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  var addingQuestion by remember { mutableStateOf(false) }
  Box(modifier = modifier) {
    FilledTonalButton(
      onClick = { addingQuestion = true },
      shape = MaterialTheme.shapes.large,
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
      colors =
        ButtonDefaults.filledTonalButtonColors(
          containerColor = MaterialTheme.colorScheme.primaryContainer,
          contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
      elevation =
        ButtonDefaults.filledTonalButtonElevation(defaultElevation = 6.dp, hoveredElevation = 8.dp),
    ) {
      Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(8.dp))
      Text(stringResource(Res.string.formeditor_add_question))
    }
    AddQuestionMenu(
      expanded = addingQuestion,
      onDismiss = { addingQuestion = false },
      onAdd = onAdd,
      onAddSection = onAddSection,
      onAddRepeatedSection = onAddRepeatedSection,
    )
  }
}
