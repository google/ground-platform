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
package org.openforis.collectone.v2.web.domain.model

import org.openforis.collectone.v2.app.domain.model.library.FormTemplate
import org.openforis.collectone.v2.app.domain.model.library.LibraryConcept
import org.openforis.collectone.v2.app.domain.model.library.PurposePack
import org.openforis.collectone.v2.app.domain.usecase.ResolvedLibrary

/**
 * One entry of an organization's library catalog, with what the person looking at it may do.
 *
 * @property isGlobal whether the entry comes from the global (`"All users"`) library.
 * @property canEdit whether they may edit or delete it: Managers of its owning organization only.
 * @property canHide whether they may hide it from the organization's pickers or show it again:
 *   Managers of an organization other than `"All users"`, for global templates and Purpose Packs.
 * @property isHidden whether the organization hides this global entry from its pickers.
 */
data class LibraryCatalogEntry<T>(
  val entry: T,
  val isGlobal: Boolean,
  val canEdit: Boolean,
  val canHide: Boolean = false,
  val isHidden: Boolean = false,
)

/**
 * The library entries listed for one organization: its own entries first, then the global ones. On
 * `"All users"` the global library is the one being edited, so only global entries are listed.
 * Hidden global entries stay listed so they can be shown again.
 */
data class OrganizationLibraryCatalog(
  val organizationId: String,
  /** Whether the organization is `"All users"`, whose library is the global library. */
  val isGlobalLibrary: Boolean,
  /** Whether the person looking at the catalog may edit the organization's library. */
  val canEdit: Boolean,
  /** Concepts matching the search text (all of them when it's blank), best matches first. */
  val concepts: List<LibraryCatalogEntry<LibraryConcept>>,
  /** Number of concepts before searching. */
  val totalConceptCount: Int,
  val formTemplates: List<LibraryCatalogEntry<FormTemplate>>,
  val purposePacks: List<LibraryCatalogEntry<PurposePack>>,
  /** The library the organization's templates resolve against, whatever the search text. */
  val resolvedLibrary: ResolvedLibrary,
)
