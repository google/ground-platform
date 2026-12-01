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
package org.openforis.collectone.v2.app.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.openforis.collectone.v2.app.data.datasource.local.store.LocalStore
import org.openforis.collectone.v2.app.domain.model.library.OrganizationLibrary
import org.openforis.collectone.v2.app.domain.repository.LibraryRepository

/** [LibraryRepository] backed by the [LocalStore], one library per organization. */
class LibraryRepositoryImpl(private val store: LocalStore) : LibraryRepository {
  override fun observeLibraries(): Flow<Map<String, OrganizationLibrary>> = store.observeLibraries()

  override fun observeLibrary(organizationId: String): Flow<OrganizationLibrary> =
    store
      .observeLibraries()
      .map { it[organizationId] ?: OrganizationLibrary(organizationId) }
      .distinctUntilChanged()

  override suspend fun getLibrary(organizationId: String): OrganizationLibrary = store.transaction {
    library(organizationId) ?: OrganizationLibrary(organizationId)
  }

  override suspend fun updateLibrary(
    organizationId: String,
    transform: (OrganizationLibrary) -> OrganizationLibrary,
  ): OrganizationLibrary? = store.transaction {
    if (organization(organizationId) == null) return@transaction null
    val existing = library(organizationId) ?: OrganizationLibrary(organizationId)
    // Edited templates get the next version, so Forms copied from them can tell.
    val updated =
      transform(existing).copy(organizationId = organizationId).withTemplateVersionsFrom(existing)
    if (updated.integrityError() != null) return@transaction null
    putLibrary(updated)
    updated
  }
}
