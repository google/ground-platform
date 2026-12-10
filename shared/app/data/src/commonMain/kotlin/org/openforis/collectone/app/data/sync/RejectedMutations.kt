/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.app.data.sync

import org.openforis.collectone.app.data.datasource.local.store.LocalStoreTransaction
import org.openforis.collectone.app.data.datasource.local.store.MutationPayload
import org.openforis.collectone.app.data.datasource.local.store.MutationTarget
import org.openforis.collectone.app.data.datasource.local.store.OutboxState
import org.openforis.collectone.app.data.datasource.local.store.PendingMutation
import org.openforis.collectone.app.domain.error.DomainError
import org.openforis.collectone.app.domain.model.AppBuildConfig

/*
 * Putting rejected mutations back in the queue (`docs/technical/sync-engine.md`, "Rejected
 * Mutations"): when the user asks for it, and once per app build for mutations an earlier build's
 * request was refused for.
 */

/** Identifies the running app build: its version and build number. */
internal val RUNNING_APP_BUILD: String =
  "${AppBuildConfig.APP_VERSION}+${AppBuildConfig.APP_BUILD_NUMBER}"

/**
 * Puts the rejected mutations that [matches] accepts back in the queue with a clean slate (no
 * attempts, error, or backoff), marked [PendingMutation.requeued], and rebases their records so the
 * local copy shows those edits again. Rebasing may drop requeued mutations that no longer change
 * anything. Returns the mutations that were requeued.
 */
internal fun LocalStoreTransaction.requeueRejected(
  matches: (PendingMutation) -> Boolean
): List<PendingMutation> {
  val requeued = outbox().filter { it.state == OutboxState.REJECTED && matches(it) }
  if (requeued.isEmpty()) return emptyList()
  val ids = requeued.map { it.mutationId }.toSet()
  putOutbox(
    outbox().map {
      if (it.mutationId in ids) {
        it.copy(
          state = OutboxState.QUEUED,
          lastError = null,
          notBefore = null,
          attempts = 0,
          requeued = true,
        )
      } else {
        it
      }
    }
  )
  rebaseRecords(requeued)
  return requeued
}

/**
 * Requeues, once for [appBuild], the rejected mutations a different app build may now get accepted.
 * A mutation qualifies when all of these hold:
 * - It was rejected by another build ([PendingMutation.rejectedByBuild]), so each build retries it
 *   at most once: refused again, it's stamped with [appBuild].
 * - It changes survey data, and the server refused the request as invalid
 *   ([DomainError.Validation]). That's the failure a client fix cures; missing permission, a
 *   deleted or closed record, or an exhausted quota are the same for every build.
 * - The server copy of its record hasn't changed since the edit was made, so resending it can't
 *   overwrite a newer accepted edit.
 * - Every other rejected mutation of the same record qualifies too, so a record's edits go back
 *   together and in order.
 */
internal fun LocalStoreTransaction.requeueRejectedByOtherBuilds(
  appBuild: String
): List<PendingMutation> {
  val rejected = outbox().filter { it.state == OutboxState.REJECTED }
  if (rejected.isEmpty()) return emptyList()
  val retryableRecords =
    rejected
      .groupBy { it.target to it.recordKey }
      .filterValues { ofRecord -> ofRecord.all { isRetryableByBuild(it, appBuild) } }
      .keys
  if (retryableRecords.isEmpty()) return emptyList()
  return requeueRejected { (it.target to it.recordKey) in retryableRecords }
}

private fun LocalStoreTransaction.isRetryableByBuild(m: PendingMutation, appBuild: String) =
  m.rejectedByBuild != appBuild &&
    m.lastError == DomainError.Validation &&
    !serverCopyChangedSince(m)

/**
 * True unless [m] is a data mutation whose record the server still holds as it was when the edit
 * was made (or doesn't hold at all, for a record created on this device).
 */
private fun LocalStoreTransaction.serverCopyChangedSince(m: PendingMutation): Boolean {
  val surveyId = (m.target as? MutationTarget.Data)?.surveyId ?: return true
  val data = (m.payload as? MutationPayload.Data)?.mutation ?: return true
  val entity = data.entity_mutation?.entity_id?.let { entityBase(surveyId, it) }
  val submission = data.submission_mutation?.submission_id?.let { submissionBase(surveyId, it) }
  val entityChanged = entity != null && (entity.is_deleted || entity.revision > m.baseRevision)
  val submissionChanged =
    submission != null && (submission.is_deleted || submission.revision > m.baseRevision)
  return entityChanged || submissionChanged
}
