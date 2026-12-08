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
package org.openforis.collectone.web.ui.organization

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.openforis.collectone.app.data.datasource.local.store.seededStore
import org.openforis.collectone.app.data.repository.AuthRepositoryImpl
import org.openforis.collectone.app.data.repository.LibraryRepositoryImpl
import org.openforis.collectone.app.data.repository.OrganizationRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.repository.AuthRepository
import org.openforis.collectone.app.domain.repository.LibraryRepository
import org.openforis.collectone.app.domain.repository.OrganizationRepository
import org.openforis.collectone.app.domain.repository.SurveyRepository
import org.openforis.collectone.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.core.ids.RecordIds
import org.openforis.collectone.web.di.organizationModule
import org.openforis.collectone.web.domain.repository.OpenOrganizationRepository
import org.openforis.collectone.web.domain.usecase.CreateOrganizationUseCase
import org.openforis.collectone.web.domain.usecase.InviteOrganizationMemberUseCase
import org.openforis.collectone.web.domain.usecase.ListOrganizationLibraryUseCase
import org.openforis.collectone.web.domain.usecase.ManageImagerySourcesUseCase
import org.openforis.collectone.web.domain.usecase.ManageLibraryUseCase
import org.openforis.collectone.web.domain.usecase.ManageOrganizationMembersUseCase
import org.openforis.collectone.web.domain.usecase.SearchConceptsUseCase
import org.openforis.collectone.web.domain.usecase.UpdateOrganizationUseCase

/**
 * The organization pages' ViewModels over one seeded store, signed in, resolved through
 * [organizationModule] as a console session wires them: they share the store's repositories and one
 * [OpenOrganizationRepository].
 *
 * See `OnboardingViewModelTest` (shared/app) for why fixtures are built outside `runNow`.
 */
internal class OrganizationTestFixture(newOrganizationId: () -> String = RecordIds::newId) {
  val store = seededStore()
  val scope = CoroutineScope(Dispatchers.Unconfined + Job())
  val organizationRepository = OrganizationRepositoryImpl(store)
  val libraryRepository = LibraryRepositoryImpl(store)
  val authRepository = AuthRepositoryImpl()
  private val koin = koinApplication {
    modules(
      module {
        single<OrganizationRepository> { organizationRepository }
        single<SurveyRepository> { SurveyRepositoryImpl(store) }
        single<LibraryRepository> { libraryRepository }
        single<AuthRepository> { authRepository }
        factory { CreateOrganizationUseCase(get(), newOrganizationId) }
        factory { UpdateOrganizationUseCase(get()) }
        factory { ManageOrganizationMembersUseCase(get()) }
        factory { InviteOrganizationMemberUseCase(get()) }
        factory { ManageImagerySourcesUseCase(get()) }
        factory { ManageLibraryUseCase(get()) }
        factory {
          ListOrganizationLibraryUseCase(ResolveLibraryUseCase(), SearchConceptsUseCase())
        }
      },
      organizationModule,
    )
  }
    .koin
  val openOrganizationRepository: OpenOrganizationRepository = koin.get()
  val viewModel: OrganizationViewModel = koin.get()
  val membersViewModel: OrganizationMembersViewModel = koin.get()
  val imageryViewModel: OrganizationImageryViewModel = koin.get()
  val libraryViewModel: OrganizationLibraryViewModel = koin.get()

  init {
    // The organization pages are only reachable once signed in.
    scope.launch { authRepository.signInWithGoogle() }
  }

  val uiState
    get() = viewModel.uiState.value

  /** The library tabs' state. */
  val library
    get() = libraryViewModel.uiState.value

  val me
    get() = uiState.signedInUserEmail

  fun organization(id: String): Organization = uiState.organization(id)!!

  val kfs
    get() = organization(SampleOrganizationsData.KENYA_FOREST_SERVICE)
}
