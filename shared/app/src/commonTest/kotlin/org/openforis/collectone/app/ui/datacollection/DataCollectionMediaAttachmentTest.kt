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
package org.openforis.collectone.app.ui.datacollection

import app.cash.turbine.test
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import okio.Buffer
import okio.IOException
import okio.Source
import org.openforis.collectone.app.domain.repository.PendingMediaUpload
import org.openforis.collectone.app.domain.repository.SubmissionAttachmentRepository
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.domain_notice_submission_media_not_saved
import org.openforis.collectone.app.testing.takeReceivedItems
import org.openforis.collectone.app.ui.text.UiText
import org.openforis.collectone.core.forms.media.MediaAttachment
import org.openforis.collectone.core.forms.media.MediaContent
import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer
import org.openforis.collectone.core.forms.ui.FormRunnerViewModel

/**
 * Fixtures are built outside `runNow` on purpose: the view model's `Dispatchers.Unconfined` scope
 * only runs nested coroutines after the current one yields, so a fixture built inside an Unconfined
 * block would not see its own state updates until the block ends.
 */
class DataCollectionMediaAttachmentTest {
  /** A form with one photo question, `/data/leaf_photo`. */
  private val leafPhotoFormDef =
    XFormsXmlSerializer.deserializeFormDef(
      """
      <?xml version="1.0"?>
      <h:html xmlns="http://www.w3.org/2002/xforms"
              xmlns:h="http://www.w3.org/1999/xhtml"
              xmlns:orx="http://openrosa.org/xforms">
        <h:head>
          <h:title>Leaf photo</h:title>
          <model>
            <instance>
              <data id="leaf_photo_form">
                <leaf_photo/>
                <orx:meta><orx:instanceID/></orx:meta>
              </data>
            </instance>
            <bind nodeset="/data/leaf_photo" type="binary"/>
          </model>
        </h:head>
        <h:body>
          <upload ref="/data/leaf_photo" mediatype="image/*"><label>Leaf</label></upload>
        </h:body>
      </h:html>
      """
        .trimIndent()
    )

  /** Media in a file the attachment owns, which counts how often it was asked to delete it. */
  private class CapturedContent : MediaContent {
    var discards = 0
      private set

    override val sizeBytes: Long = 4

    override fun source(): Source = Buffer().writeUtf8("jpeg")

    override fun discard() {
      discards++
    }
  }

  /** Keeps what was saved for each submission, or fails every save with [failure]. */
  private class RecordingAttachments : SubmissionAttachmentRepository {
    val saved = mutableMapOf<String, List<MediaAttachment>>()
    val surveyIds = mutableMapOf<String, String>()
    var failure: IOException? = null

    override suspend fun save(
      submissionId: String,
      surveyId: String,
      attachments: List<MediaAttachment>,
    ) {
      surveyIds[submissionId] = surveyId
      failure?.let { throw it }
      saved[submissionId] = attachments
    }

    override suspend fun attachmentsOf(submissionId: String) = saved[submissionId].orEmpty()

    override suspend fun delete(submissionId: String) {
      saved.remove(submissionId)
    }

    override suspend fun deleteAll() = saved.clear()

    override suspend fun pendingUploads() = emptyList<PendingMediaUpload>()

    override suspend fun markUploaded(submissionId: String, fileName: String) = Unit
  }

  private val photoEntityId = "00000009-1699-51bb-b7a3-f90a60bedd4d"

  /** Opens the leaf photo form on a map feature and answers it with [content]. */
  private fun DataCollectionFixture.openLeafPhotoForm(content: MediaContent): FormRunnerViewModel {
    viewModel.updateCustomFormDef(leafPhotoFormDef, isPreset = true)
    viewModel.launchFormForEntity(photoEntityId, "form-eudr-baseline")
    val controller = assertNotNull(uiState.openForm.activeFormRunnerViewModel)
    assertNull(
      controller.attachMedia("/data/leaf_photo", MediaAttachment("leaf.jpg", "image/jpeg", content))
    )
    return controller
  }

  private fun DataCollectionFixture.photoEntitySubmissionIds(): List<String> =
    uiState.survey.entities.first { it.id == photoEntityId }.submissions.map { it.id }

  @Test
  fun completeActiveFormSubmission_handsTheFormsMediaToTheDevice() = runTest {
    val attachments = RecordingAttachments()
    val f = DataCollectionFixture(submissionAttachments = attachments)
    val before = f.photoEntitySubmissionIds()
    val controller = f.openLeafPhotoForm(CapturedContent())

    f.viewModel.completeActiveFormSubmission(controller.formState.recordInstance)

    val newSubmissionId = (f.photoEntitySubmissionIds() - before.toSet()).single()
    assertEquals(setOf(newSubmissionId), attachments.saved.keys)
    assertEquals(
      listOf("leaf.jpg"),
      attachments.saved.getValue(newSubmissionId).map { it.fileName },
    )
    assertFalse(f.uiState.isDataCollectionFormOpen)
  }

  @Test
  fun completeActiveFormSubmission_whoseMediaCannotBeSaved_recordsNothingAndSaysSo() = runTest {
    val attachments = RecordingAttachments().apply { failure = IOException("No space left") }
    val f = DataCollectionFixture(submissionAttachments = attachments)
    val before = f.photoEntitySubmissionIds()
    val content = CapturedContent()
    val controller = f.openLeafPhotoForm(content)
    f.viewModel.events.test {
      f.viewModel.completeActiveFormSubmission(controller.formState.recordInstance)

      // The local store rolled the submission back, and the form is still open with its media.
      assertEquals(before, f.photoEntitySubmissionIds())
      assertTrue(f.uiState.isDataCollectionFormOpen)
      assertEquals(0, content.discards)
      assertNotNull(controller.attachmentFor("/data/leaf_photo"))
      val notice = assertIs<DataCollectionEvent.Notice>(takeReceivedItems().last())
      assertEquals(
        Res.string.domain_notice_submission_media_not_saved,
        assertIs<UiText.Resource>(notice.message).resource,
      )
    }
  }

  @Test
  fun closingAFormWithoutSubmitting_deletesTheMediaItCaptured() {
    val attachments = RecordingAttachments()
    val f = DataCollectionFixture(submissionAttachments = attachments)
    val content = CapturedContent()
    f.openLeafPhotoForm(content)

    f.viewModel.closeActiveFormRunner()

    assertEquals(1, content.discards)
    assertTrue(attachments.saved.isEmpty())
  }

  @Test
  fun relaunchingTheOpenForm_deletesTheMediaThePreviousOneCaptured() {
    val f = DataCollectionFixture()
    val content = CapturedContent()
    f.openLeafPhotoForm(content)

    f.viewModel.updateCustomFormDef(leafPhotoFormDef, isPreset = true)

    assertEquals(1, content.discards)
    assertNull(
      assertNotNull(f.uiState.openForm.activeFormRunnerViewModel).attachmentFor("/data/leaf_photo")
    )
  }

  @Test
  fun withoutAnAttachmentRepository_submittingDropsTheMediaWhenTheFormCloses() = runTest {
    // The web console: nothing keeps media on the device.
    val f = DataCollectionFixture()
    val before = f.photoEntitySubmissionIds()
    val content = CapturedContent()
    val controller = f.openLeafPhotoForm(content)

    f.viewModel.completeActiveFormSubmission(controller.formState.recordInstance)

    assertEquals(before.size + 1, f.photoEntitySubmissionIds().size)
    assertFalse(f.uiState.isDataCollectionFormOpen)
    assertEquals(1, content.discards)
  }
}
