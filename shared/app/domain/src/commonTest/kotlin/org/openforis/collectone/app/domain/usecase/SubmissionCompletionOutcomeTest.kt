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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import okio.ByteString.Companion.encodeUtf8
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.domain.model.AnswerDisplay
import org.openforis.collectone.app.domain.model.AuthProfile
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.MeasurementUnitSystem
import org.openforis.collectone.app.domain.repository.DeviceLocationSnapshot
import org.openforis.collectone.app.domain.repository.PendingMediaUpload
import org.openforis.collectone.app.domain.repository.SubmissionAttachmentRepository
import org.openforis.collectone.app.domain.usecase.submission.CompleteFormSubmissionUseCase
import org.openforis.collectone.app.domain.usecase.submission.FormSubmission
import org.openforis.collectone.app.domain.usecase.submission.SubmissionCompletionOutcome
import org.openforis.collectone.app.testing.FakeClock
import org.openforis.collectone.core.forms.engine.FormSession
import org.openforis.collectone.core.forms.media.MediaAttachment
import org.openforis.collectone.core.forms.model.FormState
import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.RecordInstance

class SubmissionCompletionOutcomeTest {
  private val formDef: FormDef = XFormsXmlSerializer.deserializeFormDef(SIMPLE_XFORM)
  private val clock = FakeClock(Instant.fromEpochMilliseconds(1_800_000_000_000L))
  private val surveys = FakeSurveyRepository()
  private val mutations = FakeMutationRepository()
  private val transactions = CountingTransactionRunner()
  private val savedAttachments = mutableMapOf<String, List<MediaAttachment>>()
  private val attachments =
    object : SubmissionAttachmentRepository {
      override suspend fun save(
        submissionId: String,
        surveyId: String,
        attachments: List<MediaAttachment>,
      ) {
        savedAttachments[submissionId] = attachments
      }

      override suspend fun pendingUploads(): List<PendingMediaUpload> = emptyList()

      override suspend fun markUploaded(submissionId: String, fileName: String) = Unit

      override suspend fun attachmentsOf(submissionId: String) =
        savedAttachments[submissionId].orEmpty()

      override suspend fun delete(submissionId: String) {
        savedAttachments.remove(submissionId)
      }

      override suspend fun deleteAll() = savedAttachments.clear()
    }
  private var nextId = 0
  private val useCase =
    CompleteFormSubmissionUseCase(
      surveyRepository = surveys,
      mutationRepository = mutations,
      transactionRunner = transactions,
      answerDisplay = SimpleAnswerDisplay,
      clock = clock,
      newId = { "id-${++nextId}" },
      attachmentRepository = attachments,
    )

  private val photo = MediaAttachment("photo.jpg", "image/jpeg", "img".encodeUtf8())
  private val collector = AuthProfile("Ana", "ana@example.org", "")
  private val location =
    DeviceLocationSnapshot(coordinatesLabel = "12.30, 4.50 (±3 m)", gnssAccuracyMeters = 3.0)

  private fun completeWithOutcome(
    activeFormId: String? = null,
    activeEntityId: String? = null,
    selectedEntityId: String? = null,
    launchedWithoutEntity: Boolean = true,
    media: List<MediaAttachment> = emptyList(),
  ): SubmissionCompletionOutcome = runNow {
    val session = FormSession(formDef)
    session.updateString("/data/notes", "clear sky")
    useCase.completeWithOutcome(
      submission =
        FormSubmission(
          recordInstance = session.state.recordInstance,
          entityStates = null,
          formRunner = null,
          customFormDef = formDef,
          activeFormId = activeFormId,
          activeEntityId = activeEntityId,
          selectedEntityId = selectedEntityId,
          wasFormLaunchedWithoutEntity = launchedWithoutEntity,
          attachments = media,
        ),
      collector = collector,
      location = location,
      unitSystem = MeasurementUnitSystem.METRIC,
    )
  }

  @Test
  fun blankActiveSurvey_returnsMissingSurveyAndLeavesStoreUntouched() {
    surveys.activeSurveyId = "   "
    surveys.forms = listOf(form(targetDatasetId = ""))

    val outcome = completeWithOutcome(media = listOf(photo))

    assertEquals(SubmissionCompletionOutcome.MissingSurvey, outcome)
    assertNull(outcome.resultOrNull())
    assertTrue(surveys.standaloneSubmissions.isEmpty())
    assertTrue(mutations.mutations.isEmpty())
    assertTrue(savedAttachments.isEmpty())
  }

  @Test
  fun noFormsAndNoActiveFormId_returnsFormNotFoundWithNullId() {
    val outcome = completeWithOutcome(media = listOf(photo))

    assertEquals(SubmissionCompletionOutcome.FormNotFound(requestedFormId = null), outcome)
    assertNull(outcome.resultOrNull())
    assertTrue(mutations.mutations.isEmpty())
    assertTrue(savedAttachments.isEmpty())
  }

  @Test
  fun noFormsWithExplicitActiveFormId_returnsFormNotFoundInsteadOfThrowing() {
    val outcome = completeWithOutcome(activeFormId = "deleted-form")

    assertEquals(
      SubmissionCompletionOutcome.FormNotFound(requestedFormId = "deleted-form"),
      outcome,
    )
    assertNull(outcome.resultOrNull())
  }

  @Test
  fun requiredEntityMissing_returnsMissingRequiredEntity() {
    surveys.forms = listOf(form(id = "visit-form", targetDatasetId = "plots"))

    val outcome =
      completeWithOutcome(
        activeFormId = "visit-form",
        launchedWithoutEntity = true,
        media = listOf(photo),
      )

    assertEquals(SubmissionCompletionOutcome.MissingRequiredEntity("visit-form"), outcome)
    assertNull(outcome.resultOrNull())
    assertTrue(mutations.mutations.isEmpty())
    assertTrue(savedAttachments.isEmpty())
  }

  @Test
  fun unknownTargetEntity_returnsTargetEntityNotFound() {
    surveys.forms = listOf(form(id = "visit-form", targetDatasetId = "plots"))

    val outcome =
      completeWithOutcome(
        activeFormId = "visit-form",
        activeEntityId = "no-such-plot",
        media = listOf(photo),
      )

    assertEquals(SubmissionCompletionOutcome.TargetEntityNotFound("no-such-plot"), outcome)
    assertNull(outcome.resultOrNull())
    assertTrue(mutations.mutations.isEmpty())
    assertTrue(savedAttachments.isEmpty())
  }

  @Test
  fun validStandaloneSubmission_returnsCompletedInSingleTransactionAndSavesMedia() {
    surveys.forms = listOf(form(targetDatasetId = ""))

    val outcome = completeWithOutcome(activeFormId = "plot-visit", media = listOf(photo))

    val completed = assertIs<SubmissionCompletionOutcome.Completed>(outcome)
    assertEquals(completed.result, outcome.resultOrNull())
    assertEquals("id-1", completed.result.submissionId)
    assertEquals(1, transactions.transactions)
    assertEquals(mapOf("id-1" to listOf(photo)), savedAttachments)
  }

  @Test
  fun submit_runsInsideASingleTransaction() {
    surveys.forms = listOf(form(targetDatasetId = ""))

    runNow {
      useCase.submit(
        submission =
          FormSubmission(
            recordInstance = RecordInstance(),
            entityStates = emptyList(),
            formRunner = null,
            customFormDef = formDef,
            activeFormId = "plot-visit",
            activeEntityId = null,
            selectedEntityId = null,
            wasFormLaunchedWithoutEntity = true,
          ),
        collector = collector,
        location = location,
        unitSystem = MeasurementUnitSystem.METRIC,
      )
    }

    assertEquals(1, transactions.transactions)
  }

  private fun form(
    id: String = "plot-visit",
    targetDatasetId: String,
    requiresEntity: Boolean = targetDatasetId.isNotBlank(),
  ) =
    FormPreviewItem(
      id = id,
      title = "Fallback title",
      description = "",
      version = "1",
      targetDatasetId = targetDatasetId,
      targetDatasetName = "",
      questionCount = 1,
      collectDataButtonLabel = "Visit",
      requiresEntity = requiresEntity,
    )

  private object SimpleAnswerDisplay : AnswerDisplay {
    override fun questionLabels(state: FormState): Map<String, String> =
      state.fieldStates.values
        .filter { !it.canonicalPath.contains("/meta") }
        .associate { it.canonicalPath to it.canonicalPath.substringAfterLast('/') }

    override fun displayValue(value: FieldValue?, dataType: DataType): String =
      value?.scalar_value?.string_value.orEmpty()
  }

  private companion object {
    val SIMPLE_XFORM =
      """
      <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml">
        <h:head>
          <h:title>Plot visit</h:title>
          <model>
            <instance>
              <data id="plot_visit" version="2">
                <notes/>
                <meta><instanceID/></meta>
              </data>
            </instance>
            <bind nodeset="/data/notes" type="string"/>
          </model>
        </h:head>
        <h:body>
          <input ref="/data/notes"><label>Notes</label></input>
        </h:body>
      </h:html>
      """
        .trimIndent()
  }
}
