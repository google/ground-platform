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
import org.openforis.collectone.v2.app.domain.model.NavigationTargetKind
import org.openforis.collectone.v2.app.domain.model.SurveyPlaceItem

/** Active straight-line wayfinding target for the session. */
data class NavigationTargetState(
  val kind: NavigationTargetKind,
  val targetId: String,
  /** Snapshot of the place being navigated to, so it resolves after search results change. */
  val place: SurveyPlaceItem? = null,
)

/** Session-scoped repository holding the active [NavigationTargetState], or `null` when idle. */
interface NavigationRepository {
  val target: StateFlow<NavigationTargetState?>

  fun setTarget(target: NavigationTargetState?)

  fun clear() = setTarget(null)
}
