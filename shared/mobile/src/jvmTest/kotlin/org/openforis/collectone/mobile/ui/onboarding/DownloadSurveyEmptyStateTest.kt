/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.mobile.ui.onboarding

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.app.domain.error.DomainError
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.UserDataSyncState
import org.openforis.collectone.app.ui.onboarding.OnboardingActions
import org.openforis.collectone.app.ui.onboarding.OnboardingUiState
import org.openforis.collectone.app.ui.session.USER_DATA_SYNC_ERROR_BANNER_TAG
import org.openforis.collectone.ui.AppTheme

/**
 * Characterizes Download survey's empty-state copy when no surveys are shared yet vs. when a
 * non-blank search query filters out all surveys, and where it reports a failed sync.
 */
@OptIn(ExperimentalTestApi::class)
class DownloadSurveyEmptyStateTest {
  private val noOpActions =
    object : OnboardingActions {
      override fun signInWithGoogle() {
        // No-op in test stub.
      }

      override fun setTermsChecked(checked: Boolean) {
        // No-op in test stub.
      }

      override fun acceptTermsOfService() {
        // No-op in test stub.
      }

      override fun declineTermsOfService() {
        // No-op in test stub.
      }

      override fun navigateBackFromDownloadSurvey() {
        // No-op in test stub.
      }

      override fun confirmSignOut() {
        // No-op in test stub.
      }

      override fun dismissSignOutPrompt() {
        // No-op in test stub.
      }

      override fun updateSearchQuery(query: String) {
        // No-op in test stub.
      }

      override fun clearSearchQuery() {
        // No-op in test stub.
      }

      override fun downloadSurvey(surveyId: String) {
        // No-op in test stub.
      }

      override fun promptRemoveDownloadedSurvey(surveyId: String) {
        // No-op in test stub.
      }

      override fun confirmRemoveDownloadedSurvey() {
        // No-op in test stub.
      }

      override fun dismissRemoveDownloadedSurvey() {
        // No-op in test stub.
      }

      override fun openSurvey(surveyId: String) {
        // No-op in test stub.
      }
    }

  @Test
  fun blankQueryWithoutSurveys_showsNoSurveysSharedYetInsteadOfMatchedEmptyQuotes() =
    runComposeUiTest {
      setContent {
        AppTheme {
          DownloadSurveyScreen(
            uiState = OnboardingUiState(surveys = emptyList(), searchQuery = "   "),
            actions = noOpActions,
            notice = null,
          )
        }
      }

      onNodeWithText("No surveys shared with you yet").assertExists()
      onNodeWithText("No surveys match \"\"").assertDoesNotExist()
      onNodeWithText("No surveys match \"   \"").assertDoesNotExist()
    }

  @Test
  fun nonBlankQueryWithoutMatches_showsMatchedQueryMessage() = runComposeUiTest {
    setContent {
      AppTheme {
        DownloadSurveyScreen(
          uiState = OnboardingUiState(surveys = emptyList(), searchQuery = "  zzqx-survey  "),
          actions = noOpActions,
          notice = null,
        )
      }
    }

    onNodeWithText("No surveys match \"zzqx-survey\"").assertExists()
    onNodeWithText("No surveys shared with you yet").assertDoesNotExist()
  }

  @Test
  fun failedSyncWithoutSurveys_showsTheErrorInsteadOfNoSurveysSharedYet() = runComposeUiTest {
    var retries = 0
    setContent {
      AppTheme {
        DownloadSurveyScreen(
          uiState = OnboardingUiState(surveys = emptyList()),
          actions = noOpActions,
          notice = null,
          syncState = sessionExpired,
          onRetrySync = { retries++ },
        )
      }
    }

    onNodeWithTag(DOWNLOAD_SURVEY_LOAD_ERROR_TAG).assertExists()
    onNodeWithText("Couldn't load data from the user data service").assertExists()
    onNodeWithText("Your session has expired. Sign in again.").assertExists()
    onNodeWithText("No surveys shared with you yet").assertDoesNotExist()
    onNodeWithTag(USER_DATA_SYNC_ERROR_BANNER_TAG).assertDoesNotExist()

    onNodeWithText("Retry").performClick()
    assertEquals(1, retries)
  }

  @Test
  fun failedSyncWhileOffline_leavesTheExplanationToTheOfflineBanner() = runComposeUiTest {
    setContent {
      AppTheme {
        DownloadSurveyScreen(
          uiState = OnboardingUiState(surveys = emptyList(), isOnline = false),
          actions = noOpActions,
          notice = null,
          syncState = sessionExpired,
        )
      }
    }

    onNodeWithTag(DOWNLOAD_SURVEY_LOAD_ERROR_TAG).assertDoesNotExist()
    onNodeWithTag(USER_DATA_SYNC_ERROR_BANNER_TAG).assertDoesNotExist()
    onNodeWithText("No surveys shared with you yet").assertExists()
  }

  @Test
  fun failedSyncWithUnmatchedSearch_showsTheErrorAboveTheNoMatchMessage() = runComposeUiTest {
    setContent {
      AppTheme {
        DownloadSurveyScreen(
          uiState = OnboardingUiState(surveys = emptyList(), searchQuery = "zzqx-survey"),
          actions = noOpActions,
          notice = null,
          syncState = sessionExpired,
        )
      }
    }

    onNodeWithTag(USER_DATA_SYNC_ERROR_BANNER_TAG).assertExists()
    onNodeWithTag(DOWNLOAD_SURVEY_LOAD_ERROR_TAG).assertDoesNotExist()
    onNodeWithText("No surveys match \"zzqx-survey\"").assertExists()
  }

  @Test
  fun closedFilterWithOnlyOpenSurveys_showsNoClosedSurveysMessage() = runComposeUiTest {
    val openSurvey =
      SurveyPreviewItem(
        id = "open-1",
        title = "Open Survey",
        description = "",
        location = "Kenya",
        isDownloaded = false,
        entityCount = 0,
      )
    setContent {
      AppTheme {
        DownloadSurveyScreen(
          uiState =
            OnboardingUiState(surveys = listOf(openSurvey), filteredSurveys = listOf(openSurvey)),
          actions = noOpActions,
          notice = null,
        )
      }
    }

    onNodeWithText("Closed").performClick()
    onNodeWithText("No closed surveys").assertExists()
    onNodeWithText("No surveys shared with you yet").assertDoesNotExist()
  }

  @Test
  fun loadErrorReplacesTheEmptyStateOnlyWhenNoSurveysLoadedAndNothingIsSearched() {
    val empty = OnboardingUiState(surveys = emptyList())
    assertEquals(true, showsDownloadSurveyLoadError(empty, sessionExpired))
    assertEquals(false, showsDownloadSurveyLoadError(empty, syncFailure = null))
    assertEquals(
      false,
      showsDownloadSurveyLoadError(empty.copy(searchQuery = "forest"), sessionExpired),
    )
    assertEquals(sessionExpired, downloadSurveySyncFailure(sessionExpired, isOnline = true))
    assertEquals(null, downloadSurveySyncFailure(sessionExpired, isOnline = false))
    assertEquals(null, downloadSurveySyncFailure(UserDataSyncState.Synced, isOnline = true))
  }

  private companion object {
    val sessionExpired =
      UserDataSyncState.Failed(serviceUrl = null, error = DomainError.Unauthenticated)
  }
}
