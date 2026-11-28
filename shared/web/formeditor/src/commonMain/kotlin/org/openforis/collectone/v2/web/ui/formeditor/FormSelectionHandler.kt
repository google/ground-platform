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

import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.app.domain.model.editor.FormPreviewTarget

/** What the Form editor shows: the selection, preview target, language, and panels. */
internal class FormSelectionHandler(
  private val session: FormEditorSession,
  private val preview: FormPreviewHandler,
) : FormSelectionActions {
  override fun select(key: String?) {
    session.state.update {
      it.copy(
        selectedKey = key?.takeIf { k -> session.form.indexOf(k) >= 0 },
        selectedSectionId = null,
      )
    }
  }

  override fun selectForm() {
    session.state.update { it.copy(selectedKey = null, selectedSectionId = null) }
  }

  override fun selectSection(sectionId: String?) = session.selectSection(sectionId)

  override fun selectFormSettings() = selectForm()

  override fun selectPreviewTarget(target: FormPreviewTarget) {
    session.state.update { it.copy(previewTarget = target) }
  }

  override fun selectLanguage(language: String) {
    val trimmed = language.trim()
    session.state.update { it.copy(selectedLanguage = trimmed.ifEmpty { null }) }
    val active = session.uiState.activeLanguage
    if (active.isNotBlank()) {
      preview.setLanguage(active)
    }
  }

  override fun setXmlViewerOpen(open: Boolean) {
    session.state.update { it.copy(isXmlViewerOpen = open) }
  }

  override fun setAdvancedExpanded(expanded: Boolean) {
    session.state.update { it.copy(isAdvancedExpanded = expanded) }
  }

  override fun updateSidePanelWidth(widthDp: Float) {
    if (!widthDp.isFinite()) return
    session.state.update {
      it.copy(
        sidePanelWidthDp =
          widthDp.coerceIn(
            FormEditorUiState.MIN_SIDE_PANEL_WIDTH_DP,
            FormEditorUiState.MAX_SIDE_PANEL_WIDTH_DP,
          )
      )
    }
  }
}
