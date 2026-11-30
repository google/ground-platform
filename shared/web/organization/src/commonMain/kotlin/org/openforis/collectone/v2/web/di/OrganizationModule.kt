/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.v2.web.di

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.openforis.collectone.v2.web.data.repository.InMemoryOpenOrganizationRepository
import org.openforis.collectone.v2.web.domain.repository.OpenOrganizationRepository
import org.openforis.collectone.v2.web.ui.organization.OrganizationImageryViewModel
import org.openforis.collectone.v2.web.ui.organization.OrganizationLibraryViewModel
import org.openforis.collectone.v2.web.ui.organization.OrganizationMembersViewModel
import org.openforis.collectone.v2.web.ui.organization.OrganizationViewModel

/**
 * The organization pages' ViewModels, and which organization the organization page shows: one for
 * the graph's lifetime (the web session), so the page and its library tabs see the same one.
 *
 * A new module each time it's read: a Koin module keeps the instances of its `single` definitions,
 * so one module loaded into several graphs would make them share the open organization.
 */
val organizationModule: Module
  get() = module {
    single<OpenOrganizationRepository> { InMemoryOpenOrganizationRepository() }
    viewModel {
      OrganizationViewModel(
        organizationRepository = get(),
        surveyRepository = get(),
        authRepository = get(),
        openOrganizationRepository = get(),
        createOrganizationUseCase = get(),
        updateOrganizationUseCase = get(),
      )
    }
    viewModel {
      OrganizationMembersViewModel(
        organizationRepository = get(),
        authRepository = get(),
        openOrganizationRepository = get(),
        manageMembersUseCase = get(),
        inviteMemberUseCase = get(),
      )
    }
    viewModel {
      OrganizationImageryViewModel(
        organizationRepository = get(),
        manageImagerySourcesUseCase = get(),
      )
    }
    viewModel {
      OrganizationLibraryViewModel(
        organizationRepository = get(),
        authRepository = get(),
        libraryRepository = get(),
        openOrganizationRepository = get(),
        manageLibraryUseCase = get(),
        listLibraryUseCase = get(),
      )
    }
  }
