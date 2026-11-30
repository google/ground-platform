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

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertSame
import org.openforis.collectone.v2.server.auth.EmailPasslist
import org.openforis.collectone.v2.server.data.InMemoryUserDataStore
import org.openforis.collectone.v2.server.messaging.BrevoHttpEmailSender
import org.openforis.collectone.v2.server.messaging.LoggingEmailSender
import org.openforis.collectone.v2.server.messaging.NoopSurveyTopicNotifier
import org.openforis.collectone.v2.server.service.AgStackEntityRegistrar
import org.openforis.collectone.v2.server.service.NoopEntityEnricher
import org.openforis.collectone.v2.server.service.NoopGeoIdRegistrar
import org.openforis.collectone.v2.server.service.WhispEntityEnricher

/** Which collaborators the configuration selects. */
class ServerCollaboratorsTest {
  private val store = InMemoryUserDataStore()

  private fun config(vararg env: Pair<String, String>) = ServerConfig.from(mapOf(*env)::get)

  private fun collaborators(vararg env: Pair<String, String>) =
    ServerCollaborators.from(
      ServerInputs(config(*env), loadSeed(null), EmailPasslist.parse(null), spanner = null),
      store,
    )

  @Test
  fun aLocalDevServer_callsNoExternalServices() {
    val collaborators = collaborators()

    assertSame(NoopSurveyTopicNotifier, collaborators.topicNotifier)
    assertSame(NoopGeoIdRegistrar, collaborators.geoIdRegistrar)
    assertSame(NoopEntityEnricher, collaborators.entityEnricher)
  }

  @Test
  fun aWhispKey_turnsOnEnrichment_andARegistryUrlTurnsOnGeoIds() {
    val collaborators =
      collaborators("WHISP_API_KEY" to "key", "AGSTACK_REGISTRY_URL" to "http://registry.test")
    try {
      assertIs<WhispEntityEnricher>(collaborators.entityEnricher)
      assertIs<AgStackEntityRegistrar>(collaborators.geoIdRegistrar)
    } finally {
      collaborators.entityEnricher.close()
      collaborators.geoIdRegistrar.close()
    }
  }

  @Test
  fun emailSender_followsTheEmailMode() {
    assertSame(LoggingEmailSender, emailSender(config().email))
    assertIs<BrevoHttpEmailSender>(emailSender(config("BREVO_API_KEY" to "xkeysib-test").email))
  }

  @Test
  fun emailSender_brevoWithoutAKey_logsTheEmailsInstead() {
    assertSame(LoggingEmailSender, emailSender(config("EMAIL_MODE" to "brevo").email))
  }

  @Test
  fun unknownModes_failTheStartup() {
    assertFailsWith<IllegalStateException> { emailSender(config("EMAIL_MODE" to "smtp").email) }
    assertFailsWith<IllegalStateException> {
      authenticator(config("AUTH_MODE" to "ldap"), EmailPasslist.parse(null))
    }
  }
}
