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
package org.openforis.collectone.balloon

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.proto.data.SubmissionFieldEntryDef

/**
 * The balloon's entity state and draft calls carry the viewer's session, so the server can tell
 * whose draft it is: none before sign-in, the signed-in viewer's after.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BalloonStateCredentialsTest {
  private class RecordingClient : BalloonClient {
    val fetchSessions = mutableListOf<BalloonViewerSession>()
    val saveSessions = mutableListOf<BalloonViewerSession>()

    override suspend fun fetchEntityState(
      serviceUrl: String,
      surveyId: String,
      entityId: String,
      viewerSession: BalloonViewerSession,
    ): BalloonEntityLiveState? {
      fetchSessions += viewerSession
      return null
    }

    override suspend fun saveDraft(
      serviceUrl: String,
      surveyId: String,
      entityId: String,
      formId: String,
      recordBase64: String,
      viewerSession: BalloonViewerSession,
    ) {
      saveSessions += viewerSession
    }

    override suspend fun claimAuthSession(
      serviceUrl: String,
      pkce: BalloonPkceSession,
    ): BalloonClaimPollResult = BalloonClaimPollResult.Pending

    override suspend fun submitRecord(
      config: BalloonConfig,
      viewerSession: BalloonViewerSession,
      form: BalloonFormEntry,
      result: FinalizationResult.Success,
      entries: List<SubmissionFieldEntryDef>,
      submissionId: String,
    ): BalloonSubmissionOutcome = BalloonSubmissionOutcome.AuthenticationRequired
  }

  private fun config(authToken: String?) =
    BalloonConfig(
      serviceUrl = "https://collectone.example.org",
      surveyId = "survey-1",
      datasetId = "plots",
      entityId = "plot-1",
      authToken = authToken,
    )

  private fun TestScope.viewModel(client: BalloonClient, config: BalloonConfig) =
    BalloonFormViewModel(config, client, dispatcher = StandardTestDispatcher(testScheduler))

  @Test
  fun beforeSignIn_stateCallsCarryNoCredentials() = runTest {
    val client = RecordingClient()
    val vm = viewModel(client, config(authToken = null))
    runCurrent()

    vm.discardRestoredDraft()
    runCurrent()

    assertTrue(client.fetchSessions.isNotEmpty())
    assertTrue(client.fetchSessions.none { it.isAuthenticated })
    assertFalse(client.saveSessions.any { it.isAuthenticated })
    assertEquals("", client.fetchSessions.last().authHeadersJson())
  }

  @Test
  fun afterSignIn_stateCallsCarryTheViewersCredentials() = runTest {
    val client = RecordingClient()
    val vm = viewModel(client, config(authToken = "viewer-token"))
    runCurrent()

    vm.discardRestoredDraft()
    runCurrent()

    assertEquals("viewer-token", client.fetchSessions.last().authToken)
    assertTrue(client.saveSessions.all { it.authToken == "viewer-token" })
    assertEquals(
      """{"Authorization":"Bearer viewer-token"}""",
      client.fetchSessions.last().authHeadersJson(),
    )
  }
}
