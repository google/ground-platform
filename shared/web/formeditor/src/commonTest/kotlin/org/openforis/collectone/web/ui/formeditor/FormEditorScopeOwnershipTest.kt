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

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.isActive
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn

class FormEditorScopeOwnershipTest {
  @Test
  fun formEditorViewModels_closeCancelsSharedScope() {
    val scope = viewModelScopeOn(ViewModelDispatcher)
    val viewModels = FormEditorViewModels.standalone(coroutineScope = scope)

    assertTrue(scope.isActive)
    viewModels.close()
    assertFalse(scope.isActive)
  }

  @Test
  fun formEditorViewModel_closeCancelsOwnedScope() {
    val scope = viewModelScopeOn(ViewModelDispatcher)
    val draftEditing =
      StandaloneSurveyDraftEditingRepository(
        EditorForm(formId = "f1", title = "Test", questions = emptyList())
      )
    val viewModel = FormEditorViewModel(draftEditing = draftEditing, coroutineScope = scope)

    assertTrue(scope.isActive)
    viewModel.close()
    assertFalse(scope.isActive)
  }
}
