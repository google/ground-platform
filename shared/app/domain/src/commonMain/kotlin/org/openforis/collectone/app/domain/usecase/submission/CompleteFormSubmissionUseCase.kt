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

import kotlin.time.Clock
import okio.HashingSink
import okio.blackholeSink
import okio.buffer
import okio.use
import org.openforis.collectone.app.domain.model.AnswerDisplay
import org.openforis.collectone.app.domain.model.AuthProfile
import org.openforis.collectone.app.domain.model.FormRunner
import org.openforis.collectone.app.domain.model.Measurement
import org.openforis.collectone.app.domain.model.MeasurementUnitSystem
import org.openforis.collectone.app.domain.model.SubmissionMediaEntry
import org.openforis.collectone.app.domain.model.formatMutationTime
import org.openforis.collectone.app.domain.repository.DeviceLocationSnapshot
import org.openforis.collectone.app.domain.repository.MutationRepository
import org.openforis.collectone.app.domain.repository.SubmissionAttachmentRepository
import org.openforis.collectone.app.domain.repository.SurveyRepository
import org.openforis.collectone.app.domain.repository.TransactionRunner
import org.openforis.collectone.app.domain.usecase.LaunchFormUseCase
import org.openforis.collectone.app.domain.usecase.ResolveFormDefForLaunchUseCase
import org.openforis.collectone.core.forms.media.MediaAttachment
import org.openforis.collectone.core.forms.model.EntityState
import org.openforis.collectone.core.ids.RecordIds
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.RecordInstance

/**
 * Multi-repository domain use case orchestrating [SurveyRepository] and [MutationRepository] when a
 * collector completes a form submission:
 * 1. Resolves the active survey, form definition, target dataset, and target entity / launch mode
 *    via [ResolveSubmissionTarget].
 * 2. Extracts answered fields via [SubmissionFieldExtractor] and evaluates XForms `save_to` /
 *    `entities:entity` bindings via [ApplySaveToBindings].
 * 3. Builds the new/updated entity or standalone submission via [BuildEntityFromSubmission].
 * 4. Persists the change and queues the resulting mutations via [RecordSubmissionMutation].
 * 5. Hands the submission's media to [SubmissionAttachmentRepository], when the device has one.
 */
class CompleteFormSubmissionUseCase(
  private val surveyRepository: SurveyRepository,
  private val mutationRepository: MutationRepository,
  private val transactionRunner: TransactionRunner,
  /** Labels and values of answered questions as the form runner shows them. */
  private val answerDisplay: AnswerDisplay,
  /** The device clock, recorded as each submission's `clientUpdatedAt` when it is saved. */
  private val clock: Clock,
  private val resolveFormDefForLaunchUseCase: ResolveFormDefForLaunchUseCase =
    ResolveFormDefForLaunchUseCase(),
  /** IDs of new map features and submissions (random UUIDs). */
  private val newId: () -> String = RecordIds::newId,
  /**
   * Keeps the media of submissions on the device. Null where nothing does (the web console), and
   * the media of a submission is then dropped once its form closes.
   */
  private val attachmentRepository: SubmissionAttachmentRepository? = null,
) {
  private val submissionFieldExtractor = SubmissionFieldExtractor(answerDisplay, clock)
  private val resolveSubmissionTarget =
    ResolveSubmissionTarget(
      surveyRepository = surveyRepository,
      answerDisplay = answerDisplay,
      resolveFormDefForLaunchUseCase = resolveFormDefForLaunchUseCase,
    )
  private val applySaveToBindings = ApplySaveToBindings()
  private val buildEntityFromSubmission =
    BuildEntityFromSubmission(saveToBindings = applySaveToBindings, newId = newId)
  private val recordSubmissionMutation =
    RecordSubmissionMutation(
      surveyRepository = surveyRepository,
      mutationRepository = mutationRepository,
    )

  /**
   * Records [submission] as collected by [collector] at [location], with the location's accuracy
   * reported in [unitSystem], and hands its media to the device's attachment repository. Returns a
   * [SubmissionCompletionOutcome.Completed] on success or an explicit failure reason when the
   * submission cannot be completed.
   *
   * The media is saved inside the transaction that records the submission, before it is committed:
   * if the media can't be saved this throws (an `IOException`) and nothing is recorded, so a
   * recorded submission always has its media.
   */
  suspend fun completeWithOutcome(
    submission: FormSubmission,
    collector: AuthProfile,
    location: DeviceLocationSnapshot,
    unitSystem: MeasurementUnitSystem,
  ): SubmissionCompletionOutcome = transactionRunner {
    val runnerState = submission.formRunner?.formState
    val request =
      SubmissionRequest(
        recordInstance =
          submission.recordInstance ?: runnerState?.recordInstance ?: RecordInstance(),
        entityStates = submission.entityStates ?: runnerState?.entityStates ?: emptyList(),
        formRunner = submission.formRunner,
        customFormDef = submission.customFormDef,
        activeFormId = submission.activeFormId,
        activeEntityId = submission.activeEntityId,
        selectedEntityId = submission.selectedEntityId,
        wasFormLaunchedWithoutEntity = submission.wasFormLaunchedWithoutEntity,
        collector = collector,
        location = SubmissionLocation.from(location, unitSystem),
        mediaAttachments = submission.attachments.map(::toMediaEntry),
      )
    completeInsideTransaction(request).also { outcome ->
      if (outcome is SubmissionCompletionOutcome.Completed && submission.attachments.isNotEmpty()) {
        attachmentRepository?.save(
          outcome.result.submissionId,
          surveyRepository.getActiveSurveyId(),
          submission.attachments,
        )
      }
    }
  }

  /**
   * Records [submission] as collected by [collector] at [location], with the location's accuracy
   * reported in [unitSystem], and hands its media to the device's attachment repository. Returns
   * `null` if the submission can't be completed; prefer [completeWithOutcome] to distinguish
   * failure reasons.
   */
  suspend fun submit(
    submission: FormSubmission,
    collector: AuthProfile,
    location: DeviceLocationSnapshot,
    unitSystem: MeasurementUnitSystem,
  ): FormSubmissionCompletionResult? =
    completeWithOutcome(submission, collector, location, unitSystem).resultOrNull()

  /**
   * Records the submission and queues its upload in one atomic change to the local data store.
   * Returns `null` if the submission can't be completed; prefer [completeWithOutcome] for
   * structured failure reasons and media attachment support.
   */
  suspend operator fun invoke(
    recordInstance: RecordInstance,
    entityStates: List<EntityState> = emptyList(),
    formRunner: FormRunner? = null,
    customFormDef: FormDef? = null,
    activeDataCollectionFormId: String? = null,
    activeDataCollectionEntityId: String? = null,
    selectedEntityId: String? = null,
    wasFormLaunchedWithoutEntity: Boolean = false,
    signedInUserName: String,
    signedInUserEmail: String,
    userGpsCoordinatesLabel: String,
    userGpsNormalizedX: Float,
    userGpsNormalizedY: Float,
    gnssAccuracy: Measurement? = null,
    userLatLng: LatLng? = null,
    userAltitudeMeters: Double? = null,
    userAccuracyMeters: Double? = null,
  ): FormSubmissionCompletionResult? = transactionRunner {
    val request =
      SubmissionRequest(
        recordInstance = recordInstance,
        entityStates = entityStates,
        formRunner = formRunner,
        customFormDef = customFormDef,
        activeFormId = activeDataCollectionFormId,
        activeEntityId = activeDataCollectionEntityId,
        selectedEntityId = selectedEntityId,
        wasFormLaunchedWithoutEntity = wasFormLaunchedWithoutEntity,
        collector =
          AuthProfile(
            displayName = signedInUserName,
            email = signedInUserEmail,
            organizationName = "",
          ),
        location =
          SubmissionLocation(
            rawCoordinates = userGpsCoordinatesLabel,
            normalizedX = userGpsNormalizedX,
            normalizedY = userGpsNormalizedY,
            gnssAccuracy = gnssAccuracy,
            latLng = userLatLng,
            altitudeMeters = userAltitudeMeters,
            accuracyMeters = userAccuracyMeters,
          ),
      )
    completeInsideTransaction(request).resultOrNull()
  }

  private suspend fun completeInsideTransaction(
    request: SubmissionRequest
  ): SubmissionCompletionOutcome {
    val target =
      when (val resolution = resolveSubmissionTarget.resolve(request)) {
        is TargetResolution.Resolved -> resolution.target
        is TargetResolution.Failure -> return resolution.outcome
      }

    val savedAt = clock.now()
    val opTime = formatMutationTime(savedAt)
    val extractedFields =
      submissionFieldExtractor.extractSubmissionFields(
        recordInstance = request.recordInstance,
        formRunner = request.formRunner,
        resolvedFormDef = target.resolvedFormDef,
        form = target.form,
        gnssAccuracy = request.location.gnssAccuracy,
      )
    val bindings = applySaveToBindings.extract(target.entityStates, extractedFields)
    val actorName = request.collector.displayName

    val result =
      when (val mode = target.mode) {
        is SubmissionTargetMode.CreateEntity -> {
          val draft =
            buildEntityFromSubmission.buildCreatedEntity(
              target = target,
              mode = mode,
              bindings = bindings,
              extractedFields = extractedFields,
              request = request,
              savedAt = savedAt,
            )
          recordSubmissionMutation.recordCreatedEntity(
            target = target,
            draft = draft,
            actorName = actorName,
            opTime = opTime,
          )
        }
        SubmissionTargetMode.Standalone -> {
          val submission =
            buildEntityFromSubmission.buildStandaloneSubmission(
              target = target,
              extractedFields = extractedFields,
              request = request,
              savedAt = savedAt,
            )
          recordSubmissionMutation.recordStandaloneSubmission(
            target = target,
            submission = submission,
            actorName = actorName,
            coordSummary = request.location.coordinatesWithoutAccuracySuffix(),
            opTime = opTime,
          )
        }
        is SubmissionTargetMode.UpdateEntity -> {
          val draft =
            buildEntityFromSubmission.buildUpdatedEntity(
              target = target,
              entity = mode.entity,
              bindings = bindings,
              extractedFields = extractedFields,
              request = request,
              savedAt = savedAt,
            )
          recordSubmissionMutation.recordUpdatedEntity(
            target = target,
            draft = draft,
            actorName = actorName,
            opTime = opTime,
          )
        }
      }

    return SubmissionCompletionOutcome.Completed(result)
  }

  private fun toMediaEntry(attachment: MediaAttachment): SubmissionMediaEntry {
    val sha256 = runCatching {
      val hashing = HashingSink.sha256(blackholeSink())
      attachment.content.source().use { source -> hashing.buffer().use { it.writeAll(source) } }
      hashing.hash.hex()
    }
      .getOrDefault("")
    return SubmissionMediaEntry(
      fileName = attachment.fileName,
      mimeType = attachment.mimeType,
      sha256 = sha256,
      durationMillis = attachment.durationMillis,
      widthPx = attachment.widthPx,
      heightPx = attachment.heightPx,
    )
  }

  companion object {
    const val ENTITY_REF_FIELD_PATH: String = LaunchFormUseCase.ENTITY_REF_FIELD_PATH
  }
}
