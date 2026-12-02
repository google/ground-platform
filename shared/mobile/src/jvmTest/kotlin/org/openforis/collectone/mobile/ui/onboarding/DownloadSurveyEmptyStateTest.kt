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
import org.openforis.collectone.app.domain.model.UserDataSyncState
import org.openforis.collectone.app.ui.onboarding.OnboardingActions
import org.openforis.collectone.app.ui.onboarding.OnboardingUiState
import org.openforis.collectone.app.ui.session.USER_DATA_SYNC_ERROR_BANNER_TAG
import org.openforis.collectone.core.forms.ui.AppTheme

/**
 * Characterizes Download survey's empty-state copy when no surveys are shared yet vs. when a
 * non-blank search query filters out all surveys, and where it reports a failed sync.
 */
@OptIn(ExperimentalTestApi::class)
class DownloadSurveyEmptyStateTest {
  private val noOpActions =
    object : OnboardingActions {
      override fun signInWithGoogle() {}

      override fun setTermsChecked(checked: Boolean) {}

      override fun acceptTermsOfService() {}

      override fun declineTermsOfService() {}

      override fun navigateBackFromDownloadSurvey() {}

      override fun confirmSignOut() {}

      override fun dismissSignOutPrompt() {}

      override fun updateSearchQuery(query: String) {}

      override fun clearSearchQuery() {}

      override fun downloadSurvey(surveyId: String) {}

      override fun promptRemoveDownloadedSurvey(surveyId: String) {}

      override fun confirmRemoveDownloadedSurvey() {}

      override fun dismissRemoveDownloadedSurvey() {}

      override fun openSurvey(surveyId: String) {}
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
            isDarkTheme = false,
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
          isDarkTheme = false,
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
          isDarkTheme = false,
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
          isDarkTheme = false,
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
          isDarkTheme = false,
          syncState = sessionExpired,
        )
      }
    }

    onNodeWithTag(USER_DATA_SYNC_ERROR_BANNER_TAG).assertExists()
    onNodeWithTag(DOWNLOAD_SURVEY_LOAD_ERROR_TAG).assertDoesNotExist()
    onNodeWithText("No surveys match \"zzqx-survey\"").assertExists()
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
