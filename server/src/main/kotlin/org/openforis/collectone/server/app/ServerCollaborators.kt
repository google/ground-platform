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

import java.net.URI
import java.nio.file.Path
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import openforis.collectone.v1.userdata.UserDataSeed
import org.openforis.collectone.server.auth.Authenticator
import org.openforis.collectone.server.auth.EmailPasslist
import org.openforis.collectone.server.data.InMemoryUserDataStore
import org.openforis.collectone.server.data.SpannerConnection
import org.openforis.collectone.server.data.SpannerSchema
import org.openforis.collectone.server.data.SpannerUserDataStore
import org.openforis.collectone.server.data.StagedSeedOverlayUserDataStore
import org.openforis.collectone.server.data.UserDataStore
import org.openforis.collectone.server.geo.EarthEngineTileClient
import org.openforis.collectone.server.geo.EarthEngineValueClient
import org.openforis.collectone.server.geo.HttpAgStackRegistryClient
import org.openforis.collectone.server.geo.HttpWhispClient
import org.openforis.collectone.server.geo.ImageryAnalytics
import org.openforis.collectone.server.media.GcsMediaStore
import org.openforis.collectone.server.media.LocalMediaStore
import org.openforis.collectone.server.media.MediaStore
import org.openforis.collectone.server.messaging.BrevoHttpEmailSender
import org.openforis.collectone.server.messaging.DebouncedSurveyTopicNotifier
import org.openforis.collectone.server.messaging.EmailInviteNotifier
import org.openforis.collectone.server.messaging.EmailSender
import org.openforis.collectone.server.messaging.FcmHttpV1TopicSender
import org.openforis.collectone.server.messaging.InviteNotifier
import org.openforis.collectone.server.messaging.LoggingEmailSender
import org.openforis.collectone.server.messaging.MessageLogRecorder
import org.openforis.collectone.server.messaging.NoopSurveyTopicNotifier
import org.openforis.collectone.server.messaging.SurveyTopicNotifier
import org.openforis.collectone.server.service.AgStackEntityRegistrar
import org.openforis.collectone.server.service.EntityEnricher
import org.openforis.collectone.server.service.GeoIdRegistrar
import org.openforis.collectone.server.service.NoopEntityEnricher
import org.openforis.collectone.server.service.NoopGeoIdRegistrar
import org.openforis.collectone.server.service.WhispEntityEnricher
import org.slf4j.LoggerFactory

/**
 * The collaborators the server works through, each chosen by the configuration: who it notifies,
 * what it calls for imagery, GeoIDs, and enrichment, and how it authenticates callers.
 * [ServerApplication] closes the ones that hold resources when the server stops.
 */
internal class ServerCollaborators(
  val topicNotifier: SurveyTopicNotifier,
  val messageLog: MessageLogRecorder,
  val inviteNotifier: InviteNotifier,
  val geoIdRegistrar: GeoIdRegistrar,
  val entityEnricher: EntityEnricher,
  val earthEngineTiles: EarthEngineTileClient,
  val imageryAnalytics: ImageryAnalytics,
  val authenticator: Authenticator,
  /** Where submission media is kept, or null when the server has no media storage. */
  val mediaStore: MediaStore? = null,
) {
  companion object {
    /** The collaborators [inputs] select, working on [store] under [scope]. */
    fun from(
      inputs: ServerInputs,
      store: UserDataStore,
      scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    ): ServerCollaborators {
      val config = inputs.config
      val topicNotifier = topicNotifier(config)
      val messageLog = MessageLogRecorder()
      val earthEngineTiles = EarthEngineTileClient.fromSettings(config.earthEngine)
      return ServerCollaborators(
        topicNotifier = topicNotifier,
        messageLog = messageLog,
        inviteNotifier =
          EmailInviteNotifier(
            emailSender = emailSender(config.email),
            messageLogRecorder = messageLog,
            publicWebUrl = config.email.publicWebUrl,
            fromEmail = config.email.from,
            fromName = config.email.fromName,
          ),
        geoIdRegistrar = geoIdRegistrar(store, config.agStack, topicNotifier),
        entityEnricher = entityEnricher(store, config.whisp, topicNotifier),
        earthEngineTiles = earthEngineTiles,
        imageryAnalytics =
          ImageryAnalytics(
            EarthEngineValueClient.fromSettings(config.earthEngine),
            earthEngineTiles,
            scope = scope,
          ),
        authenticator = authenticator(config, inputs.passlist),
        mediaStore = mediaStore(config.media, config.port),
      )
    }
  }
}

private val logger = LoggerFactory.getLogger(ServerCollaborators::class.java)

/** The media store [media] selects (see [MediaConfig]), for a server listening on [port]. */
internal fun mediaStore(media: MediaConfig, port: Int): MediaStore? =
  when {
    media.bucket.isNotEmpty() -> GcsMediaStore(media.bucket, media.prefix)
    media.localDirectory.isNotEmpty() ->
      LocalMediaStore(
        directory = Path.of(media.localDirectory),
        serverUrl = media.publicServerUrl.ifEmpty { "http://localhost:$port" },
      )
    else -> null
  }

internal fun entityEnricher(
  store: UserDataStore,
  whisp: WhispConfig,
  topicNotifier: SurveyTopicNotifier,
): EntityEnricher =
  if (whisp.enabled) {
    WhispEntityEnricher(
      store = store,
      whispClient = HttpWhispClient(apiKey = whisp.apiKey, endpoint = URI.create(whisp.apiUrl)),
      topicNotifier = topicNotifier,
      prefix = whisp.prefix,
    )
  } else {
    NoopEntityEnricher
  }

/**
 * FCM topic tickles when [ServerConfig.fcmEnabled], or none. Without Application Default
 * Credentials the FCM sender can't be created, and the server runs without tickles (clients still
 * sync on their own schedule).
 */
internal fun topicNotifier(config: ServerConfig): SurveyTopicNotifier {
  val projectId = config.firebaseProjectId
  return if (config.fcmEnabled && projectId != null) {
    runCatching { DebouncedSurveyTopicNotifier(FcmHttpV1TopicSender(projectId)) }
      .getOrElse { NoopSurveyTopicNotifier }
  } else {
    NoopSurveyTopicNotifier
  }
}

/**
 * [GeoIdRegistrar] calling the external AgStack Asset Registry when [AgStackConfig.registryUrl] is
 * configured, or [NoopGeoIdRegistrar] when unset.
 */
internal fun geoIdRegistrar(
  store: UserDataStore,
  agStack: AgStackConfig,
  topicNotifier: SurveyTopicNotifier,
): GeoIdRegistrar =
  if (agStack.registryUrl.isBlank()) {
    NoopGeoIdRegistrar
  } else {
    AgStackEntityRegistrar(
      store = store,
      registryClient =
        HttpAgStackRegistryClient(
          baseUrl = URI.create(agStack.registryUrl),
          apiKey = agStack.apiKey,
          authToken = agStack.authToken,
        ),
      topicNotifier = topicNotifier,
    )
  }

/** The sender of [email]'s mode; `brevo` without an API key falls back to logging the emails. */
internal fun emailSender(email: EmailConfig): EmailSender =
  when (email.mode) {
    EmailMode.BREVO -> {
      if (email.brevoApiKey.isBlank()) {
        logger.warn(
          "EMAIL_MODE=brevo but BREVO_API_KEY is unset; falling back to LoggingEmailSender"
        )
        LoggingEmailSender
      } else {
        BrevoHttpEmailSender(
          apiKey = email.brevoApiKey,
          defaultFromEmail = email.from,
          defaultFromName = email.fromName,
        )
      }
    }
    EmailMode.LOG -> LoggingEmailSender
  }

internal fun authenticator(config: ServerConfig, passlist: EmailPasslist): Authenticator =
  when (config.authMode) {
    AuthMode.DEV ->
      Authenticator.dev(
        firebase =
          config.firebaseProjectId?.let {
            Authenticator.firebase(it, adminEmails = config.adminEmails, passlist = passlist)
          },
        passlist = passlist,
        adminEmails = config.adminEmails,
      )
    AuthMode.FIREBASE ->
      Authenticator.firebase(
        requireNotNull(config.firebaseProjectId) {
          "FIREBASE_PROJECT_ID is required when AUTH_MODE=firebase"
        },
        adminEmails = config.adminEmails,
        passlist = passlist,
      )
  }

/**
 * A store on the database in [connection] (whose schema [SpannerSchema.apply] already applied),
 * loading [seed] if the database was never loaded when [syncSeedMutations] is `true`. When
 * [syncSeedMutations] is `false` (staged `--no-traffic` revisions sharing a live database), no
 * startup Spanner writes run and missing seed surveys are served via
 * [StagedSeedOverlayUserDataStore].
 */
suspend fun spannerStore(
  connection: SpannerConnection,
  seed: UserDataSeed,
  syncSeedMutations: Boolean = true,
): UserDataStore {
  val store = SpannerUserDataStore(connection.databaseClient, seed)
  if (store.dataEpoch == SpannerUserDataStore.NO_EPOCH) {
    if (syncSeedMutations) {
      store.reset()
    } else {
      return InMemoryUserDataStore(seed)
    }
  } else if (syncSeedMutations) {
    store.syncGlobalLibraryFromSeed()
    store.syncMissingOrganizationsFromSeed()
    store.syncMissingSurveysFromSeed()
  }
  return if (syncSeedMutations) {
    store
  } else {
    StagedSeedOverlayUserDataStore.create(primary = store, seed = seed)
  }
}
