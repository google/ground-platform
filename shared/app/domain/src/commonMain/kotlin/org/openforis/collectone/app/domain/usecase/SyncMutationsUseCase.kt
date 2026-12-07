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
package org.openforis.collectone.app.domain.usecase

import org.openforis.collectone.app.domain.model.MutationSyncState
import org.openforis.collectone.app.domain.repository.ConnectivityRepository
import org.openforis.collectone.app.domain.repository.ImpactEventRepository
import org.openforis.collectone.app.domain.repository.MutationRepository
import org.openforis.collectone.app.domain.repository.OutboxSyncRepository

/**
 * Domain use case coordinating [MutationRepository], [ConnectivityRepository], and
 * [OutboxSyncRepository] to trigger single-record or survey-wide uploads.
 *
 * Rejected changes are requeued in [outboxSyncRepository] and the sync engine runs immediately;
 * states shown in the `Uploads` view follow the outbox. When the Koin graph is assembled without a
 * sync engine (`outboxSyncRepository == null`), invoking a sync throws [IllegalStateException]
 * rather than simulating an upload.
 */
class SyncMutationsUseCase(
  private val mutationRepository: MutationRepository,
  private val connectivityRepository: ConnectivityRepository,
  /** Impact events recorded offline upload with the outbox. */
  private val impactEventRepository: ImpactEventRepository? = null,
  /** The sync engine's outbox, when connected to the user data service. */
  private val outboxSyncRepository: OutboxSyncRepository? = null,
) {
  /**
   * Requeues a single Outbox mutation ([mutationId]) if rejected and triggers an immediate sync,
   * transitioning its state toward [MutationSyncState.UPLOADED] through [outboxSyncRepository].
   * Returns the notice message if triggered (or offline), or `null` if not found.
   */
  suspend fun syncSingleMutation(mutationId: String): String? {
    val outbox = requireOutbox()
    val target =
      mutationRepository.getMutations().firstOrNull { it.id == mutationId } ?: return null
    if (!connectivityRepository.isOnline()) return OFFLINE_UPLOAD_NOTICE
    val submissionId = target.submissionId.takeUnless { target.operationKind.isEntityOperation }
    outbox.retryRecord(target.surveyId, target.entityId, submissionId)
    outbox.syncNow()
    return "Uploading \"${target.title}\""
  }

  /**
   * Requeues all rejected mutations in the Outbox for [activeSurveyId] and triggers an immediate
   * sync through [outboxSyncRepository]. Returns the notice message if any outbox mutations or
   * pending impact events were found, or `null` when nothing is waiting to upload.
   */
  suspend fun syncAllOutboxMutations(activeSurveyId: String): String? {
    val outbox = requireOutbox()
    val pending =
      mutationRepository.getMutations().count { it.surveyId == activeSurveyId && it.isOutbox }
    val pendingEvents = impactEventRepository?.getEvents()?.count { !it.isUploaded } ?: 0
    if (pending == 0 && pendingEvents == 0) return null
    if (!connectivityRepository.isOnline()) return OFFLINE_UPLOAD_NOTICE
    outbox.retryRejected(activeSurveyId)
    outbox.syncNow()
    val remaining =
      mutationRepository.getMutations().count { it.surveyId == activeSurveyId && it.isOutbox }
    return if (remaining == 0) {
      "Uploaded all pending changes to Collect One Cloud"
    } else {
      "Uploading $remaining pending change(s) to Collect One Cloud"
    }
  }

  private fun requireOutbox(): OutboxSyncRepository =
    checkNotNull(outboxSyncRepository) {
      "SyncMutationsUseCase requires a bound OutboxSyncRepository."
    }

  companion object {
    const val OFFLINE_UPLOAD_NOTICE =
      "Cannot upload while offline. Changes are saved on this device and will upload when connected."
  }
}
