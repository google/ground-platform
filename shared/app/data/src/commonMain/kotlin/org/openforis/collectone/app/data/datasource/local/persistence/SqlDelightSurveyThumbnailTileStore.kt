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
package org.openforis.collectone.app.data.datasource.local.persistence

import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import kotlin.time.Clock

/** Persistent key-value cache of encoded survey map thumbnail bytes for offline viewing. */
interface SurveyThumbnailTileStore {
  suspend fun get(cacheKey: String): ByteArray?

  suspend fun put(cacheKey: String, bytes: ByteArray)

  suspend fun delete(cacheKey: String)

  suspend fun clear()
}

/** [SurveyThumbnailTileStore] backed by the local SQLDelight database (`survey_thumbnail_tile`). */
internal class SqlDelightSurveyThumbnailTileStore(
  private val connection: LocalDatabaseConnection,
  private val clock: Clock = Clock.System,
) : SurveyThumbnailTileStore {
  override suspend fun get(cacheKey: String): ByteArray? = connection.withDatabase { db ->
    db.surveyThumbnailTileQueries.selectTile(cacheKey).awaitAsOneOrNull()
  }

  override suspend fun put(cacheKey: String, bytes: ByteArray) {
    connection.withDatabase { db ->
      db.surveyThumbnailTileQueries.upsertTile(cacheKey, bytes, clock.now().toEpochMilliseconds())
    }
  }

  override suspend fun delete(cacheKey: String) {
    connection.withDatabase { db -> db.surveyThumbnailTileQueries.deleteTile(cacheKey) }
  }

  override suspend fun clear() {
    connection.withDatabase { db -> db.surveyThumbnailTileQueries.deleteAllTiles() }
  }
}
