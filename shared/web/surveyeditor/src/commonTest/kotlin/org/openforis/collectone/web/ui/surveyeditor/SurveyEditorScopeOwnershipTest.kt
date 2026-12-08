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

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.isActive
import org.openforis.collectone.app.data.datasource.local.store.InMemoryLocalStore
import org.openforis.collectone.app.data.repository.AuthRepositoryImpl
import org.openforis.collectone.app.data.repository.OrganizationRepositoryImpl
import org.openforis.collectone.app.data.repository.PlaceRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyEditorRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.web.data.repository.InMemorySurveyDraftEditingRepository
import org.openforis.collectone.web.domain.usecase.DraftSamplePlotGenerator
import org.openforis.collectone.web.domain.usecase.GenerateSamplePlotsUseCase

class SurveyEditorScopeOwnershipTest {
  @Test
  fun surveyEditorViewModels_disposeCancelsSharedScopeAndOpenFormEditors() {
    val store = InMemoryLocalStore()
    val surveyRepository = SurveyRepositoryImpl(store)
    val surveyEditorRepository = SurveyEditorRepositoryImpl(store)
    val draftEditing =
      InMemorySurveyDraftEditingRepository(surveyRepository, surveyEditorRepository)
    val sharedScope = viewModelScopeOn(ViewModelDispatcher)
    val viewModels =
      SurveyEditorViewModels.create(
        surveyRepository = surveyRepository,
        surveyEditorRepository = surveyEditorRepository,
        organizationRepository = OrganizationRepositoryImpl(store),
        authRepository = AuthRepositoryImpl(),
        placeRepository = PlaceRepositoryImpl(store),
        draftEditing = draftEditing,
        coroutineScope = sharedScope,
      )
    viewModels.addForm()
    val formKey = viewModels.uiState.value.forms.first().key
    val formEditor = viewModels.formEditor(formKey)

    assertTrue(sharedScope.isActive)
    assertTrue(formEditor.coroutineScope.isActive)

    viewModels.dispose()

    assertFalse(sharedScope.isActive)
    assertFalse(formEditor.coroutineScope.isActive)
    draftEditing.close()
  }

  @Test
  fun surveyAreaEditorViewModel_closeCancelsOwnedScope() {
    val scope = viewModelScopeOn(ViewModelDispatcher)
    val viewModel = SurveyAreaEditorViewModel(initial = null, coroutineScope = scope)

    assertTrue(scope.isActive)
    viewModel.close()
    assertFalse(scope.isActive)
  }

  @Test
  fun draftSamplePlotGenerator_closeCancelsOwnedScope() {
    val store = InMemoryLocalStore()
    val surveyRepository = SurveyRepositoryImpl(store)
    val surveyEditorRepository = SurveyEditorRepositoryImpl(store)
    val draftEditing =
      InMemorySurveyDraftEditingRepository(surveyRepository, surveyEditorRepository)
    val scope = viewModelScopeOn(ViewModelDispatcher)
    val generator =
      DraftSamplePlotGenerator(
        draftEditing = draftEditing,
        generateSamplePlots = GenerateSamplePlotsUseCase(),
        organizationRepository = OrganizationRepositoryImpl(store),
        scope = scope,
      )

    assertTrue(scope.isActive)
    generator.close()
    assertFalse(scope.isActive)
    draftEditing.close()
  }
}
