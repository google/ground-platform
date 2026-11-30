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
package org.openforis.collectone.v2.server.app

import com.squareup.wire.Instant
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.runBlocking
import org.openforis.collectone.v2.server.service.UserDataBackend

/** How long a trashed survey stays restorable before the daily purge job removes its data. */
const val SURVEY_TRASH_RETENTION_DAYS = 30L

/**
 * Purges surveys trashed longer ago than [retention]: once [schedule]d, an hour later and then
 * daily, until closed. The cutoff comes from the store's clock (its watermark), not this machine's,
 * so it agrees with the trash times the store stamped. A failed run is retried the next day.
 */
internal class TrashPurgeJob(
  private val backend: UserDataBackend,
  private val retention: Duration = SURVEY_TRASH_RETENTION_DAYS.days,
) : AutoCloseable {
  private val executor: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r ->
    Thread(r, "survey-trash-purge").apply { isDaemon = true }
  }

  /** Purges the surveys past their retention now, and returns their IDs. */
  suspend fun purgeNow(): List<String> {
    val cutoff =
      Instant.ofEpochSecond(backend.currentWatermark().epochSecond - retention.inWholeSeconds, 0)
    return backend.purgeTrashedSurveys(cutoff)
  }

  /** Runs [purgeNow] in an hour and then every day. */
  fun schedule() {
    executor.scheduleAtFixedRate(
      { runCatching { runBlocking { purgeNow() } } },
      FIRST_RUN_DELAY_HOURS,
      RUN_INTERVAL_HOURS,
      TimeUnit.HOURS,
    )
  }

  override fun close() {
    executor.shutdownNow()
  }

  private companion object {
    const val FIRST_RUN_DELAY_HOURS = 1L
    const val RUN_INTERVAL_HOURS = 24L
  }
}
