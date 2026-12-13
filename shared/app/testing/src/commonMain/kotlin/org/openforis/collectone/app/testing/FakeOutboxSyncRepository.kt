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
  private var pendingSurveyId: String? = null

  override suspend fun retryRejected(surveyId: String): Int {
    pendingSurveyId = surveyId
    return mutationRepository.getMutations().count { it.isOutbox && it.surveyId == surveyId }
  }

  override suspend fun awaitSurveySaved(surveyId: String): DomainError? {
    pendingSurveyId = null
    return null
  }

  override suspend fun syncNow() {
    val surveyId = pendingSurveyId
    pendingSurveyId = null
    transactionRunner {
      val completed = formatMutationTime(clock.now())
      syncSurvey(surveyId = surveyId, completed = completed)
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

  private companion object {
    const val UPLOADED_DETAIL = "Uploaded"
  }
}
