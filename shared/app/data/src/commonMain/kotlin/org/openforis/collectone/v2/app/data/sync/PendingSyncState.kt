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
package org.openforis.collectone.v2.app.data.sync

/** The syncs a [SyncCoordinator] was asked for and hasn't run yet. */
internal data class PendingSyncState(
  /** A full pull that must run (an explicit request, a sign-in, or a download change). */
  val fullSync: Boolean = false,
  /** A full pull that can be skipped if one finished recently (online, foreground, idle poll). */
  val catchUpSync: Boolean = false,
  /** Surveys whose data a collaborative-view poll should catch up. */
  val focusedSyncs: Set<String> = emptySet(),
  val defSyncs: Map<String, Long?> = emptyMap(),
  val entitySyncs: Set<String> = emptySet(),
) {
  fun withFullSync(): PendingSyncState = copy(fullSync = true)

  fun withCatchUpSync(): PendingSyncState = copy(catchUpSync = true)

  fun withFocusedSync(surveyId: String): PendingSyncState =
    copy(focusedSyncs = focusedSyncs + surveyId)

  fun withScopedSync(
    surveyId: String,
    scope: SurveySyncScope,
    minRecordVersion: Long?,
  ): PendingSyncState =
    when (scope) {
      SurveySyncScope.DEFINITION -> {
        val existing = defSyncs[surveyId]
        val merged =
          if (existing != null && minRecordVersion != null) maxOf(existing, minRecordVersion)
          else minRecordVersion ?: existing
        copy(defSyncs = defSyncs + (surveyId to merged))
      }
      SurveySyncScope.ENTITIES -> copy(entitySyncs = entitySyncs + surveyId)
    }
}
