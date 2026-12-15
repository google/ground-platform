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

import java.io.IOException
import java.net.Socket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.proto.userdata.UserDataSeed
import org.openforis.collectone.server.auth.EmailPasslist
import org.openforis.collectone.server.data.CollectOneStore
import org.openforis.collectone.server.data.InMemoryDataStore
import org.openforis.collectone.server.messaging.InviteNotifier
import org.openforis.collectone.server.messaging.SurveyTopicNotifier
import org.openforis.collectone.server.service.EntityEnricher
import org.openforis.collectone.server.service.GeoIdRegistrar

/**
 * The assembled server, started and stopped over an in-memory store on a free port: what `main`
 * does once it has read its inputs and opened the database.
 */
class ServerApplicationTest {
  private val httpClient = HttpClient.newHttpClient()
  private val closed = mutableListOf<String>()
  private var application: ServerApplication? = null

  @AfterTest
  fun stop() {
    application?.close()
  }

  private fun inputs(vararg env: Pair<String, String>, seed: UserDataSeed = loadSeed(null)) =
    ServerInputs(
      config = ServerConfig.from(mapOf("AUTH_MODE" to "dev", "PORT" to "0", *env)::get),
      seed = seed,
      passlist = EmailPasslist.parse(null),
      spanner = null,
    )

  private fun application(
    inputs: ServerInputs,
    store: CollectOneStore = InMemoryDataStore(inputs.seed),
  ): ServerApplication =
    ServerApplication.create(inputs, ServerDatabase(store, "in memory")).also { application = it }

  private fun status(port: Int, path: String): Int =
    httpClient
      .send(
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:$port$path")).GET().build(),
        HttpResponse.BodyHandlers.discarding(),
      )
      .statusCode()

  private fun isListening(port: Int): Boolean =
    try {
      Socket("127.0.0.1", port).close()
      true
    } catch (_: IOException) {
      false
    }

  @Test
  fun start_listensOnAFreePort_andADevServerServesTheDebugUi() {
    val application = application(inputs())

    application.start()

    assertTrue(application.port > 0)
    assertEquals(200, status(application.port, "/debug"))
  }

  @Test
  fun start_withoutTheDebugUi_servesNoDebugRoutes() {
    val application = application(inputs("DEBUG_UI_ENABLED" to "false"))

    application.start()

    assertEquals(404, status(application.port, "/debug"))
  }

  @Test
  fun startupSummary_saysWhereTheServerListensAndHowItIsConfigured() {
    val inputs = inputs()
    val application = application(inputs)
    application.start()

    val summary = application.startupSummary()

    assertEquals(
      "Collect One server listening on port ${application.port} " +
        "(${inputs.seed.surveys.size} surveys)",
      summary.first(),
    )
    assertTrue("Spanner: in memory" in summary)
    assertTrue("Auth: dev; debug UI: enabled; debug reset: enabled" in summary)
    assertTrue("Whisp enrichment: disabled (WHISP_API_KEY unset)" in summary)
  }

  @Test
  fun close_releasesTheCollaborators_thenStopsTheServer_thenClosesTheDatabase() {
    val inputs = inputs()
    val store = InMemoryDataStore(inputs.seed)
    val selected = ServerCollaborators.from(inputs, store)
    var port = 0
    val database =
      ServerDatabase(
        store,
        "in memory",
        onClose = { closed += if (isListening(port)) "database (still serving)" else "database" },
      )
    val application =
      ServerApplication(
        inputs,
        database,
        ServerCollaborators(
          topicNotifier =
            object : SurveyTopicNotifier by selected.topicNotifier {
              override fun close() {
                closed += "topic notifier"
              }
            },
          messageLog = selected.messageLog,
          inviteNotifier =
            object : InviteNotifier by selected.inviteNotifier {
              override fun close() {
                closed += "invite notifier"
              }
            },
          geoIdRegistrar =
            object : GeoIdRegistrar by selected.geoIdRegistrar {
              override fun close() {
                closed += "GeoID registrar"
              }
            },
          entityEnricher =
            object : EntityEnricher by selected.entityEnricher {
              override fun close() {
                closed += "entity enricher"
              }
            },
          authenticator = selected.authenticator,
        ),
      )
    application.start()
    port = application.port
    assertTrue(isListening(port))

    application.close()

    assertEquals(
      listOf("GeoID registrar", "topic notifier", "invite notifier", "entity enricher", "database"),
      closed,
    )
    assertFalse(isListening(port))
  }

  @Test
  fun close_beforeStart_releasesTheDatabase() {
    val inputs = inputs()
    val application =
      ServerApplication.create(
        inputs,
        ServerDatabase(InMemoryDataStore(inputs.seed), "in memory") { closed += "database" },
      )

    application.close()

    assertEquals(listOf("database"), closed)
  }
}
