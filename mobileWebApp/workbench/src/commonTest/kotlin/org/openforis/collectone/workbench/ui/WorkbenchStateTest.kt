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
package org.openforis.collectone.workbench.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.app.domain.model.DeviceFormFactor
import org.openforis.collectone.app.domain.model.DeviceOrientation
import org.openforis.collectone.mobile.ui.MobileAppState
import org.openforis.collectone.mobile.ui.navigation.MobileRoute

class WorkbenchStateTest {

  @Test
  fun deviceFormFactor_togglesBetweenMobileAndTablet() {
    val workbench = WorkbenchState(MobileAppState(dataHolder = sampleDataHolder()))
    val state = workbench.mobile

    // Defaults to Mobile (404 × 764 dp)
    assertEquals(DeviceFormFactor.MOBILE, workbench.viewModel.uiState.value.deviceFormFactor)
    assertEquals(404, workbench.viewModel.uiState.value.deviceFormFactor.frameWidthDp)
    assertEquals(764, workbench.viewModel.uiState.value.deviceFormFactor.frameHeightDp)

    // Toggle to Tablet (780 × 620 dp)
    workbench.toggleDeviceFormFactor()
    assertEquals(DeviceFormFactor.TABLET, workbench.viewModel.uiState.value.deviceFormFactor)
    assertEquals(780, workbench.viewModel.uiState.value.deviceFormFactor.frameWidthDp)
    assertEquals(620, workbench.viewModel.uiState.value.deviceFormFactor.frameHeightDp)

    // Explicitly select Mobile
    workbench.selectDeviceFormFactor(DeviceFormFactor.MOBILE)
    assertEquals(DeviceFormFactor.MOBILE, workbench.viewModel.uiState.value.deviceFormFactor)
  }

  @Test
  fun rotateDevice_rotatesMobileAndTabletBetweenPortraitAndLandscape() {
    val workbench = WorkbenchState(MobileAppState(dataHolder = sampleDataHolder()))
    val state = workbench.mobile

    // Mobile defaults to Portrait (404 × 764 dp)
    assertEquals(DeviceFormFactor.MOBILE, workbench.viewModel.uiState.value.deviceFormFactor)
    assertEquals(DeviceOrientation.PORTRAIT, workbench.viewModel.uiState.value.deviceOrientation)
    assertFalse(workbench.viewModel.uiState.value.isDeviceRotated)
    assertEquals(404, workbench.viewModel.uiState.value.effectiveFrameWidthDp)
    assertEquals(764, workbench.viewModel.uiState.value.effectiveFrameHeightDp)
    assertEquals("404 × 764 dp", workbench.viewModel.uiState.value.effectiveDimensionsLabel)

    // Rotate Mobile -> Landscape (764 × 404 dp)
    workbench.rotateDevice()
    assertEquals(DeviceOrientation.LANDSCAPE, workbench.viewModel.uiState.value.deviceOrientation)
    assertTrue(workbench.viewModel.uiState.value.isDeviceRotated)
    assertEquals(764, workbench.viewModel.uiState.value.effectiveFrameWidthDp)
    assertEquals(404, workbench.viewModel.uiState.value.effectiveFrameHeightDp)
    assertEquals("764 × 404 dp", workbench.viewModel.uiState.value.effectiveDimensionsLabel)

    // Rotate Mobile back -> Portrait (404 × 764 dp)
    workbench.rotateDevice()
    assertEquals(DeviceOrientation.PORTRAIT, workbench.viewModel.uiState.value.deviceOrientation)
    assertFalse(workbench.viewModel.uiState.value.isDeviceRotated)
    assertEquals(404, workbench.viewModel.uiState.value.effectiveFrameWidthDp)
    assertEquals(764, workbench.viewModel.uiState.value.effectiveFrameHeightDp)

    // Switch to Tablet -> defaults to Landscape (780 × 620 dp)
    workbench.selectDeviceFormFactor(DeviceFormFactor.TABLET)
    assertEquals(DeviceFormFactor.TABLET, workbench.viewModel.uiState.value.deviceFormFactor)
    assertEquals(DeviceOrientation.LANDSCAPE, workbench.viewModel.uiState.value.deviceOrientation)
    assertFalse(workbench.viewModel.uiState.value.isDeviceRotated)
    assertEquals(780, workbench.viewModel.uiState.value.effectiveFrameWidthDp)
    assertEquals(620, workbench.viewModel.uiState.value.effectiveFrameHeightDp)
    assertEquals("780 × 620 dp", workbench.viewModel.uiState.value.effectiveDimensionsLabel)

    // Rotate Tablet -> Portrait (620 × 780 dp)
    workbench.rotateDevice()
    assertEquals(DeviceOrientation.PORTRAIT, workbench.viewModel.uiState.value.deviceOrientation)
    assertTrue(workbench.viewModel.uiState.value.isDeviceRotated)
    assertEquals(620, workbench.viewModel.uiState.value.effectiveFrameWidthDp)
    assertEquals(780, workbench.viewModel.uiState.value.effectiveFrameHeightDp)
    assertEquals("620 × 780 dp", workbench.viewModel.uiState.value.effectiveDimensionsLabel)
  }

  @Test
  fun resetDefaultExampleForm_restoresTheDefaultFormDef() {
    val workbench =
      WorkbenchState(
        MobileAppState(initialRoute = MobileRoute.MainSurvey, dataHolder = sampleDataHolder())
      )
    val dataCollection = workbench.mobile.viewModels.dataCollection
    dataCollection.updateCustomFormDef(null, isPreset = false)
    assertEquals(null, dataCollection.uiState.value.openForm.customFormDef)

    workbench.resetDefaultExampleForm()

    assertEquals(
      DEFAULT_WORKBENCH_FORM_DEF.title,
      dataCollection.uiState.value.openForm.customFormDef?.title,
    )
  }

  @Test
  fun updateActiveSurveyDetails_updatesActiveSurveyTitleAndDescription() {
    val workbench = WorkbenchState(MobileAppState(dataHolder = sampleDataHolder()))
    workbench.updateActiveSurveyDetails(
      title = "Updated Survey Title",
      description = "Updated survey description from the survey editor.",
    )

    assertEquals("Updated Survey Title", workbench.mobile.activeSurveyAccess.activeSurvey.title)
    assertEquals(
      "Updated survey description from the survey editor.",
      workbench.mobile.activeSurveyAccess.activeSurvey.description,
    )
  }

  @Test
  fun reset_reseedsSampleData() {
    val workbench =
      WorkbenchState(
        MobileAppState(initialRoute = MobileRoute.MainSurvey, dataHolder = sampleDataHolder())
      )
    val state = workbench.mobile
    val initialEntities = state.viewModels.dataCollection.uiState.value.survey.entities
    val added =
      List(10) { i ->
        initialEntities.first().copy(id = "entity-extra-$i", submissions = emptyList())
      }
    state.dataHolder.launch {
      state.dataHolder.surveyRepository.setEntities(initialEntities + added)
    }
    state.viewModels.uploads.syncAllOutboxMutations()
    assertEquals(
      initialEntities.size + 10,
      state.viewModels.dataCollection.uiState.value.survey.entities.size,
    )

    workbench.resetSampleData()
    assertEquals(
      "00000033-6b50-51cd-ac94-baea2ea06d65",
      state.viewModels.dashboardSurveys.uiState.value.activeSurveyId,
    )
    assertEquals(initialEntities, state.viewModels.dataCollection.uiState.value.survey.entities)
    assertTrue(state.viewModels.uploads.uiState.value.mutations.any { it.isOutbox })
  }

  @Test
  fun airplaneMode_takesTheMobileAppOffline() {
    val workbench =
      WorkbenchState(
        MobileAppState(initialRoute = MobileRoute.MainSurvey, dataHolder = sampleDataHolder())
      )
    val mobile = workbench.mobile

    workbench.updateAirplaneMode(true)
    assertFalse(mobile.viewModels.surveyMap.uiState.value.selection.isOnline)
  }

  @Test
  fun airplaneModeOnSignIn_showsNoConnectivityNoticeAndClearsOnReconnect() {
    val workbench =
      WorkbenchState(
        MobileAppState(initialRoute = MobileRoute.SignIn, dataHolder = sampleDataHolder())
      )
    val mobile = workbench.mobile

    workbench.updateAirplaneMode(true)
    assertFalse(mobile.viewModels.onboarding.uiState.value.isOnline)
    assertEquals(null, mobile.notices.notice.value)

    mobile.viewModels.onboarding.signInWithGoogle()
    assertTrue(mobile.notices.notice.value?.startsWith("Cannot sign in") == true)

    workbench.updateAirplaneMode(false)
    assertTrue(mobile.viewModels.onboarding.uiState.value.isOnline)
    assertEquals(null, mobile.notices.notice.value)
  }

  @Test
  fun shouldShowWorkbenchChrome_hidesOnMobileBrowsersAndRespectsUrlOverride() {
    val desktopUa =
      "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36"
    val androidUa =
      "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36"
    val iphoneUa =
      "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1"
    val ipadDesktopClassUa =
      "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Safari/605.1.15"

    // Desktop browser defaults to showing workbench chrome, even on a touchscreen laptop
    assertTrue(shouldShowWorkbenchChrome(search = "", userAgent = desktopUa, maxTouchPoints = 0))
    assertTrue(shouldShowWorkbenchChrome(search = "", userAgent = desktopUa, maxTouchPoints = 10))

    // Mobile browsers default to hiding workbench chrome
    assertFalse(shouldShowWorkbenchChrome(search = "", userAgent = androidUa, maxTouchPoints = 5))
    assertFalse(shouldShowWorkbenchChrome(search = "", userAgent = iphoneUa, maxTouchPoints = 5))
    assertFalse(
      shouldShowWorkbenchChrome(search = "", userAgent = ipadDesktopClassUa, maxTouchPoints = 5)
    )
    assertFalse(
      shouldShowWorkbenchChrome(
        search = "",
        userAgent = desktopUa,
        maxTouchPoints = 1,
        isCoarsePointerWithoutHover = true,
      )
    )

    // Explicit ?chrome=0 / ?chrome=false hides chrome on desktop
    assertFalse(shouldShowWorkbenchChrome(search = "?chrome=0", userAgent = desktopUa))
    assertFalse(shouldShowWorkbenchChrome(search = "?foo=1&chrome=false", userAgent = desktopUa))

    // Explicit ?chrome=1 / ?chrome=true forces chrome on mobile
    assertTrue(shouldShowWorkbenchChrome(search = "?chrome=1", userAgent = androidUa))
    assertTrue(shouldShowWorkbenchChrome(search = "?foo=1&chrome=true", userAgent = iphoneUa))
  }

  @Test
  fun buildActionUrls_pointToGithubWorkflowsForWipBaobab() {
    assertEquals(
      "https://github.com/google/ground-platform/actions/workflows/android-apk.yml?query=branch%3Awip%2Fc1-mvp",
      ANDROID_APK_BUILDS_URL,
    )
  }
}
