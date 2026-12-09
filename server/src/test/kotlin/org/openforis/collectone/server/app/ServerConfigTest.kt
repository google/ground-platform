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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.server.media.LocalMediaStore
import org.openforis.collectone.server.messaging.InviteEmailTemplates
import org.openforis.collectone.server.messaging.OutboundEmail

/** The defaults and fallbacks of the startup settings ([ServerConfig.from]). */
class ServerConfigTest {
  /** The settings of a `dev` mode server with [env], which may name another `AUTH_MODE`. */
  private fun config(vararg env: Pair<String, String>, properties: Properties = Properties()) =
    ServerConfig.from(mapOf("AUTH_MODE" to "dev", *env)::get, properties)

  /** The settings of exactly [env], which has no `AUTH_MODE` unless it names one. */
  private fun configOf(vararg env: Pair<String, String>, properties: Properties = Properties()) =
    ServerConfig.from(mapOf(*env)::get, properties)

  @Test
  fun withOnlyDevMode_aLocalDevServerStarts() {
    val config = config()

    assertEquals(8080, config.port)
    assertEquals(AuthMode.DEV, config.authMode)
    assertNull(config.firebaseProjectId)
    assertTrue(config.debugUiEnabled)
    assertTrue(config.debugResetEnabled)
    assertFalse(config.fcmEnabled)
    assertEquals(DEFAULT_RPC_PARALLELISM, config.rpcParallelism)
    assertEquals(emptySet(), config.adminEmails)
    assertTrue(config.seedAreaBackfillEnabled)
    assertNull(config.seedPath)
    assertEquals(
      EmailConfig(
        mode = EmailMode.LOG,
        brevoApiKey = "",
        from = OutboundEmail.DEFAULT_FROM_EMAIL,
        fromName = OutboundEmail.DEFAULT_FROM_NAME,
        publicWebUrl = InviteEmailTemplates.DEFAULT_PUBLIC_WEB_URL,
      ),
      config.email,
    )
    assertEquals(
      WhispConfig(
        apiKey = "",
        apiUrl = WhispConfig.DEFAULT_API_URL,
        prefix = WhispConfig.DEFAULT_PREFIX,
      ),
      config.whisp,
    )
    assertFalse(config.whisp.enabled)
  }

  @Test
  fun firebaseMode_turnsOffTheDebugUis_andTurnsOnFcm() {
    val config = config("AUTH_MODE" to "firebase", "FIREBASE_PROJECT_ID" to "my-project")

    assertEquals("my-project", config.firebaseProjectId)
    assertFalse(config.debugUiEnabled)
    assertFalse(config.debugResetEnabled)
    assertTrue(config.fcmEnabled)
  }

  @Test
  fun explicitFlags_overrideTheModesDefaults_andInvalidOnesAreIgnored() {
    val config =
      config(
        "AUTH_MODE" to "firebase",
        "FIREBASE_PROJECT_ID" to "my-project",
        "DEBUG_UI_ENABLED" to "TRUE",
        "FCM_ENABLED" to "false",
        "PORT" to "not-a-port",
      )
    val invalid = config("DEBUG_UI_ENABLED" to "yes", "FCM_ENABLED" to "1")

    assertTrue(config.debugUiEnabled)
    assertFalse(config.fcmEnabled)
    assertEquals(8080, config.port)
    assertTrue(invalid.debugUiEnabled)
    assertFalse(invalid.fcmEnabled)
  }

  @Test
  fun aBlankProject_isNoProject() {
    assertNull(config("FIREBASE_PROJECT_ID" to "").firebaseProjectId)
  }

  @Test
  fun anUnsetOrBlankAuthMode_failsAndSaysWhatToSet() {
    for (env in listOf(emptyArray(), arrayOf("AUTH_MODE" to ""), arrayOf("AUTH_MODE" to " "))) {
      val error = assertFailsWith<IllegalArgumentException> { configOf(*env) }

      val message = error.message.orEmpty()
      assertTrue(message.startsWith("AUTH_MODE is not set"), message)
      assertTrue("AUTH_MODE=firebase" in message, message)
      assertTrue("FIREBASE_PROJECT_ID" in message, message)
    }
  }

  @Test
  fun authMode_isNotReadFromLocalProperties() {
    val properties = Properties().apply { setProperty("AUTH_MODE", "dev") }

    assertFailsWith<IllegalArgumentException> { configOf(properties = properties) }
  }

  @Test
  fun devMode_isRefusedOnCloudRun_unlessTheUnsafeOverrideIsTrue() {
    val error =
      assertFailsWith<IllegalArgumentException> {
        configOf("AUTH_MODE" to "dev", "K_SERVICE" to "c1-server")
      }
    assertTrue(error.message.orEmpty().startsWith("AUTH_MODE=dev is refused on Cloud Run"))
    assertTrue(UNSAFE_ALLOW_DEV_AUTH_ON_CLOUD_RUN in error.message.orEmpty())
    for (notTrue in listOf("", "false", "yes", "1")) {
      assertFailsWith<IllegalArgumentException> {
        configOf(
          "AUTH_MODE" to "dev",
          "K_SERVICE" to "c1-server",
          UNSAFE_ALLOW_DEV_AUTH_ON_CLOUD_RUN to notTrue,
        )
      }
    }

    val allowed =
      configOf(
        "AUTH_MODE" to "dev",
        "K_SERVICE" to "c1-server",
        UNSAFE_ALLOW_DEV_AUTH_ON_CLOUD_RUN to "true",
      )

    assertEquals(AuthMode.DEV, allowed.authMode)
    // The override allows the mode only: the reset endpoint stays off on Cloud Run.
    assertFalse(allowed.debugResetEnabled)
  }

  @Test
  fun firebaseMode_startsOnCloudRun_andTheOverrideDoesNotChangeIt() {
    val config =
      configOf(
        "AUTH_MODE" to "firebase",
        "FIREBASE_PROJECT_ID" to "my-project",
        "K_SERVICE" to "c1-server",
        UNSAFE_ALLOW_DEV_AUTH_ON_CLOUD_RUN to "true",
      )

    assertEquals(AuthMode.FIREBASE, config.authMode)
    assertFalse(config.debugUiEnabled)
  }

  @Test
  fun firebaseMode_isSelectedByItsExactName() {
    assertEquals(
      AuthMode.FIREBASE,
      config("AUTH_MODE" to "firebase", "FIREBASE_PROJECT_ID" to "my-project").authMode,
    )
  }

  @Test
  fun firebaseModeOrFcm_requiresFirebaseProjectId() {
    assertFailsWith<IllegalArgumentException> { config("AUTH_MODE" to "firebase") }
    assertFailsWith<IllegalArgumentException> {
      config("AUTH_MODE" to "firebase", "FIREBASE_PROJECT_ID" to "   ")
    }
    assertFailsWith<IllegalArgumentException> { config("FCM_ENABLED" to "true") }
  }

  @Test
  fun anUnknownAuthMode_failsWithTheValidValues() {
    for (unknown in listOf("ldap", "Firebase", " dev")) {
      val error = assertFailsWith<IllegalArgumentException> { config("AUTH_MODE" to unknown) }

      assertEquals("Unknown AUTH_MODE \"$unknown\" (expected one of: dev, firebase)", error.message)
    }
  }

  @Test
  fun anUnknownEmailMode_failsWithTheValidValues() {
    val error = assertFailsWith<IllegalArgumentException> { config("EMAIL_MODE" to "smtp") }

    assertEquals("Unknown EMAIL_MODE \"smtp\" (expected one of: brevo, log)", error.message)
  }

  @Test
  fun earthEngineSettings_comeFromTheEnvironment() {
    val config = config("EE_SERVICE_ACCOUNT_JSON" to "{}", "EE_PROJECT_ID" to "my-ee-project")

    assertEquals("{}", config.earthEngine.serviceAccountJson)
    assertEquals("my-ee-project", config.earthEngine.projectId)
  }

  @Test
  fun adminEmails_areNormalized_andBlankEntriesDropped() {
    val config = config("ADMIN_EMAILS" to " Ana@Example.org,,bo@example.org , ")

    assertEquals(setOf("ana@example.org", "bo@example.org"), config.adminEmails)
  }

  @Test
  fun adminEmails_includeThoseCompiledIntoTheBuild() {
    val config =
      ServerConfig.from(
        mapOf("AUTH_MODE" to "dev", "ADMIN_EMAILS" to "bo@example.org")::get,
        builtInAdminEmails = " Ana@Example.org, ,cy@example.org",
      )

    assertEquals(setOf("ana@example.org", "bo@example.org", "cy@example.org"), config.adminEmails)
    assertEquals(
      setOf("ana@example.org"),
      ServerConfig.from(mapOf("AUTH_MODE" to "dev")::get, builtInAdminEmails = "ana@example.org")
        .adminEmails,
    )
  }

  @Test
  fun withoutMediaSettings_thereIsNoMediaStorage() {
    assertEquals(MediaConfig(), config().media)
    assertNull(mediaStore(config().media, port = 8080))
  }

  @Test
  fun aMediaBucket_selectsCloudStorageUnderThePrefix() {
    val media = config("MEDIA_BUCKET" to " example.appspot.com ").media

    assertEquals("example.appspot.com", media.bucket)
    assertEquals("collect-one/media", media.prefix)
    assertEquals(
      "other/place",
      config("MEDIA_BUCKET" to "b", "MEDIA_PREFIX" to "/other/place/").media.prefix,
    )
  }

  @Test
  fun aMediaDirectory_selectsTheLocalStore_reachedThroughThisServer() {
    val media = config("MEDIA_LOCAL_DIR" to "/tmp/collect-one-media").media

    val store = assertIs<LocalMediaStore>(mediaStore(media, port = 8123))
    assertEquals("local-media://surveys/s/h", store.uriOf("surveys/s/h"))
    val url = kotlinx.coroutines.runBlocking { store.downloadUrl("surveys/s/h") }
    assertTrue(url.startsWith("http://localhost:8123/media/objects/surveys/s/h?"), url)
    val public =
      mediaStore(
        config("MEDIA_LOCAL_DIR" to "/tmp/m", "PUBLIC_SERVER_URL" to "https://dev.example.org/")
          .media,
        port = 8123,
      )
    val publicUrl = kotlinx.coroutines.runBlocking { public!!.downloadUrl("surveys/s/h") }
    assertTrue(publicUrl.startsWith("https://dev.example.org/media/objects/"), publicUrl)
  }

  @Test
  fun balloonAppOrigins_areEmptyByDefault_andReadFromACommaSeparatedList() {
    assertEquals(emptyList(), config().balloonAppOrigins)
    assertEquals(
      listOf("https://a.example.org", "https://b.example.org:8443"),
      config("BALLOON_APP_ORIGINS" to " https://a.example.org, ,https://b.example.org:8443 ")
        .balloonAppOrigins,
    )
    assertFailsWith<IllegalArgumentException> {
      config("BALLOON_APP_ORIGINS" to "https://a.example.org,b.example.org")
    }
  }

  @Test
  fun aBrevoKey_selectsBrevo_unlessTheModeSaysOtherwise() {
    assertEquals(EmailMode.BREVO, config("BREVO_API_KEY" to "xkeysib-test").email.mode)
    assertEquals(
      EmailMode.LOG,
      config("BREVO_API_KEY" to "xkeysib-test", "EMAIL_MODE" to "LOG").email.mode,
    )
  }

  @Test
  fun emailSettings_fallBackToLocalProperties_butTheEnvironmentWins() {
    val properties =
      Properties().apply {
        setProperty("BREVO_API_KEY", " xkeysib-local ")
        setProperty("EMAIL_FROM", "local@example.org")
        setProperty("PUBLIC_WEB_URL", "http://localhost:8092")
        // Only the email settings are read from local.properties.
        setProperty("AUTH_MODE", "firebase")
      }

    val config =
      configOf("AUTH_MODE" to "dev", "EMAIL_FROM" to "env@example.org", properties = properties)

    assertEquals(EmailMode.BREVO, config.email.mode)
    assertEquals("xkeysib-local", config.email.brevoApiKey)
    assertEquals("env@example.org", config.email.from)
    assertEquals("http://localhost:8092", config.email.publicWebUrl)
    assertEquals(AuthMode.DEV, config.authMode)
  }

  @Test
  fun theBrevoKey_staysOutOfToString() {
    val config = config("BREVO_API_KEY" to "xkeysib-secret")

    assertFalse("xkeysib-secret" in config.toString())
  }

  @Test
  fun whispSettings_fallBackToLocalProperties_andStayOutOfToString() {
    val properties =
      Properties().apply {
        setProperty("WHISP_API_KEY", " whisp-local-secret ")
        setProperty("WHISP_API_URL", "https://whisp.openforis.org/api/submit/wkt")
        setProperty("WHISP_PREFIX", "whisp_")
      }

    val fromLocal = config(properties = properties)
    assertTrue(fromLocal.whisp.enabled)
    assertEquals("whisp-local-secret", fromLocal.whisp.apiKey)
    assertEquals("https://whisp.openforis.org/api/submit/wkt", fromLocal.whisp.apiUrl)
    assertEquals("whisp_", fromLocal.whisp.prefix)
    assertFalse("whisp-local-secret" in fromLocal.toString())
    assertFalse("whisp-local-secret" in fromLocal.whisp.toString())

    val fromEnv =
      config(
        "WHISP_API_KEY" to "whisp-env-secret",
        "WHISP_PREFIX" to "eudr_",
        properties = properties,
      )
    assertEquals("whisp-env-secret", fromEnv.whisp.apiKey)
    assertEquals("eudr_", fromEnv.whisp.prefix)
    assertFalse("whisp-env-secret" in fromEnv.toString())
  }
}
