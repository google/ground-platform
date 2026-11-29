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
import kotlinx.coroutines.runBlocking
import org.openforis.collectone.v2.server.service.UserDataBackend

/** How long a trashed survey stays restorable before the daily purge job removes its data. */
const val SURVEY_TRASH_RETENTION_DAYS = 30L

/**
 * Purges surveys trashed more than [SURVEY_TRASH_RETENTION_DAYS] ago, an hour after startup and
 * then daily. The cutoff comes from the store's clock (its watermark), not this machine's, so it
 * agrees with the trash times the store stamped. A failed run is retried the next day.
 */
internal fun scheduleTrashPurge(backend: UserDataBackend): ScheduledExecutorService =
  Executors.newSingleThreadScheduledExecutor { r ->
      Thread(r, "survey-trash-purge").apply { isDaemon = true }
    }
    .apply {
      scheduleAtFixedRate(
        {
          runCatching {
            runBlocking {
              val cutoff =
                Instant.ofEpochSecond(
                  backend.currentWatermark().epochSecond -
                    TimeUnit.DAYS.toSeconds(SURVEY_TRASH_RETENTION_DAYS),
                  0,
                )
              backend.purgeTrashedSurveys(cutoff)
            }
          }
        },
        1,
        24,
        TimeUnit.HOURS,
      )
    }
