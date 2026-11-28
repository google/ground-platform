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

import kotlin.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.app.domain.model.deviceFormEnvironment
import org.openforis.collectone.v2.core.forms.ui.FormWizardController
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_preview_load_error

/**
 * The Form editor's **Preview**: runs the Form being edited in a [FormWizardController].
 *
 * The controller is UI infrastructure from `core.forms` (it runs the generated XForms and holds the
 * preview's answers); it's owned here rather than by the view so the preview overlay stays passive.
 */
internal class FormPreviewHandler(
  private val session: FormEditorSession,
  /** The clock the preview runs on, so `today()` and date defaults show the real date. */
  private val clock: Clock,
) : PreviewActions {
  private val _previewController = MutableStateFlow<FormWizardController?>(null)

  /**
   * Runner of the open preview, or `null` while it's closed or the Form can't be compiled. Kept
   * apart from the UI state because it's mutable: it holds the answers entered in the preview.
   */
  val previewController: StateFlow<FormWizardController?> = _previewController.asStateFlow()

  /** Shows the open preview, if any, in [language]. */
  fun setLanguage(language: String) {
    _previewController.value?.setLanguage(language)
  }

  override fun startPreview() {
    val state = session.uiState
    val controller = runCatching {
      FormWizardController(
          formDef = state.previewForm.proto,
          environment = deviceFormEnvironment(clock),
        )
        .also {
          if (state.activeLanguage.isNotBlank()) it.setLanguage(state.activeLanguage)
        }
    }
    _previewController.value = controller.getOrNull()
    session.state.update {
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
    session.state.update { it.copy(previewSubmitted = true) }
  }

  override fun closePreview() {
    _previewController.value = null
    session.state.update {
      it.copy(isPreviewOpen = false, previewError = null, previewSubmitted = false)
    }
  }
}
