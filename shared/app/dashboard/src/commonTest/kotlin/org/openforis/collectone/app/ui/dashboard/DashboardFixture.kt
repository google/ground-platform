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

import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.datasource.local.store.seededStore
import org.openforis.collectone.app.data.repository.AuthRepositoryImpl
import org.openforis.collectone.app.data.repository.ImpactEventRepositoryImpl
import org.openforis.collectone.app.data.repository.LibraryRepositoryImpl
import org.openforis.collectone.app.data.repository.LocalStoreTransactionRunner
import org.openforis.collectone.app.data.repository.MutationRepositoryImpl
import org.openforis.collectone.app.data.repository.OrganizationRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyEditorRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.app.di.dashboardModule
import org.openforis.collectone.app.domain.repository.AuthRepository
import org.openforis.collectone.app.domain.repository.ConnectivityRepository
import org.openforis.collectone.app.domain.repository.ImpactEventRepository
import org.openforis.collectone.app.domain.repository.LibraryRepository
import org.openforis.collectone.app.domain.repository.MutationRepository
import org.openforis.collectone.app.domain.repository.OrganizationRepository
import org.openforis.collectone.app.domain.repository.SurveyEditorRepository
import org.openforis.collectone.app.domain.repository.SurveyRepository
import org.openforis.collectone.app.domain.usecase.CreateSurveyUseCase
import org.openforis.collectone.app.domain.usecase.ExportSurveyDataUseCase
import org.openforis.collectone.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.app.domain.usecase.SyncMutationsUseCase
import org.openforis.collectone.app.testing.FakeOutboxSyncRepository

/**
 * The dashboard's ViewModels over one seeded store, resolved through [dashboardModule] as a session
 * wires them.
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
  private val koin = koinApplication {
    modules(
      module {
        single<SurveyRepository> { surveyRepository }
        single<MutationRepository> { mutationRepository }
        single<SurveyEditorRepository> { surveyEditorRepository }
        single<OrganizationRepository> { OrganizationRepositoryImpl(store) }
        single<AuthRepository> { AuthRepositoryImpl() }
        single<LibraryRepository> { LibraryRepositoryImpl(store) }
        single<ImpactEventRepository> { ImpactEventRepositoryImpl(store) }
        factory {
          CreateSurveyUseCase(surveyRepository, surveyEditorRepository, transactionRunner)
        }
        factory { ResolveLibraryUseCase() }
        factory { ExportSurveyDataUseCase() }
        factory {
          SyncMutationsUseCase(
            mutationRepository = mutationRepository,
            connectivityRepository = ConnectivityRepository(),
            outboxSyncRepository =
              FakeOutboxSyncRepository(
                mutationRepository = mutationRepository,
                surveyRepository = surveyRepository,
                transactionRunner = transactionRunner,
              ),
          )
        }
      },
      dashboardModule,
    )
  }
    .koin
  val viewModel: DashboardViewModel = koin.get()
  val surveys: DashboardSurveysViewModel = koin.get()
  val exports: DashboardExportsViewModel = koin.get()
  val uploads: UploadsViewModel = koin.get()

  val uiState
    get() = viewModel.uiState.value

  val surveysState
    get() = surveys.uiState.value

  val exportsState
    get() = exports.uiState.value

  val uploadsState
    get() = uploads.uiState.value
}
