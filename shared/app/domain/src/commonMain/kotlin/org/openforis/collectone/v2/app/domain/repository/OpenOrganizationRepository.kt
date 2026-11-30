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
package org.openforis.collectone.v2.app.domain.repository

import kotlinx.coroutines.flow.StateFlow

/**
 * Which organization the web console's organization page shows. The organization pages set it as
 * the user moves between the directory and an organization; whatever lists that organization's
 * content (its library) follows it.
 *
 * Each client session has its own; it isn't stored.
 */
interface OpenOrganizationRepository {
  /** ID of the organization the organization page shows, or `null` when it shows none. */
  val openOrganizationId: StateFlow<String?>

  /** Records that the organization page shows [organizationId] (`null` for none). */
  fun setOpenOrganization(organizationId: String?)
}
