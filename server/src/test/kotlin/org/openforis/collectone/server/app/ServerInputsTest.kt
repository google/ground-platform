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

import java.nio.file.Files
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.userdata.SurveySeed
import org.openforis.collectone.proto.userdata.UserDataSeed
import org.openforis.collectone.server.data.userDataSeedJsonAdapter

/** What the server starts with, read from the command line and the environment. */
class ServerInputsTest {
  private fun load(
    vararg env: Pair<String, String>,
    args: Array<String> = emptyArray(),
    builtInAdminEmails: String = "",
  ) =
    ServerInputs.load(
      args,
      env = mapOf("AUTH_MODE" to "dev", *env),
      localProperties = Properties(),
      builtInAdminEmails = builtInAdminEmails,
    )

  @Test
  fun load_namesTheAdministratorsCompiledIntoTheBuild() {
    val inputs = load(builtInAdminEmails = "ana@example.org")

    assertEquals(setOf("ana@example.org"), inputs.config.adminEmails)
  }

  @Test
  fun load_readsTheSettingsAndTheDatabaseFromTheEnvironment() {
    val inputs = load("PORT" to "1234", "SPANNER_EMULATOR_HOST" to "localhost:9010")

    assertEquals(1234, inputs.config.port)
    assertEquals("localhost:9010", inputs.requireSpanner().emulatorHost)
  }

  @Test
  fun load_combinesThePasslistOfTheEnvironmentAndTheCommandLine() {
    val inputs =
      load("PASSLIST" to "*@agency.test", args = arrayOf("--passlist=reviewer@personal.test"))

    assertTrue(inputs.passlist.isAllowed("analyst@agency.test"))
    assertTrue(inputs.passlist.isAllowed("reviewer@personal.test"))
    assertFalse(inputs.passlist.isAllowed("someone@elsewhere.test"))
  }

  @Test
  fun load_withoutASeedPath_loadsTheBundledSampleSeed() {
    assertTrue(load().seed.surveys.isNotEmpty())
  }

  @Test
  fun load_readsTheSeedAtUserDataSeed() {
    val seed = UserDataSeed(surveys = listOf(SurveySeed(survey = SurveyDef(survey_id = "s1"))))
    val file = Files.createTempFile("seed", ".json")
    try {
      Files.writeString(file, userDataSeedJsonAdapter.toJson(seed))

      val inputs = load("USER_DATA_SEED" to file.toString())

      assertEquals(listOf("s1"), inputs.seed.surveys.map { it.survey?.survey_id })
    } finally {
      Files.delete(file)
    }
  }

  @Test
  fun requireSpanner_withoutADatabaseInTheEnvironment_saysHowToSetOne() {
    val inputs = load()

    assertNull(inputs.spanner)
    val error = assertFailsWith<IllegalArgumentException> { inputs.requireSpanner() }
    assertTrue("SPANNER_EMULATOR_HOST" in error.message.orEmpty())
    assertTrue("SPANNER_INSTANCE_ID" in error.message.orEmpty())
  }
}
