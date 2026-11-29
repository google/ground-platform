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

import kotlin.time.Instant
import kotlinx.coroutines.flow.StateFlow
import org.openforis.collectone.v2.app.domain.model.SaveStatus
import org.openforis.collectone.v2.app.domain.model.UserDataSyncState

/**
 * How far the data on the device is in line with the user data service: the initial sync when the
 * client starts or the signed-in user changes, and the uploads and downloads that follow.
 */
interface UserDataSyncRepository {
  /** Progress of the initial sync. */
  val state: StateFlow<UserDataSyncState>

  /** True once the initial sync has run (or there is no service to sync with). */
  val hasCompletedInitialSync: StateFlow<Boolean>

  /**
   * True once the data stored on the device is in place, before any download from the service, so
   * hosts can choose where to start while offline.
   */
  val hasLoadedLocalData: StateFlow<Boolean>

  /** Whether the user's changes are saved, being sent, or waiting to be sent. */
  val saveStatus: StateFlow<SaveStatus>

  /** When the device last synced with the service, or `null` if it hasn't yet. */
  val lastSyncedAt: StateFlow<Instant?>

  /** Retries a failed initial sync right away. */
  fun retry()

  /**
   * Tells the sync whether a view others edit at the same time is on screen (it polls more often).
   */
  fun setCollaborativeView(isCollaborative: Boolean)

  /** Tells the sync whether the list of surveys is on screen (it polls more often). */
  fun setSurveyListOpen(isOpen: Boolean)
}
