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

import java.util.Properties
import org.openforis.collectone.core.version.MobileClientVersionPolicy
import org.openforis.collectone.server.geo.EarthEngineSettings
import org.openforis.collectone.server.geo.HttpWhispClient
import org.openforis.collectone.server.messaging.InviteEmailTemplates
import org.openforis.collectone.server.messaging.OutboundEmail
import org.openforis.collectone.server.service.WhispEntityEnricher

/**
 * The server's settings, read once at startup from the environment variables documented on [main].
 * Reading them is kept apart from building the server so the defaults and fallbacks can be tested
 * without starting it. An unknown [authMode] or [EmailConfig.mode] fails the read, and so the
 * startup, with a message that lists the valid values. So does a missing `AUTH_MODE`, and `dev` on
 * Cloud Run without the override ([requiredAuthMode]): the server never picks a mode by itself.
 */
internal data class ServerConfig(
  val port: Int,
  val authMode: AuthMode,
  /** Firebase project ID used to verify ID tokens and send FCM topic tickles, or null in dev. */
  val firebaseProjectId: String?,
  val debugUiEnabled: Boolean,
  val debugResetEnabled: Boolean,
  val rpcParallelism: Int,
  val fcmEnabled: Boolean,
  /**
   * Verified emails of the administrators named by the deployment, trimmed and lowercased: those
   * compiled into the server build plus `ADMIN_EMAILS` in the environment. They can always sign in,
   * whatever the passlist says.
   */
  val adminEmails: Set<String>,
  val seedAreaBackfillEnabled: Boolean,
  /** `USER_DATA_SEED`: a seed file to load instead of the bundled sample seed, if set. */
  val seedPath: String?,
  val email: EmailConfig,
  val whisp: WhispConfig = WhispConfig(),
  val agStack: AgStackConfig = AgStackConfig(),
  val earthEngine: EarthEngineSettings = EarthEngineSettings(),
  val mobileClientVersion: MobileClientVersionPolicy = MobileClientVersionPolicy.EMPTY,
  val media: MediaConfig = MediaConfig(),
  /**
   * `FIREBASE_WEB_CONFIG`: the Firebase web app settings (JSON, public by design) the debug UIs'
   * sign-in page uses, or empty when it can't sign anyone in.
   */
  val firebaseWebConfig: String = "",
  /**
   * `BALLOON_APP_ORIGINS`: origins, besides that of `PUBLIC_WEB_URL`, whose balloon form app the
   * KML endpoint may embed (comma-separated `https://host[:port]` URLs), such as a second hosting
   * site of the same web app.
   */
  val balloonAppOrigins: List<String> = emptyList(),
) {
  companion object {
    /**
     * The settings in [env]. The email, Whisp, and AgStack settings fall back to [localProperties]
     * (the repository's `local.properties`), so a local server can send real email, call Open Foris
     * Whisp, and register AgStack GeoIDs without exporting API keys in the shell environment.
     * [builtInAdminEmails] are the comma-separated administrators compiled into the server build
     * (`ADMIN_EMAILS` in `local.properties` at build time); `ADMIN_EMAILS` in [env] adds to them.
     */
    fun from(
      env: (String) -> String?,
      localProperties: Properties = Properties(),
      builtInAdminEmails: String = "",
    ): ServerConfig {
      fun setting(name: String, default: String = ""): String =
        env(name)?.trim()?.takeIf { it.isNotEmpty() }
          ?: localProperties.getProperty(name)?.trim()?.takeIf { it.isNotEmpty() }
          ?: default
      fun flag(name: String): Boolean? = env(name)?.lowercase()?.toBooleanStrictOrNull()

      val authMode = requiredAuthMode(env)
      val fcmEnabled = flag("FCM_ENABLED") ?: (authMode == AuthMode.FIREBASE)
      val firebaseProjectId = env("FIREBASE_PROJECT_ID")?.trim()?.takeIf { it.isNotEmpty() }
      require(firebaseProjectId != null || (authMode != AuthMode.FIREBASE && !fcmEnabled)) {
        "FIREBASE_PROJECT_ID is required when AUTH_MODE=firebase or FCM_ENABLED=true"
      }
      val brevoApiKey = setting("BREVO_API_KEY")
      return ServerConfig(
        port = env("PORT")?.toIntOrNull() ?: DEFAULT_PORT,
        authMode = authMode,
        firebaseProjectId = firebaseProjectId,
        debugUiEnabled = flag("DEBUG_UI_ENABLED") ?: (authMode == AuthMode.DEV),
        debugResetEnabled = debugResetEnabled(env, authMode),
        rpcParallelism = rpcParallelism(env),
        fcmEnabled = fcmEnabled,
        adminEmails =
          (builtInAdminEmails + "," + env("ADMIN_EMAILS").orEmpty())
            .split(',')
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toSet(),
        seedAreaBackfillEnabled = isSeedAreaBackfillEnabled(env),
        seedPath = env("USER_DATA_SEED"),
        email =
          EmailConfig(
            mode =
              setting("EMAIL_MODE").takeIf { it.isNotEmpty() }?.let(EmailMode::parse)
                ?: if (brevoApiKey.isNotEmpty()) EmailMode.BREVO else EmailMode.LOG,
            brevoApiKey = brevoApiKey,
            from = setting("EMAIL_FROM", OutboundEmail.DEFAULT_FROM_EMAIL),
            fromName = setting("EMAIL_FROM_NAME", OutboundEmail.DEFAULT_FROM_NAME),
            publicWebUrl = setting("PUBLIC_WEB_URL", InviteEmailTemplates.DEFAULT_PUBLIC_WEB_URL),
          ),
        whisp =
          WhispConfig(
            apiKey = setting("WHISP_API_KEY"),
            apiUrl = setting("WHISP_API_URL", WhispConfig.DEFAULT_API_URL),
            prefix = setting("WHISP_PREFIX", WhispConfig.DEFAULT_PREFIX),
          ),
        agStack =
          AgStackConfig(
            registryUrl = setting("AGSTACK_REGISTRY_URL"),
            apiKey = setting("AGSTACK_API_KEY"),
            authToken = setting("AGSTACK_AUTH_TOKEN"),
          ),
        earthEngine = EarthEngineSettings.fromEnv(env),
        mobileClientVersion =
          MobileClientVersionPolicy(
            latestVersion = setting("LATEST_MOBILE_VERSION"),
            minRequiredVersion = setting("MIN_REQUIRED_MOBILE_VERSION"),
            updateUrl = setting("MOBILE_UPDATE_URL"),
          ),
        media =
          MediaConfig(
            bucket = env("MEDIA_BUCKET")?.trim().orEmpty(),
            prefix =
              env("MEDIA_PREFIX")?.trim()?.trim('/')?.takeIf { it.isNotEmpty() }
                ?: MediaConfig.DEFAULT_PREFIX,
            localDirectory = env("MEDIA_LOCAL_DIR")?.trim().orEmpty(),
            publicServerUrl = env("PUBLIC_SERVER_URL")?.trim()?.trimEnd('/').orEmpty(),
          ),
        firebaseWebConfig = env("FIREBASE_WEB_CONFIG")?.trim().orEmpty(),
        balloonAppOrigins = balloonAppOrigins(env),
      )
    }

    private const val DEFAULT_PORT = 8080
  }
}

/**
 * Where the media of submissions is kept:
 * - `MEDIA_BUCKET` names a Cloud Storage bucket; objects go under `MEDIA_PREFIX` in it (by default
 *   [DEFAULT_PREFIX]), so the bucket can hold other data too.
 * - Otherwise `MEDIA_LOCAL_DIR` names a directory of the server's disk, for local development and
 *   tests; clients reach its objects through this server at `PUBLIC_SERVER_URL` (by default
 *   `http://localhost:<port>`).
 * - With neither, the server has no media storage and the media transfer RPCs answer
 *   `UNIMPLEMENTED`.
 */
internal data class MediaConfig(
  val bucket: String = "",
  val prefix: String = DEFAULT_PREFIX,
  val localDirectory: String = "",
  val publicServerUrl: String = "",
) {
  companion object {
    const val DEFAULT_PREFIX = "collect-one/media"
  }
}

/**
 * How callers are authenticated (`AUTH_MODE`): [DEV] trusts development headers, and [FIREBASE]
 * requires a Firebase Authentication ID token. [setting] is the value that selects the mode.
 */
internal enum class AuthMode(val setting: String) {
  DEV("dev"),
  FIREBASE("firebase");

  override fun toString(): String = setting

  companion object {
    /** The mode whose [setting] is exactly [value]; any other value is an error. */
    fun parse(value: String): AuthMode =
      requireNotNull(entries.firstOrNull { it.setting == value }) {
        "Unknown AUTH_MODE \"$value\" (expected one of: ${entries.joinToString()})"
      }
  }
}

/**
 * How invitation emails are sent (`EMAIL_MODE`): [BREVO] through the Brevo HTTP API, or [LOG] to
 * record them in memory only. [setting] is the value that selects the mode.
 */
internal enum class EmailMode(val setting: String) {
  BREVO("brevo"),
  LOG("log");

  override fun toString(): String = setting

  companion object {
    /** The mode whose [setting] is [value], ignoring case; any other value is an error. */
    fun parse(value: String): EmailMode =
      requireNotNull(entries.firstOrNull { it.setting == value.lowercase() }) {
        "Unknown EMAIL_MODE \"$value\" (expected one of: ${entries.joinToString()})"
      }
  }
}

/** How invitation emails are sent: [mode], with [brevoApiKey] for [EmailMode.BREVO]. */
internal data class EmailConfig(
  val mode: EmailMode,
  val brevoApiKey: String,
  val from: String,
  val fromName: String,
  /** The web console's base URL, for the links in invitations. */
  val publicWebUrl: String,
) {
  // Keeps the API key out of logs and test failure messages.
  override fun toString(): String =
    "EmailConfig(mode=$mode, brevoApiKey=${if (brevoApiKey.isEmpty()) "" else "***"}, " +
      "from=$from, fromName=$fromName, publicWebUrl=$publicWebUrl)"
}

/** How geospatial entities are enriched via Open Foris Whisp ([HttpWhispClient]). */
internal data class WhispConfig(
  val apiKey: String = "",
  val apiUrl: String = DEFAULT_API_URL,
  val prefix: String = DEFAULT_PREFIX,
) {
  val enabled: Boolean
    get() = apiKey.isNotBlank() && apiUrl.isNotBlank()

  // Keeps the API key out of logs and test failure messages.
  override fun toString(): String =
    "WhispConfig(apiKey=${if (apiKey.isEmpty()) "" else "***"}, apiUrl=$apiUrl, prefix=$prefix)"

  companion object {
    val DEFAULT_API_URL: String = HttpWhispClient.DEFAULT_ENDPOINT.toString()
    const val DEFAULT_PREFIX: String = WhispEntityEnricher.DEFAULT_PREFIX
  }
}

/**
 * AgStack Asset Registry settings (`AGSTACK_REGISTRY_URL`, `AGSTACK_API_KEY`,
 * `AGSTACK_AUTH_TOKEN`).
 */
internal data class AgStackConfig(
  val registryUrl: String = "",
  val apiKey: String = "",
  val authToken: String = "",
) {
  override fun toString(): String =
    "AgStackConfig(registryUrl=$registryUrl, " +
      "apiKey=${if (apiKey.isEmpty()) "" else "***"}, " +
      "authToken=${if (authToken.isEmpty()) "" else "***"})"
}
