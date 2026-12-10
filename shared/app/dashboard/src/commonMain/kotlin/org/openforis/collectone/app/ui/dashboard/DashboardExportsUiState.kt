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

import org.openforis.collectone.app.domain.usecase.DatasetExportOptions

/** How the datasets of the active survey can be exported, observed as an immutable snapshot. */
data class DashboardExportsUiState(
  /** Export choices for each dataset of the active survey, by dataset ID. */
  val exportOptions: Map<String, DatasetExportOptions> = emptyMap(),
  /** Whether the active survey has at least one map layer with an Open in Google Earth form. */
  val hasGoogleEarthForms: Boolean = false,
  /**
   * Whether "Open in Google Earth" is offered: the survey [hasGoogleEarthForms] and is shared with
   * anyone who has the link or with the public, as Google Earth fetches it without credentials.
   */
  val canOpenInGoogleEarth: Boolean = false,
)
