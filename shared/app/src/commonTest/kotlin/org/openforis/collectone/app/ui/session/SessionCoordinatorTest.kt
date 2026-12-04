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
package org.openforis.collectone.app.ui.session

import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.app.domain.model.BasemapType
import org.openforis.collectone.app.domain.repository.NoticeRepository
import org.openforis.collectone.app.ui.AppViewModels
import org.openforis.collectone.app.ui.navigation.AppScreen
import org.openforis.collectone.app.ui.navigation.DownloadSurveyEntryOrigin

/**
 * How [SessionCoordinator] routes the feature ViewModels' events to each other, the notice, and the
 * shell, including a coordinator rebuilt around the same ViewModels (as after an Android
 * configuration change).
 */
class SessionCoordinatorTest {
  private val holder = sampleDataHolder()
  private val viewModels = AppViewModels.create(holder)

  @Test
  fun closedCoordinator_stopsRoutingTheViewModelsEvents() {
    val notices = holder.koin.get<NoticeRepository>()
    SessionCoordinator(holder, viewModels, notices, shell = object : SessionShell {}).close()

    viewModels.surveyMap.selectPlace(checkNotNull(viewModels.surveyMap.findPlaceById(KARIMA)))

    assertNull(notices.notice.value)
  }

  @Test
  fun reset_returnsTheMapAndItsImageryToTheirDefaults() {
    val coordinator =
      SessionCoordinator(
        holder,
        viewModels,
        holder.koin.get<NoticeRepository>(),
        shell = object : SessionShell {},
      )
    viewModels.surveyMap.zoomOutMap()
    viewModels.surveyMapImagery.selectBasemapType(BasemapType.SATELLITE)
    viewModels.surveyMapImagery.toggleImagerySource("some-source")

    coordinator.reset()

    assertEquals(0f, viewModels.surveyMap.uiState.value.camera.mapZoomDelta)
    val imagery = viewModels.surveyMapImagery.uiState.value
    assertEquals(BasemapType.NORMAL, imagery.selectedBasemapType)
    assertTrue(imagery.enabledImagerySourceIds.isEmpty())
  }

  @Test
  fun rebuiltCoordinator_routesTheViewModelsEventsOnce() {
    val shellCalls = mutableListOf<String>()
    val shell =
      object : SessionShell {
        override fun onMapShown() {
          shellCalls += "map shown"
        }
      }
    SessionCoordinator(holder, viewModels, holder.koin.get<NoticeRepository>(), shell).close()
    SessionCoordinator(holder, viewModels, holder.koin.get<NoticeRepository>(), shell)

    viewModels.surveyMap.selectEntity(NYR_104)

    assertEquals(listOf("map shown"), shellCalls)
  }

  @Test
  fun aRestoredSelection_isHighlightedOnTheMap() {
    viewModels.dataCollection.onEntitySelected(NYR_104)

    SessionCoordinator(
      holder,
      viewModels,
      holder.koin.get<NoticeRepository>(),
      shell = object : SessionShell {},
    )

    assertEquals(NYR_104, viewModels.surveyMap.uiState.value.selection.selectedEntityId)
  }

  @Test
  fun openingASurvey_activatesItAndTellsTheShell() {
    val shell = RecordingShell()
    SessionCoordinator(holder, viewModels, holder.koin.get<NoticeRepository>(), shell)
    val other = holder.appData.value.surveys.first { it.id != holder.appData.value.activeSurveyId }

    viewModels.onboarding.openSurvey(other.id)

    assertEquals(other.id, holder.appData.value.activeSurveyId)
    assertEquals(listOf("survey activated ${other.id}", "survey opened"), shell.calls)
  }

  @Test
  fun openingASurvey_routesShellCallsThroughTheCoordinatorDispatcher() {
    val shell = RecordingShell()
    val dispatcher = QueueingDispatcher()
    val coordinator =
      SessionCoordinator(
        holder,
        viewModels,
        holder.koin.get<NoticeRepository>(),
        shell,
        dispatcher = dispatcher,
      )
    dispatcher.drain()
    val other = holder.appData.value.surveys.first { it.id != holder.appData.value.activeSurveyId }

    viewModels.onboarding.openSurvey(other.id)

    assertTrue(shell.calls.isEmpty(), "Expected shell calls to wait for coordinator dispatcher")
    dispatcher.drain()
    assertEquals(listOf("survey activated ${other.id}", "survey opened"), shell.calls)
    coordinator.close()
  }

  @Test
  fun openingASurvey_noticesWhatWasLoaded() {
    val notices = holder.koin.get<NoticeRepository>()
    SessionCoordinator(holder, viewModels, notices, RecordingShell())
    val survey = holder.appData.value.surveys.first()

    viewModels.onboarding.openSurvey(survey.id)

    val notice = checkNotNull(notices.notice.value)
    assertTrue(notice.startsWith("Loaded survey \"${survey.title}\""), notice)
  }

  @Test
  fun signingOut_clearsTheNoticeAndAsksForSignIn() {
    val notices = holder.koin.get<NoticeRepository>()
    val shell = RecordingShell()
    SessionCoordinator(holder, viewModels, notices, shell)
    notices.show("Stale notice")

    viewModels.onboarding.confirmSignOut()

    assertNull(notices.notice.value)
    assertEquals(listOf("signed out", "screen ${AppScreen.SIGN_IN}"), shell.calls)
  }

  @Test
  fun signingOutInAnotherSession_tellsThisSessionsShell() {
    val shell = RecordingShell()
    SessionCoordinator(holder, viewModels, holder.koin.get<NoticeRepository>(), shell)
    val otherSession = AppViewModels.create(holder)
    otherSession.onboarding.signInWithGoogle()
    check(viewModels.onboarding.uiState.value.isSignedIn) {
      "Signing in is shared by both sessions"
    }

    otherSession.onboarding.confirmSignOut()

    assertTrue("signed out elsewhere" in shell.calls, shell.calls.toString())
    assertTrue("signed out" !in shell.calls, shell.calls.toString())
  }

  @Test
  fun backFromDownloadSurveyOpenedFromTheSurveyList_returnsToItWithoutANotice() {
    val notices = holder.koin.get<NoticeRepository>()
    val shell = RecordingShell()
    SessionCoordinator(holder, viewModels, notices, shell)
    notices.show("Stale notice")
    viewModels.onboarding.setEntryOrigin(DownloadSurveyEntryOrigin.SURVEY_LIST)

    viewModels.onboarding.navigateBackFromDownloadSurvey()

    assertNull(notices.notice.value)
    assertEquals(listOf("returned to survey list"), shell.calls)
  }

  @Test
  fun openingUploadsFromTheDashboard_tellsTheShell() {
    val shell = RecordingShell()
    SessionCoordinator(holder, viewModels, holder.koin.get<NoticeRepository>(), shell)

    viewModels.uploads.showUploads(filter = null)

    assertEquals(listOf("uploads opened"), shell.calls)
  }

  @Test
  fun syncingAnUpload_showsItsNotice() {
    val notices = holder.koin.get<NoticeRepository>()
    SessionCoordinator(holder, viewModels, notices, RecordingShell())
    val mutation = viewModels.uploads.uiState.value.outboxMutations.first()

    viewModels.uploads.syncMutationNow(mutation.id)

    val notice = checkNotNull(notices.notice.value)
    assertTrue(notice.startsWith("Uploaded mutation "), notice)
  }

  @Test
  fun aSurveyOpenedOnTheWeb_clearsTheSelectionsOfThePreviousSurvey() {
    val shell = RecordingShell()
    SessionCoordinator(holder, viewModels, holder.koin.get<NoticeRepository>(), shell)
    viewModels.surveyMap.selectEntity(NYR_104)
    val other = holder.appData.value.surveys.first { it.id != holder.appData.value.activeSurveyId }

    viewModels.dashboardSurveys.openSurveyOnWeb(other.id)

    assertNull(viewModels.dataCollection.uiState.value.selection.selectedEntityId)
    assertEquals("survey activated ${other.id}", shell.calls.last())
  }

  @Test
  fun reset_clearsTheNotice() {
    val notices = holder.koin.get<NoticeRepository>()
    val coordinator = SessionCoordinator(holder, viewModels, notices, RecordingShell())
    notices.show("Stale notice")

    coordinator.reset()

    assertNull(notices.notice.value)
  }

  @Test
  fun reset_closesTheRecordSharingDialogs() {
    val coordinator =
      SessionCoordinator(holder, viewModels, holder.koin.get<NoticeRepository>(), RecordingShell())
    viewModels.recordSharing.openEntityQrCode(NYR_104)
    check(viewModels.recordSharing.uiState.value.activeQrCodeEntity?.id == NYR_104) {
      "The QR code dialog opens on a map feature of the active survey"
    }

    coordinator.reset()

    assertNull(viewModels.recordSharing.uiState.value.activeQrCodeEntityId)
  }

  @Test
  fun reset_returnsTheDashboardLayoutAndTheUploadsFiltersToTheirDefaults() {
    val coordinator =
      SessionCoordinator(holder, viewModels, holder.koin.get<NoticeRepository>(), RecordingShell())
    viewModels.dashboard.collapseSidePanel()
    viewModels.uploads.openUploadsForEntity(NYR_104)

    coordinator.reset()

    assertTrue(viewModels.dashboard.uiState.value.layout.isSidePanelExpanded)
    assertNull(viewModels.uploads.uiState.value.uploadsEntityFilterId)
  }

  /**
   * Captures dispatched coroutines so tests can verify routing stays on the coordinator's
   * dispatcher.
   */
  private class QueueingDispatcher : CoroutineDispatcher() {
    private val queued = ArrayDeque<Runnable>()

    override fun dispatch(context: CoroutineContext, block: Runnable) {
      queued.addLast(block)
    }

    fun drain() {
      while (queued.isNotEmpty()) queued.removeFirst().run()
    }
  }

  /** Records the shell reactions the coordinator asks for, in order. */
  private class RecordingShell : SessionShell {
    val calls = mutableListOf<String>()

    override fun onScreenRequested(screen: AppScreen) {
      calls += "screen $screen"
    }

    override fun onSurveyOpened() {
      calls += "survey opened"
    }

    override fun onReturnToSurveyList() {
      calls += "returned to survey list"
    }

    override fun onSignedOut() {
      calls += "signed out"
    }

    override fun onSignedOutElsewhere() {
      calls += "signed out elsewhere"
    }

    override fun onMapShown() {
      calls += "map shown"
    }

    override fun onUploadsOpened() {
      calls += "uploads opened"
    }

    override fun onSurveyActivated(surveyId: String) {
      calls += "survey activated $surveyId"
    }
  }

  private companion object {
    const val NYR_104 = "00000007-640e-5ed7-9874-4d6b6717f21d"
    const val KARIMA = "place-karima-forest"
  }
}
