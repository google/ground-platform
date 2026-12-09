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

import com.linecorp.armeria.server.Server
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.media.LocalMediaStore
import org.openforis.collectone.server.media.MediaStoreSelfCheck
import org.openforis.collectone.server.service.CollectOneBackend
import org.openforis.collectone.server.web.KmlUrlPolicy
import org.slf4j.LoggerFactory

private val logger = LoggerFactory.getLogger(ServerApplication::class.java)

/** How long the media storage check may take at startup. */
private const val MEDIA_CHECK_TIMEOUT_MILLIS = 30_000L

/**
 * The Collect One server, assembled from its [inputs], [database], and [collaborators]: the
 * services behind the RPCs ([backend]), the HTTP server that exposes them, and the daily trash
 * purge. [start] brings it up, and [close] stops it and releases what it holds; nothing here reads
 * the environment, so tests run it over an in-memory store on a free port.
 */
internal class ServerApplication
constructor(
  private val inputs: ServerInputs,
  private val database: ServerDatabase,
  private val collaborators: ServerCollaborators,
  private val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : AutoCloseable {
  private val config = inputs.config

  /** The services behind the RPCs, over the database's store. */
  val backend =
    CollectOneBackend(
      database.store,
      topicNotifier = collaborators.topicNotifier,
      inviteNotifier = collaborators.inviteNotifier,
      earthEngineTileClient = collaborators.earthEngineTiles,
      imageryAnalytics = collaborators.imageryAnalytics,
      entityEnricher = collaborators.entityEnricher,
      geoIdRegistrar = collaborators.geoIdRegistrar,
      defaultMobileClientVersionPolicy = config.mobileClientVersion,
      mediaStore = collaborators.mediaStore,
    )

  private val trashPurge = TrashPurgeJob(backend)

  private val server: Server =
    CollectOneServer.create(
      backend,
      config.port,
      debugUiEnabled = config.debugUiEnabled,
      messageLogRecorder = collaborators.messageLog,
      spannerDebug = database.spannerDebug,
      authenticator = collaborators.authenticator,
      dataResetEnabled = config.debugResetEnabled,
      rpcParallelism = config.rpcParallelism,
      kmlUrls =
        KmlUrlPolicy(
          balloonAppUrls = listOf(config.email.publicWebUrl) + config.balloonAppOrigins,
          publicServerUrl = config.media.publicServerUrl,
          allowLoopbackBalloonApp = config.authMode == AuthMode.DEV,
        ),
      localMediaStore = collaborators.mediaStore as? LocalMediaStore,
      debugAdministrator = ::isDebugAdministrator,
      firebaseWebConfig = config.firebaseWebConfig,
    )

  /**
   * Whether [caller] may use the debug UIs: the sample user of a local development server, an
   * administrator the deployment names (`ADMIN_EMAILS`), or one the data names. In `dev` mode every
   * signed-in user is an administrator for RPCs; that isn't enough here.
   */
  private suspend fun isDebugAdministrator(caller: Caller): Boolean =
    caller.isDefault ||
      (caller.emailVerified && caller.normalizedEmail in config.adminEmails) ||
      backend.isStoredAdministrator(caller)

  /** The port the server listens on, once [start]ed. */
  val port: Int
    get() = server.activeLocalPort()

  /**
   * Brings the server up: loads the mobile client version policy, backfills the seed's survey areas
   * ([backfillSeedSurveyAreas]), schedules the trash purge, checks media storage, starts listening,
   * and logs [startupSummary].
   */
  fun start() {
    runBlocking { backend.refreshMobileClientVersionPolicy() }
    backfillSeedSurveyAreas()
    trashPurge.schedule()
    checkMediaStorage()
    server.start().join()
    startupSummary().forEach { logger.info(it) }
  }

  /**
   * Checks cloud media storage ([MediaStoreSelfCheck]) and logs what it finds. A failure is logged,
   * not fatal: everything but media keeps working.
   *
   * It runs before the server starts listening rather than in the background, for at most
   * [MEDIA_CHECK_TIMEOUT_MILLIS]: on Cloud Run an instance only has CPU until it listens and then
   * while it serves a request, so a later check would stall until requests arrive.
   */
  private fun checkMediaStorage() {
    val store = collaborators.mediaStore ?: return
    if (config.media.bucket.isEmpty()) return
    val result = runBlocking {
      withTimeoutOrNull(MEDIA_CHECK_TIMEOUT_MILLIS) { MediaStoreSelfCheck(store).run() }
    }
    when {
      result == null ->
        logger.error(
          "Media storage self-check FAILED: no answer in {} ms",
          MEDIA_CHECK_TIMEOUT_MILLIS,
        )
      result.isOk ->
        logger.info(
          "Media storage self-check passed: signed upload, signed download, no public read"
        )
      else -> logger.error("Media storage self-check FAILED: {}", result.problem)
    }
  }

  /**
   * Sets the seed's survey areas on stored sample surveys that have none, and returns their IDs.
   * Surveys with an area are left alone, so this does nothing on later starts. Staged revisions
   * share the live database, so they turn it off ([ServerConfig.seedAreaBackfillEnabled]) to leave
   * the database untouched until release.
   */
  internal fun backfillSeedSurveyAreas(): List<String> {
    if (!config.seedAreaBackfillEnabled) return emptyList()
    return runBlocking { backend.backfillSeedSurveyAreas(inputs.seed) }
      .also {
        if (it.isNotEmpty()) logger.info("Backfilled the survey area of sample surveys {}", it)
      }
  }

  /** What the running server is and how it is configured, one line per topic, for the log. */
  fun startupSummary(): List<String> =
    listOf(
      "Collect One server listening on port $port (${inputs.seed.surveys.size} surveys, " +
        "${inputs.seed.organizations.size} organizations)",
      "Spanner: ${database.description}",
      "RPC parallelism: ${config.rpcParallelism}",
      "Auth: ${config.authMode}; debug UI: ${enabledText(config.debugUiEnabled)}; debug reset: " +
        enabledText(config.debugResetEnabled),
      "Email: ${config.email.mode} (from: ${config.email.fromName} <${config.email.from}>, web: " +
        "${config.email.publicWebUrl})",
      "Whisp enrichment: " +
        if (config.whisp.enabled) {
          "enabled (${config.whisp.apiUrl}, prefix=${config.whisp.prefix})"
        } else {
          "disabled (WHISP_API_KEY unset)"
        },
      "Media storage: " +
        when {
          config.media.bucket.isNotEmpty() -> "gs://${config.media.bucket}/${config.media.prefix}"
          config.media.localDirectory.isNotEmpty() -> "local (${config.media.localDirectory})"
          else -> "none (MEDIA_BUCKET and MEDIA_LOCAL_DIR unset)"
        },
    )

  /** Waits until the server has stopped. */
  fun blockUntilShutdown() {
    server.blockUntilShutdown()
  }

  /**
   * Stops the server and releases what it holds: the trash purge and the collaborators first, then
   * the HTTP server once its calls have drained (which also cancels the handlers still running),
   * then the imagery computations nobody waits for any more, and the database last.
   */
  override fun close() {
    trashPurge.close()
    collaborators.geoIdRegistrar.close()
    collaborators.topicNotifier.close()
    collaborators.inviteNotifier.close()
    collaborators.entityEnricher.close()
    server.stop().join()
    collaborators.imageryAnalytics.close()
    applicationScope.cancel()
    database.close()
  }

  companion object {
    /** The server over [database], with the collaborators [inputs] select. */
    fun create(inputs: ServerInputs, database: ServerDatabase): ServerApplication {
      val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
      return ServerApplication(
        inputs,
        database,
        ServerCollaborators.from(inputs, database.store, scope = applicationScope),
        applicationScope = applicationScope,
      )
    }

    private fun enabledText(enabled: Boolean) = if (enabled) "enabled" else "disabled"
  }
}
