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

import kotlinx.coroutines.runBlocking
import openforis.collectone.v1.userdata.UserDataSeed
import org.openforis.collectone.v2.server.data.SpannerConnection
import org.openforis.collectone.v2.server.data.SpannerOperationRecorder
import org.openforis.collectone.v2.server.data.SpannerSchema
import org.openforis.collectone.v2.server.data.SpannerSettings
import org.openforis.collectone.v2.server.data.UserDataStore
import org.openforis.collectone.v2.server.debug.SpannerDebug

/**
 * The database the server keeps its data in: the [store] its services work through, and the Spanner
 * debug UI's access to it ([spannerDebug]) when there is one. Closing it runs [onClose].
 */
internal class ServerDatabase(
  val store: UserDataStore,
  /** What the database is, for the startup log (see [SpannerSettings.description]). */
  val description: String,
  val spannerDebug: SpannerDebug? = null,
  private val onClose: () -> Unit = {},
) : AutoCloseable {
  override fun close() = onClose()

  companion object {
    /**
     * Opens the Cloud Spanner database in [settings]: applies the schema, then loads [seed] into an
     * empty database or syncs it into a loaded one (see [spannerStore]; a staged revision, with
     * [ServerConfig.seedAreaBackfillEnabled] off, writes nothing). With the debug UI, the
     * database's operations are recorded for it.
     */
    fun openSpanner(
      settings: SpannerSettings,
      config: ServerConfig,
      seed: UserDataSeed,
    ): ServerDatabase {
      val recorder = if (config.debugUiEnabled) SpannerOperationRecorder() else null
      val connection =
        SpannerConnection.open(settings, recorder) { admin -> SpannerSchema.apply(admin, settings) }
      val store = runBlocking {
        spannerStore(connection, seed, syncSeedMutations = config.seedAreaBackfillEnabled)
      }
      return ServerDatabase(
        store = store,
        description = settings.description,
        spannerDebug = recorder?.let { SpannerDebug(connection, it) },
        onClose = connection::close,
      )
    }
  }
}
