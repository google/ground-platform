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
package org.openforis.collectone.v2.web.domain.usecase

import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.library.LibraryIds
import org.openforis.collectone.v2.app.domain.model.library.OrganizationLibrary
import org.openforis.collectone.v2.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.v2.web.domain.model.LibraryCatalogEntry
import org.openforis.collectone.v2.web.domain.model.OrganizationLibraryCatalog

/**
 * Lists an organization's library for its **Dictionary**, **Templates**, and **Purposes** tabs, and
 * decides what may be done with each entry. Pure; see [invoke] for the rules.
 */
class ListOrganizationLibraryUseCase(
  private val resolveLibraryUseCase: ResolveLibraryUseCase,
  private val searchConceptsUseCase: SearchConceptsUseCase,
) {
  /**
   * The catalog of [organization], from every stored library in [libraries] (keyed by organization
   * ID; a missing one counts as empty), for someone who may edit the organization's library if
   * [canEdit].
   * - **Order**: the organization's own entries first, then the global ones. Concepts are the ones
   *   matching [conceptQuery] (deprecated ones included), best matches first, with the
   *   organization's own boosted.
   * - **`"All users"`**: its library is the global library, so only global entries are listed and
   *   they're the editable ones. Nothing can be hidden there.
   * - **Editing**: an entry is editable if [canEdit] and it belongs to the library being edited, so
   *   elsewhere global entries are read-only.
   * - **Hiding**: if [canEdit], global templates and Purpose Packs can be hidden from another
   *   organization's pickers; concepts can't. Hidden entries stay listed, marked as hidden.
   */
  operator fun invoke(
    organization: Organization,
    libraries: Map<String, OrganizationLibrary>,
    canEdit: Boolean,
    conceptQuery: String,
  ): OrganizationLibraryCatalog {
    val isGlobalLibrary = LibraryIds.isGlobalLibrary(organization.id)
    val global =
      libraries[Organization.ALL_USERS_ID] ?: OrganizationLibrary(Organization.ALL_USERS_ID)
    val own = libraries[organization.id] ?: OrganizationLibrary(organization.id)
    val hidden = if (isGlobalLibrary) emptySet() else own.settings.hiddenGlobalEntryIds
    fun <T> entry(entry: T, isGlobal: Boolean, hideable: Boolean, id: String) =
      LibraryCatalogEntry(
        entry = entry,
        isGlobal = isGlobal,
        canEdit = canEdit && isGlobal == isGlobalLibrary,
        canHide = canEdit && hideable && isGlobal && !isGlobalLibrary,
        isHidden = isGlobal && id in hidden,
      )
    // Concepts: the resolved library (organization concepts, then global ones).
    val resolved =
      resolveLibraryUseCase(global = global, organization = own.takeUnless { isGlobalLibrary })
    val matches =
      searchConceptsUseCase(
        resolved.concepts,
        conceptQuery,
        SearchConceptsUseCase.SearchOptions(
          limit = Int.MAX_VALUE,
          includeDeprecated = true,
          organizationId = organization.id.takeUnless { isGlobalLibrary },
        ),
      )
    val ownTemplates = if (isGlobalLibrary) emptyList() else own.formTemplates
    val ownPacks = if (isGlobalLibrary) emptyList() else own.purposePacks
    return OrganizationLibraryCatalog(
      organizationId = organization.id,
      isGlobalLibrary = isGlobalLibrary,
      canEdit = canEdit,
      concepts =
        matches.map { entry(it.concept, it.concept.isGlobal, hideable = false, it.concept.id) },
      totalConceptCount = resolved.concepts.size,
      formTemplates =
        ownTemplates.map { entry(it, isGlobal = false, hideable = false, it.id) } +
          global.formTemplates.map { entry(it, isGlobal = true, hideable = true, it.id) },
      purposePacks =
        ownPacks.map { entry(it, isGlobal = false, hideable = false, it.id) } +
          global.purposePacks.map { entry(it, isGlobal = true, hideable = true, it.id) },
      resolvedLibrary = resolved,
    )
  }
}
