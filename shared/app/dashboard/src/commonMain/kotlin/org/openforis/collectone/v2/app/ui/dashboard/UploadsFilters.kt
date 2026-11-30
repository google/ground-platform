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
package org.openforis.collectone.v2.app.ui.dashboard

import org.openforis.collectone.v2.app.domain.model.UploadStatusFilter

/**
 * The filters of the `Uploads` screen, which aren't stored anywhere: they last as long as the
 * [UploadsViewModel] and are lost with it (the workbench's Reset returns them to these defaults).
 */
internal data class UploadsFilters(
  /** Active status filter chip, or `null` when all uploads are shown. */
  val selectedUploadStatusFilter: UploadStatusFilter? = null,
  /** Entity the screen is filtered to (opened from a map feature's details), or `null`. */
  val uploadsEntityFilterId: String? = null,
) {
  /** Selecting the active status filter again clears it, as tapping a selected chip does. */
  fun withUploadStatusFilterToggled(filter: UploadStatusFilter) =
    copy(selectedUploadStatusFilter = if (selectedUploadStatusFilter == filter) null else filter)
}
