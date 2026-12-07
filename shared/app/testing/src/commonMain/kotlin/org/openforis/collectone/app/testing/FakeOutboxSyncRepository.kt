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
package org.openforis.collectone.app.testing

import kotlin.time.Clock
import org.openforis.collectone.app.domain.error.DomainError
import org.openforis.collectone.app.domain.model.MutationLogItem
import org.openforis.collectone.app.domain.model.MutationSyncState
import org.openforis.collectone.app.domain.model.SyncStatus
import org.openforis.collectone.app.domain.model.formatMutationTime
import org.openforis.collectone.app.domain.repository.ImpactEventRepository
import org.openforis.collectone.app.domain.repository.MutationRepository
import org.openforis.collectone.app.domain.repository.OutboxSyncRepository
import org.openforis.collectone.app.domain.repository.SurveyRepository
import org.openforis.collectone.app.domain.repository.TransactionRunner

/**
 * In-memory [OutboxSyncRepository] fake for tests that run without the real sync engine.
 *
 * Marks matching outbox [MutationLogItem]s as [MutationSyncState.UPLOADED], updates linked entity
 * and submission [SyncStatus] to [SyncStatus.SYNCED], and marks queued impact events uploaded when
 * [syncNow] runs.
 */
class FakeOutboxSyncRepository(
  private val mutationRepository: MutationRepository,
  private val surveyRepository: SurveyRepository,
  private val transactionRunner: TransactionRunner,
  private val impactEventRepository: ImpactEventRepository? = null,
  private val clock: Clock = Clock.System,
) : OutboxSyncRepository {
  private sealed interface PendingScope {
    data class Record(val surveyId: String, val entityId: String, val submissionId: String?) :
      PendingScope

    data class Survey(val surveyId: String) : PendingScope
  }

  private var pendingScope: PendingScope? = null

  override suspend fun retryRecord(surveyId: String, entityId: String, submissionId: String?): Int {
    pendingScope = PendingScope.Record(surveyId, entityId, submissionId)
    return mutationRepository.getMutations().count {
      it.isOutbox && it.matchesRecord(surveyId, entityId, submissionId)
    }
  }

  override suspend fun retryRejected(surveyId: String): Int {
    pendingScope = PendingScope.Survey(surveyId)
    return mutationRepository.getMutations().count { it.isOutbox && it.surveyId == surveyId }
  }

  override suspend fun discardRejected(
    surveyId: String,
    entityId: String,
    submissionId: String?,
  ): Int = transactionRunner {
    val all = mutationRepository.getMutations()
    val kept = all.filterNot { it.isOutbox && it.matchesRecord(surveyId, entityId, submissionId) }
    val removed = all.size - kept.size
    if (removed > 0) {
      mutationRepository.setMutations(kept)
    }
    removed
  }

  override suspend fun awaitSurveySaved(surveyId: String): DomainError? {
    pendingScope = null
    return null
  }

  override suspend fun syncNow() {
    val scope = pendingScope
    pendingScope = null
    transactionRunner {
      val completed = formatMutationTime(clock.now())
      when (scope) {
        is PendingScope.Record -> syncRecord(scope, completed)
        is PendingScope.Survey -> syncSurvey(scope.surveyId, completed)
        null -> syncSurvey(surveyId = null, completed = completed)
      }
    }
  }

  private suspend fun syncRecord(scope: PendingScope.Record, completed: String) {
    val target =
      mutationRepository.getMutations().firstOrNull {
        it.isOutbox && it.matchesRecord(scope.surveyId, scope.entityId, scope.submissionId)
      } ?: return
    mutationRepository.updateMutation(target.id) { item ->
      item.copy(
        state = MutationSyncState.UPLOADED,
        stateDetail = UPLOADED_DETAIL,
        startedTimestamp = item.startedTimestamp ?: completed,
        completedTimestamp = completed,
      )
    }
    val subId = target.submissionId
    if (subId != null) {
      surveyRepository.updateSubmissionSyncStatus(subId, SyncStatus.SYNCED)
    } else {
      surveyRepository.updateEntitySyncStatus(target.entityId, SyncStatus.SYNCED)
    }
  }

  private suspend fun syncSurvey(surveyId: String?, completed: String) {
    impactEventRepository?.markAllUploaded()
    val allMutations = mutationRepository.getMutations()
    val matches = allMutations.any { it.isOutbox && (surveyId == null || it.surveyId == surveyId) }
    if (!matches) return
    mutationRepository.setMutations(
      allMutations.map { item ->
        if (item.isOutbox && (surveyId == null || item.surveyId == surveyId)) {
          item.copy(
            state = MutationSyncState.UPLOADED,
            stateDetail = UPLOADED_DETAIL,
            startedTimestamp = item.startedTimestamp ?: completed,
            completedTimestamp = completed,
          )
        } else {
          item
        }
      }
    )
    surveyRepository.markAllSynced()
  }

  private fun MutationLogItem.matchesRecord(
    surveyId: String,
    entityId: String,
    submissionId: String?,
  ): Boolean {
    val targetSubmissionId = this.submissionId.takeUnless { operationKind.isEntityOperation }
    return this.surveyId == surveyId &&
      this.entityId == entityId &&
      targetSubmissionId == submissionId
  }

  private companion object {
    const val UPLOADED_DETAIL = "Uploaded"
  }
}
