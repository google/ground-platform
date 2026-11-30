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
package org.openforis.collectone.v2.web.ui.organization

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.data.datasource.local.store.seededStore
import org.openforis.collectone.v2.app.data.repository.AuthRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.LibraryRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.OrganizationRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.v2.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.v2.core.ids.RecordIds
import org.openforis.collectone.v2.web.data.repository.InMemoryOpenOrganizationRepository
import org.openforis.collectone.v2.web.domain.usecase.CreateOrganizationUseCase
import org.openforis.collectone.v2.web.domain.usecase.InviteOrganizationMemberUseCase
import org.openforis.collectone.v2.web.domain.usecase.ListOrganizationLibraryUseCase
import org.openforis.collectone.v2.web.domain.usecase.ManageImagerySourcesUseCase
import org.openforis.collectone.v2.web.domain.usecase.ManageLibraryUseCase
import org.openforis.collectone.v2.web.domain.usecase.ManageOrganizationMembersUseCase
import org.openforis.collectone.v2.web.domain.usecase.SearchConceptsUseCase
import org.openforis.collectone.v2.web.domain.usecase.UpdateOrganizationUseCase

/**
 * The organization pages' ViewModels over one seeded store, signed in, as a console session wires
 * them: they share the store's repositories and one [InMemoryOpenOrganizationRepository].
 *
 * See `OnboardingViewModelTest` (shared/app) for why fixtures are built outside `runNow`.
 */
internal class OrganizationTestFixture(newOrganizationId: () -> String = RecordIds::newId) {
  val store = seededStore()
  val scope = CoroutineScope(Dispatchers.Unconfined + Job())
  val organizationRepository = OrganizationRepositoryImpl(store)
  val libraryRepository = LibraryRepositoryImpl(store)
  val authRepository = AuthRepositoryImpl()
  val openOrganizationRepository = InMemoryOpenOrganizationRepository()
  val viewModel =
    OrganizationViewModel(
      organizationRepository = organizationRepository,
      surveyRepository = SurveyRepositoryImpl(store),
      authRepository = authRepository,
      openOrganizationRepository = openOrganizationRepository,
      createOrganizationUseCase =
        CreateOrganizationUseCase(organizationRepository, newOrganizationId),
      updateOrganizationUseCase = UpdateOrganizationUseCase(organizationRepository),
    )
  val membersViewModel =
    OrganizationMembersViewModel(
      organizationRepository = organizationRepository,
      authRepository = authRepository,
      openOrganizationRepository = openOrganizationRepository,
      manageMembersUseCase = ManageOrganizationMembersUseCase(organizationRepository),
      inviteMemberUseCase = InviteOrganizationMemberUseCase(organizationRepository),
    )
  val imageryViewModel =
    OrganizationImageryViewModel(
      organizationRepository = organizationRepository,
      manageImagerySourcesUseCase = ManageImagerySourcesUseCase(organizationRepository),
    )
  val libraryViewModel =
    OrganizationLibraryViewModel(
      organizationRepository = organizationRepository,
      authRepository = authRepository,
      libraryRepository = libraryRepository,
      openOrganizationRepository = openOrganizationRepository,
      manageLibraryUseCase = ManageLibraryUseCase(libraryRepository),
      listLibraryUseCase =
        ListOrganizationLibraryUseCase(ResolveLibraryUseCase(), SearchConceptsUseCase()),
    )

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
