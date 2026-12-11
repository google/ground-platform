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
package org.openforis.collectone.mobile.ui

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.mobile.SurveyLinks
import org.openforis.collectone.mobile.ui.navigation.MobileRoute

/** Surveys opened from a share link or QR code: [SurveyLinks] and the shell's reaction to them. */
class MobileSharedSurveyLinkTest {
  private val surveyOnDevice = "00000033-6b50-51cd-ac94-baea2ea06d65"
  private val unknownSurvey = "9f0c2a4e-1b3d-4c5e-8f70-123456789abc"

  private fun signedInState(): MobileAppState {
    val state = MobileAppState(dataHolder = sampleDataHolder())
    state.viewModels.onboarding.signInWithGoogle()
    state.viewModels.onboarding.acceptTermsOfService()
    return state
  }

  @AfterTest
  fun forgetPendingLink() {
    SurveyLinks.pendingSurveyId.value?.let(SurveyLinks::consume)
  }

  @Test
  fun appAndWebLinks_andSurveyIds_waitToBeOpened() {
    for (link in
      listOf(
        "collectone://surveys/$surveyOnDevice",
        "https://console.example.com/surveys/$surveyOnDevice",
        surveyOnDevice,
      )) {
      assertTrue(SurveyLinks.open(link), link)
      assertEquals(surveyOnDevice, SurveyLinks.pendingSurveyId.value)
      assertTrue(SurveyLinks.consume(surveyOnDevice))
      assertNull(SurveyLinks.pendingSurveyId.value)
    }
  }

  @Test
  fun otherUrls_areNotSurveyLinks() {
    assertFalse(SurveyLinks.open(null))
    assertFalse(SurveyLinks.open("com.googleusercontent.apps.123-abc:/oauth2redirect?code=1"))
    assertFalse(SurveyLinks.open("collectone://surveys/"))

    assertNull(SurveyLinks.pendingSurveyId.value)
  }

  @Test
  fun aLaterLink_replacesTheOneWaiting() {
    SurveyLinks.open("collectone://surveys/$surveyOnDevice")
    SurveyLinks.open("collectone://surveys/$unknownSurvey")

    assertFalse(SurveyLinks.consume(surveyOnDevice))
    assertEquals(unknownSurvey, SurveyLinks.pendingSurveyId.value)
  }

  @Test
  fun sharedSurveys_waitForSignInAndTheTermsOfService() {
    val state = MobileAppState(dataHolder = sampleDataHolder())
    assertFalse(state.canOpenSharedSurvey())

    state.viewModels.onboarding.signInWithGoogle()
    assertFalse(state.canOpenSharedSurvey())

    state.viewModels.onboarding.acceptTermsOfService()
    assertTrue(state.canOpenSharedSurvey())
  }

  @Test
  fun aSurveyTheUserHas_opensInTheMainSurvey() {
    val state = signedInState()

    state.openSharedSurvey(surveyOnDevice)

    assertEquals(MobileRoute.MainSurvey, state.currentRoute)
    assertEquals(
      surveyOnDevice,
      state.viewModels.dashboardSurveys.uiState.value.activeSurveyId,
    )
  }

  @Test
  fun anotherSurvey_isLookedUpOnDownloadSurvey() {
    val state = signedInState()
    state.viewModels.onboarding.openSurvey(surveyOnDevice)
    assertEquals(MobileRoute.MainSurvey, state.currentRoute)

    state.openSharedSurvey(unknownSurvey)

    assertEquals(MobileRoute.DownloadSurvey, state.currentRoute)
    assertEquals(unknownSurvey, state.viewModels.onboarding.uiState.value.searchQuery)
  }
}
