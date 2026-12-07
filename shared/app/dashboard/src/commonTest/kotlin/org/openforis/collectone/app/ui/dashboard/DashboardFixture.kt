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
package org.openforis.collectone.app.ui.dashboard

import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.datasource.local.store.seededStore
import org.openforis.collectone.app.data.repository.AuthRepositoryImpl
import org.openforis.collectone.app.data.repository.LocalStoreTransactionRunner
import org.openforis.collectone.app.data.repository.MutationRepositoryImpl
import org.openforis.collectone.app.data.repository.OrganizationRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyEditorRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.app.domain.repository.ConnectivityRepository
import org.openforis.collectone.app.domain.usecase.CreateSurveyUseCase
import org.openforis.collectone.app.domain.usecase.ExportSurveyDataUseCase
import org.openforis.collectone.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.app.domain.usecase.SyncMutationsUseCase
import org.openforis.collectone.app.testing.FakeOutboxSyncRepository

/**
 * The dashboard's three ViewModels over one seeded store, as a session has them. The active survey
 * has no editor draft and there are no organization libraries.
 *
 * Fixtures are built outside [runNow] on purpose: the view models' `Dispatchers.Unconfined` scope
 * only runs nested coroutines after the current one yields, so a fixture built inside an Unconfined
 * block would not see its own state updates until the block ends.
 */
internal class DashboardFixture {
  val store = seededStore()
  val surveyRepository = SurveyRepositoryImpl(store)
  val mutationRepository = MutationRepositoryImpl(store)
  val surveyEditorRepository = SurveyEditorRepositoryImpl(store)
  val transactionRunner = LocalStoreTransactionRunner(store)
  val viewModel = DashboardViewModel(surveyRepository = surveyRepository)
  val surveys =
    DashboardSurveysViewModel(
      surveyRepository = surveyRepository,
      organizationRepository = OrganizationRepositoryImpl(store),
      authRepository = AuthRepositoryImpl(),
      createSurveyUseCase =
        CreateSurveyUseCase(surveyRepository, surveyEditorRepository, transactionRunner),
      resolveLibraryUseCase = ResolveLibraryUseCase(),
    )
  val exports =
    DashboardExportsViewModel(
      surveyRepository = surveyRepository,
      resolveLibraryUseCase = ResolveLibraryUseCase(),
      exportSurveyData = ExportSurveyDataUseCase(),
    )
  val uploads =
    UploadsViewModel(
      surveyRepository = surveyRepository,
      mutationRepository = mutationRepository,
      syncMutationsUseCase =
        SyncMutationsUseCase(
          mutationRepository = mutationRepository,
          connectivityRepository = ConnectivityRepository(),
          outboxSyncRepository =
            FakeOutboxSyncRepository(
              mutationRepository = mutationRepository,
              surveyRepository = surveyRepository,
              transactionRunner = transactionRunner,
            ),
        ),
    )

  val uiState
    get() = viewModel.uiState.value

  val surveysState
    get() = surveys.uiState.value

  val exportsState
    get() = exports.uiState.value

  val uploadsState
    get() = uploads.uiState.value
}
