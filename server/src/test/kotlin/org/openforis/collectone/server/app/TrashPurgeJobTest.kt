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
package org.openforis.collectone.server.app

import com.squareup.wire.Instant
import com.squareup.wire.ofEpochSecond
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.openforis.collectone.proto.survey.MutateSurveyRequest
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyMutation
import org.openforis.collectone.server.data.CollectOneStore
import org.openforis.collectone.server.data.InMemoryDataStore
import org.openforis.collectone.server.service.CollectOneBackend
import org.openforis.collectone.server.service.asDevelopmentCaller
import org.openforis.collectone.server.service.devTest
import org.openforis.collectone.server.service.sampleBackend

/** The purge of trashed surveys once their retention has passed. */
class TrashPurgeJobTest {
  private val backend = sampleBackend()

  private suspend fun CollectOneBackend.trash(surveyId: String) {
    MutateSurvey(
      MutateSurveyRequest(
        survey_id = surveyId,
        mutations = listOf(SurveyMutation(upsert = SurveyDef(trash_time = ofEpochSecond(1L, 0L)))),
      )
    )
  }

  @Test
  fun purgeNow_keepsSurveysTrashedWithinTheRetention() = devTest {
    backend.trash(KENYA)

    val purged = TrashPurgeJob(backend).use { it.purgeNow() }

    assertEquals(emptyList(), purged)
  }

  @Test
  fun purgeNow_purgesSurveysTrashedLongerAgoThanTheRetention() = devTest {
    backend.trash(KENYA)

    // A negative retention puts the cutoff after the trash time the store just stamped.
    val purged = TrashPurgeJob(backend, retention = (-1).days).use { it.purgeNow() }

    assertEquals(listOf(KENYA), purged)
  }

  @Test
  fun purgeNow_withNothingTrashed_purgesNothing() = runTest {
    val purged = TrashPurgeJob(backend, retention = (-1).days).use { it.purgeNow() }

    assertEquals(emptyList(), purged)
  }

  @Test
  fun aScheduledRun_thatFails_reportsTheFailure_andDoesNotThrow() {
    val failure = IllegalStateException("The store is unavailable")
    val failingStore =
      object : CollectOneStore by InMemoryDataStore(loadSeed(null)) {
        override suspend fun watermark(): Instant = throw failure
      }
    val reported = mutableListOf<Throwable>()

    TrashPurgeJob(CollectOneBackend(failingStore), onFailure = { reported += it }).use {
      it.runScheduledPurge()
    }

    assertEquals(listOf<Throwable>(failure), reported)
  }

  @Test
  fun aScheduledRun_thatFails_withDefaultHandler_logsAndDoesNotThrow() {
    val failingStore =
      object : CollectOneStore by InMemoryDataStore(loadSeed(null)) {
        override suspend fun watermark(): Instant = error("The store is unavailable")
      }

    TrashPurgeJob(CollectOneBackend(failingStore)).use { it.runScheduledPurge() }
  }

  @Test
  fun aScheduledRun_thatFailsAfterClose_isNotReported() {
    val failingStore =
      object : CollectOneStore by InMemoryDataStore(loadSeed(null)) {
        override suspend fun watermark(): Instant = error("Interrupted during shutdown")
      }
    val reported = mutableListOf<Throwable>()
    val job = TrashPurgeJob(CollectOneBackend(failingStore), onFailure = { reported += it })
    job.close()

    job.runScheduledPurge()

    assertEquals(emptyList(), reported)
  }

  @Test
  fun aScheduledRun_thatSucceeds_purges_andReportsNothing() {
    runBlocking(asDevelopmentCaller) { backend.trash(KENYA) }
    val reported = mutableListOf<Throwable>()

    TrashPurgeJob(backend, retention = (-1).days, onFailure = { reported += it }).use {
      it.runScheduledPurge()
    }

    assertEquals(emptyList(), reported)
    // Nothing is left for a second purge.
    val purgedAgain =
      TrashPurgeJob(backend, retention = (-1).days).use { runBlocking { it.purgeNow() } }
    assertEquals(emptyList(), purgedAgain)
  }

  private companion object {
    const val KENYA = "00000033-6b50-51cd-ac94-baea2ea06d65"
  }
}
