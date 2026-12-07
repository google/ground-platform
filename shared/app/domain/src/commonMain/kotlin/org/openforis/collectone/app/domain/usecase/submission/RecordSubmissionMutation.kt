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
package org.openforis.collectone.app.domain.usecase.submission

import org.openforis.collectone.app.domain.model.MutationLogItem
import org.openforis.collectone.app.domain.model.MutationOperationKind
import org.openforis.collectone.app.domain.model.MutationSyncState
import org.openforis.collectone.app.domain.model.SubmissionNotice
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.app.domain.model.message
import org.openforis.collectone.app.domain.model.thumbnail.SurveyThumbnailGenerator
import org.openforis.collectone.app.domain.repository.MutationRepository
import org.openforis.collectone.app.domain.repository.SurveyRepository

/**
 * Persists created/updated entities or standalone submissions, updates survey entity counts and
 * thumbnails, and queues the corresponding [MutationLogItem]s inside the active transaction.
 */
internal class RecordSubmissionMutation(
  private val surveyRepository: SurveyRepository,
  private val mutationRepository: MutationRepository,
) {
  suspend fun recordCreatedEntity(
    target: ResolvedSubmissionTarget,
    draft: CreatedEntityDraft,
    actorName: String,
    opTime: String,
  ): FormSubmissionCompletionResult {
    val snapshot = target.snapshot
    val entity = draft.entity
    val submission = draft.submission
    val updatedEntities = listOf(entity) + snapshot.entities
    surveyRepository.setEntities(updatedEntities)
    surveyRepository.updateSurvey(snapshot.surveyId) { item ->
      item.copy(
        entityCount = updatedEntities.size,
        thumbnail =
          SurveyThumbnailGenerator.updateFeatures(
            existing = item.thumbnail,
            surveyId = snapshot.surveyId,
            mapLayers = snapshot.mapLayers,
            entities = updatedEntities,
          ),
      )
    }

    val entityMutation =
      MutationLogItem(
        id = "mut-create-ent-${entity.id}",
        surveyId = snapshot.surveyId,
        operationKind = MutationOperationKind.CREATE_ENTITY,
        title = "Created entity ${entity.label}",
        targetLabel = entity.label,
        entityId = entity.id,
        submissionId = submission.id,
        actorName = actorName,
        state = MutationSyncState.QUEUED,
        stateDetail = "Waiting to upload new entity",
        operationTimestamp = opTime,
        startedTimestamp = opTime,
        completedTimestamp = null,
        payloadSummary = "Created new entity via save_to",
      )
    val submissionMutation =
      createSubmissionMutation(
        surveyId = snapshot.surveyId,
        title = target.resolvedTitle,
        targetLabel = entity.label,
        entityId = entity.id,
        submission = submission,
        actorName = actorName,
        opTime = opTime,
      )
    mutationRepository.prependMutations(listOf(entityMutation, submissionMutation))

    return FormSubmissionCompletionResult(
      submissionId = submission.id,
      selectedEntityId = entity.id,
      selectedSubmissionId = submission.id,
      notice = SubmissionNotice.ENTITY_CREATED.message(entity.label),
    )
  }

  suspend fun recordStandaloneSubmission(
    target: ResolvedSubmissionTarget,
    submission: SubmissionPreviewItem,
    actorName: String,
    coordSummary: String,
    opTime: String,
  ): FormSubmissionCompletionResult {
    val snapshot = target.snapshot
    surveyRepository.setStandaloneSubmissions(listOf(submission) + snapshot.standaloneSubmissions)

    val fieldCount = submission.fields.size
    val targetLabel =
      if (coordSummary.isNotBlank()) "Standalone Field Log ($coordSummary)"
      else "Standalone Field Log"
    val submissionMutation =
      MutationLogItem(
        id = "mut-sub-${submission.id}",
        surveyId = snapshot.surveyId,
        operationKind = MutationOperationKind.CREATE_SUBMISSION,
        title = target.resolvedTitle,
        targetLabel = targetLabel,
        entityId = "",
        submissionId = submission.id,
        actorName = actorName,
        state = MutationSyncState.UPLOADING,
        stateDetail = "Uploading standalone submission ($fieldCount fields) to Collect One Cloud",
        operationTimestamp = opTime,
        startedTimestamp = opTime,
        completedTimestamp = null,
        payloadSummary = "$fieldCount fields • Standalone Field Log",
      )
    mutationRepository.prependMutations(listOf(submissionMutation))

    return FormSubmissionCompletionResult(
      submissionId = submission.id,
      selectedEntityId = null,
      selectedSubmissionId = submission.id,
      notice = SubmissionNotice.STANDALONE_SUBMITTED.message(target.resolvedTitle, coordSummary),
    )
  }

  suspend fun recordUpdatedEntity(
    target: ResolvedSubmissionTarget,
    draft: UpdatedEntityDraft,
    actorName: String,
    opTime: String,
  ): FormSubmissionCompletionResult {
    val entity = draft.entity
    val submission = draft.submission
    val surveyId = target.snapshot.surveyId
    surveyRepository.upsertEntities(listOf(entity))

    val entityNoun = entity.typeNoun.ifBlank { entity.datasetName }
    val submissionMutation =
      createSubmissionMutation(
        surveyId = surveyId,
        title = target.resolvedTitle,
        targetLabel = entity.label,
        entityId = entity.id,
        submission = submission,
        actorName = actorName,
        opTime = opTime,
      )
    val entityUpdateMutation =
      MutationLogItem(
        id = "mut-ent-${submission.id}",
        surveyId = surveyId,
        operationKind = MutationOperationKind.UPDATE_ENTITY,
        title = "Marked ${entityNoun.lowercase()} as ${draft.nextStatus}",
        targetLabel = entity.label,
        entityId = entity.id,
        submissionId = submission.id,
        actorName = actorName,
        state = MutationSyncState.QUEUED,
        stateDetail = "Waiting to upload",
        operationTimestamp = opTime,
        startedTimestamp = opTime,
        completedTimestamp = null,
        payloadSummary = "$entityNoun status updated",
      )
    mutationRepository.prependMutations(listOf(submissionMutation, entityUpdateMutation))

    return FormSubmissionCompletionResult(
      submissionId = submission.id,
      selectedEntityId = entity.id,
      selectedSubmissionId = null,
      notice =
        SubmissionNotice.ENTITY_SUBMITTED.message(
          target.resolvedTitle,
          entity.label,
          draft.previousMarkerSymbol,
          draft.nextMarkerSymbol,
          draft.nextStatus,
        ),
      updateSelectedSubmissionId = false,
    )
  }

  private fun createSubmissionMutation(
    surveyId: String,
    title: String,
    targetLabel: String,
    entityId: String,
    submission: SubmissionPreviewItem,
    actorName: String,
    opTime: String,
  ): MutationLogItem =
    MutationLogItem(
      id = "mut-sub-${submission.id}",
      surveyId = surveyId,
      operationKind = MutationOperationKind.CREATE_SUBMISSION,
      title = title,
      targetLabel = targetLabel,
      entityId = entityId,
      submissionId = submission.id,
      actorName = actorName,
      state = MutationSyncState.UPLOADING,
      stateDetail = "Uploading",
      operationTimestamp = opTime,
      startedTimestamp = opTime,
      completedTimestamp = null,
      payloadSummary = "${submission.fields.size} responses",
    )
}
