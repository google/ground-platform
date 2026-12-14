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

import androidx.lifecycle.ViewModel
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.openforis.collectone.app.domain.model.deviceFormEnvironment
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.ui.FormRunnerViewModel
import org.openforis.collectone.web.domain.repository.SurveyDraftEditingRepository
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_preview_load_error

/** State of the Form editor's live XForms preview overlay. */
data class FormPreviewUiState(
  /**
   * Whether the preview overlay is open. Its runner is [FormPreviewViewModel.previewController].
   */
  val isPreviewOpen: Boolean = false,
  /** Why the generated XForms can't be previewed, or `null`. */
  val previewError: FormEditorMessage? = null,
  /** Whether the preview reached a validated submission. */
  val previewSubmitted: Boolean = false,
)

/**
 * ViewModel for the Form editor's **Preview**: runs the Form being edited in a
 * [FormRunnerViewModel].
 */
class FormPreviewViewModel(
  private val formKey: String,
  private val draftEditing: SurveyDraftEditingRepository,
  private val clock: Clock = Clock.System,
  private val coroutineScope: CoroutineScope = viewModelScopeOn(ViewModelDispatcher),
) : ViewModel(coroutineScope), PreviewActions {

  private val mutableUiState = MutableStateFlow(FormPreviewUiState())

  val uiState: StateFlow<FormPreviewUiState> = mutableUiState.asStateFlow()

  private val _previewController = MutableStateFlow<FormRunnerViewModel?>(null)

  /**
   * Runner of the open preview, or `null` while it's closed or the Form can't be compiled. Kept
   * apart from [uiState] because it's mutable: it holds the answers entered in the preview.
   */
  val previewController: StateFlow<FormRunnerViewModel?> = _previewController.asStateFlow()

  override fun startPreview() {
    val form = draftEditing.form(formKey)
    val datasets = draftEditing.datasetsForForm(formKey)
    val controller = runCatching {
      FormRunnerViewModel(
        formDef = FormEditorUiState(form = form, datasets = datasets).previewForm.proto,
        environment = deviceFormEnvironment(clock),
      )
    }
    _previewController.value = controller.getOrNull()
    mutableUiState.update {
      it.copy(
        isPreviewOpen = true,
        previewSubmitted = false,
        previewError =
          controller.exceptionOrNull()?.let { e ->
            FormEditorMessage.Resource(
              Res.string.formeditor_preview_load_error,
              listOf(e.message ?: e.toString()),
            )
          },
      )
    }
  }

  override fun restartPreview() = startPreview()

  override fun markPreviewSubmitted() {
    mutableUiState.update { it.copy(previewSubmitted = true) }
  }

  override fun closePreview() {
    _previewController.value = null
    mutableUiState.update { FormPreviewUiState() }
  }

  /** Cancels this ViewModel's coroutine scope when used outside a ViewModelStore. */
  fun close() = coroutineScope.cancel()
}
