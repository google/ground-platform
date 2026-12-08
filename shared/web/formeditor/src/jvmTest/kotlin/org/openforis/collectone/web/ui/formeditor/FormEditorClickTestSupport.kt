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

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import org.openforis.collectone.app.data.seed.FormEditorSamples
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.web.ui.surveyeditor.formEditorViewModel
import org.openforis.collectone.web.ui.surveyeditor.ui

@OptIn(ExperimentalTestApi::class)
internal fun withEditor(
  form: EditorForm = FormEditorSamples.shadeTreeVisit(),
  datasets: List<EditorDataset> = emptyList(),
  block: androidx.compose.ui.test.ComposeUiTest.(FormEditorViewModels) -> Unit,
) =
  runDesktopComposeUiTest(width = 1600, height = 1000) {
    val state = formEditorViewModel(form, datasets = datasets)
    setContent {
      MaterialTheme {
        val uiState by state.editor.uiState.collectAsState()
        FormEditorPage(
          viewModels = state,
          isDarkTheme = false,
        )
      }
    }
    block(state)
  }

@Composable
internal fun FormEditorPageWithDatasets(
  state: FormEditorViewModels,
  datasetsFlow: kotlinx.coroutines.flow.StateFlow<List<EditorDataset>>,
  hostCallbacks: FormEditorHostCallbacks,
) {
  val uiState by state.editor.uiState.collectAsState()
  val previewUiState by state.preview.uiState.collectAsState()
  val conceptLinkUiState by state.conceptLinks.uiState.collectAsState()
  val previewController by state.preview.previewController.collectAsState()
  val datasets by datasetsFlow.collectAsState()
  FormEditorPage(
    state =
      FormEditorPageState(
        editor = uiState.copy(datasets = datasets),
        preview = previewUiState,
        conceptLinks = conceptLinkUiState,
      ),
    previewController = previewController,
    shellActions =
      FormEditorShellActions(
        selection = state.editor,
        settings = state.editor,
        undoRedo = state.editor,
        template = state.editor,
      ),
    schemaActions =
      FormEditorSchemaActions(
        question = state.questions,
        section = state.questions,
        choice = state.choices,
        saveTo = state.saveTo,
        statusRule = state.saveTo,
      ),
    toolActions = FormEditorToolActions(preview = state.preview, conceptLink = state.conceptLinks),
    isDarkTheme = false,
    hostCallbacks = hostCallbacks,
  )
}
