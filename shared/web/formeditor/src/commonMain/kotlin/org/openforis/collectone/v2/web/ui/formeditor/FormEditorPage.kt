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
package org.openforis.collectone.v2.web.ui.formeditor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.draw.clip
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
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.v2.app.domain.model.editor.SaveToMode
import org.openforis.collectone.v2.core.forms.ui.FormRunnerViewModel
import org.openforis.collectone.v2.core.forms.ui.controls.FilledTonalButton
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_add_question
import org.openforis.collectone.v2.web.ui.common.SidePanelSeparator
import org.openforis.collectone.v2.web.ui.common.SidePanelSeparatorWidth
import org.openforis.collectone.v2.web.ui.formeditor.canvas.CanvasStatusOverlay
import org.openforis.collectone.v2.web.ui.formeditor.canvas.FlowCanvasPanel
import org.openforis.collectone.v2.web.ui.formeditor.concepts.ConceptSearchDialog
import org.openforis.collectone.v2.web.ui.formeditor.concepts.ImportMatchesCard
import org.openforis.collectone.v2.web.ui.formeditor.concepts.TemplateUpdateReviewCard
import org.openforis.collectone.v2.web.ui.formeditor.properties.QuestionPropertiesPanel
import org.openforis.collectone.v2.web.ui.formeditor.webpreview.WebLayoutCanvasPanel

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
    uiState,
    previewUiState,
    conceptLinkUiState,
    viewModels.editor,
    viewModels.editor,
    viewModels.editor,
    viewModels.questions,
    viewModels.questions,
    viewModels.choices,
    viewModels.saveTo,
    viewModels.saveTo,
    viewModels.preview,
    viewModels.conceptLinks,
    viewModels.editor,
    previewController,
    isDarkTheme,
    modifier,
    onCreateDataset,
    onDelete,
    onSaveToModeChange,
    onOpenDataset,
    onUnlinkDataset,
    onCreateFormForDataset,
    onOpenForm,
    onCreateChoiceDataset,
    templateDetails,
  )
}

@Composable
fun FormEditorPage(
  uiState: FormEditorUiState,
  previewUiState: FormPreviewUiState = FormPreviewUiState(),
  conceptLinkUiState: FormConceptLinkUiState = FormConceptLinkUiState(),
  selectionActions: FormSelectionActions,
  settingsActions: FormSettingsActions,
  undoRedoActions: FormUndoRedoActions,
  questionActions: QuestionActions,
  sectionActions: SectionActions,
  choiceActions: ChoiceActions,
  saveToActions: SaveToActions,
  statusRuleActions: StatusRuleActions,
  previewActions: PreviewActions,
  conceptLinkActions: ConceptLinkActions,
  templateActions: TemplateActions,
  /** Runner of the open preview ([FormPreviewViewModel.previewController]). */
  previewController: FormRunnerViewModel?,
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
  /**
   * Template metadata fields (description, purposes) that the host of a template's Form editor
   * ([FormEditorUiState.isTemplate]) shows in Form properties, in place of the survey's submission
   * settings.
   */
  templateDetails: (@Composable () -> Unit)? = null,
) {
  val linkedDataset = uiState.datasets.firstOrNull { it.isLinkedToThisForm }
  val createDatasetAction = onCreateDataset.takeIf {
    !uiState.isReadOnly && uiState.form.saveTo.mode == SaveToMode.CREATE && linkedDataset == null
  }
  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.surface)
        .undoRedoShortcuts(uiState, undoRedoActions)
  ) {
    FormEditorContent(
      uiState,
      previewUiState,
      conceptLinkUiState,
      selectionActions,
      settingsActions,
      undoRedoActions,
      questionActions,
      sectionActions,
      choiceActions,
      saveToActions,
      statusRuleActions,
      previewActions,
      conceptLinkActions,
      templateActions,
      previewController,
      isDarkTheme,
      createDatasetAction,
      onDelete,
      onSaveToModeChange,
      onOpenDataset,
      onUnlinkDataset,
      onCreateFormForDataset,
      onOpenForm,
      onCreateChoiceDataset,
      templateDetails,
    )
  }
}

@Composable
private fun FormEditorContent(
  uiState: FormEditorUiState,
  previewUiState: FormPreviewUiState,
  conceptLinkUiState: FormConceptLinkUiState,
  selectionActions: FormSelectionActions,
  settingsActions: FormSettingsActions,
  undoRedoActions: FormUndoRedoActions,
  questionActions: QuestionActions,
  sectionActions: SectionActions,
  choiceActions: ChoiceActions,
  saveToActions: SaveToActions,
  statusRuleActions: StatusRuleActions,
  previewActions: PreviewActions,
  conceptLinkActions: ConceptLinkActions,
  templateActions: TemplateActions,
  previewController: FormRunnerViewModel?,
  isDarkTheme: Boolean,
  createDatasetAction: (() -> Unit)?,
  onDelete: (() -> Unit)?,
  onSaveToModeChange: ((SaveToMode) -> Unit)?,
  onOpenDataset: ((String) -> Unit)?,
  onUnlinkDataset: ((String) -> Unit)?,
  onCreateFormForDataset: ((String) -> Unit)?,
  onOpenForm: ((String) -> Unit)?,
  onCreateChoiceDataset: ((kind: DatasetKind, questionKey: String) -> Unit)?,
  templateDetails: (@Composable () -> Unit)?,
) {
  Column(modifier = Modifier.fillMaxSize()) {
    FormEditorToolbar(
      uiState,
      selectionActions,
      undoRedoActions,
      previewActions,
      templateActions,
      createDatasetAction,
      onDelete.takeIf { !uiState.isReadOnly },
    )
    ImportMatchesCard(
      uiState,
      conceptLinkUiState,
      conceptLinkActions,
      Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
    )
    TemplateUpdateReviewCard(
      uiState,
      templateActions,
      Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
    )
    Row(
      modifier = Modifier.fillMaxSize().padding(16.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      FormCanvasBox(
        uiState,
        selectionActions,
        settingsActions,
        questionActions,
        sectionActions,
        Modifier.weight(1f).fillMaxHeight(),
      )
      SidePanelSeparator(
        widthDp = uiState.sidePanelWidthDp,
        onWidthChange = selectionActions::updateSidePanelWidth,
        panelOnRight = true,
        modifier =
          Modifier.width(SidePanelSeparatorWidth)
            .fillMaxHeight()
            .clip(MaterialTheme.shapes.extraSmall),
      )
      QuestionPropertiesPanel(
        uiState,
        conceptLinkUiState,
        selectionActions,
        settingsActions,
        questionActions,
        sectionActions,
        choiceActions,
        saveToActions,
        statusRuleActions,
        conceptLinkActions,
        onSaveToModeChange ?: saveToActions::setSaveToMode,
        onOpenDataset,
        createDatasetAction,
        onUnlinkDataset.takeIf { !uiState.isReadOnly },
        onCreateFormForDataset.takeIf { !uiState.isReadOnly },
        onOpenForm,
        onCreateChoiceDataset.takeIf { !uiState.isReadOnly },
        templateDetails,
        Modifier.width(uiState.sidePanelWidthDp.dp).fillMaxHeight(),
      )
    }
  }

  if (previewUiState.isPreviewOpen) {
    FormPreviewOverlay(
      uiState,
      previewUiState,
      previewActions,
      selectionActions,
      previewController,
      isDarkTheme,
    )
  }
  ConceptSearchDialog(uiState, conceptLinkUiState, conceptLinkActions)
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
            modifier = Modifier.fillMaxSize(),
          )
        FormPreviewTarget.WEB ->
          WebLayoutCanvasPanel(
            uiState = uiState,
            selectionActions = selectionActions,
            settingsActions = settingsActions,
            questionActions = questionActions,
            sectionActions = sectionActions,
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
