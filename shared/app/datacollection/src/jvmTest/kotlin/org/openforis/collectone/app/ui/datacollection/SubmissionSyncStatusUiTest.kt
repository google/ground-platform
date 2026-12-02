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

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.app.domain.model.SubmissionViewer
import org.openforis.collectone.app.domain.model.SyncStatus
import org.openforis.collectone.app.ui.datacollection.submissions.SubmissionFullDetailsCard
import org.openforis.collectone.core.forms.ui.AppTheme

/**
 * The cloud icon of a submission's mobile details: shown for this device's own uploads, not for
 * submissions that came from another device.
 */
class SubmissionSyncStatusUiTest {
  private fun details(syncStatus: SyncStatus, isUploadedFromThisDevice: Boolean) =
    SubmissionDetailsUiState(
      submission =
        SubmissionPreviewItem(
          id = "sub-1",
          entityId = "plot-1",
          formId = "form-1",
          formTitle = "Land Use Verification",
          formVersion = "1",
          collectorName = "Dr. Amina Osei",
          collectorEmail = "amina@example.org",
          fields = emptyList(),
          syncStatus = syncStatus,
        ),
      viewer = SubmissionViewer(email = "amina@example.org", isOrganizer = true),
      isUploadedFromThisDevice = isUploadedFromThisDevice,
    )

  @Test
  fun showsSyncStatus_forThisDevicesUploads_andWhileUploadingOrFailed() {
    assertTrue(details(SyncStatus.SYNCED, isUploadedFromThisDevice = true).showsSyncStatus)
    assertFalse(details(SyncStatus.SYNCED, isUploadedFromThisDevice = false).showsSyncStatus)
    assertTrue(details(SyncStatus.UPLOADING, isUploadedFromThisDevice = false).showsSyncStatus)
    assertTrue(details(SyncStatus.FAILED, isUploadedFromThisDevice = false).showsSyncStatus)
  }

  @Test
  fun syncedSubmissionFromThisDevice_showsTheCloudSyncedIcon() = runComposeUiTest {
    setContent {
      AppTheme {
        SubmissionFullDetailsCard(
          uiState = details(SyncStatus.SYNCED, isUploadedFromThisDevice = true),
          backLabel = "Back",
          onBack = {},
          onSharePdf = {},
        )
      }
    }

    onNodeWithContentDescription(SYNCED, useUnmergedTree = true).assertExists()
  }

  @Test
  fun syncedSubmissionFromAnotherDevice_showsNoCloudIcon() = runComposeUiTest {
    setContent {
      AppTheme {
        SubmissionFullDetailsCard(
          uiState = details(SyncStatus.SYNCED, isUploadedFromThisDevice = false),
          backLabel = "Back",
          onBack = {},
          onSharePdf = {},
        )
      }
    }

    onAllNodesWithContentDescription(SYNCED, useUnmergedTree = true).assertCountEquals(0)
  }

  @Test
  fun submissionStillUploading_showsItsUploadStatus() = runComposeUiTest {
    setContent {
      AppTheme {
        SubmissionFullDetailsCard(
          uiState = details(SyncStatus.UPLOADING, isUploadedFromThisDevice = false),
          backLabel = "Back",
          onBack = {},
          onSharePdf = {},
        )
      }
    }

    onNodeWithContentDescription("Uploading changes", useUnmergedTree = true).assertExists()
  }

  private companion object {
    const val SYNCED = "All changes saved"
  }
}
