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
package org.openforis.collectone.server.geo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Where the Earth Engine settings are read from ([EarthEngineSettings.fromEnv]). */
class EarthEngineSettingsTest {
  private fun settings(
    vararg env: Pair<String, String>,
    properties: Map<String, String> = emptyMap(),
    buildConfigFile: String? = null,
    buildConfigProjectId: String? = null,
  ) =
    EarthEngineSettings.fromEnv(
      env = mapOf(*env)::get,
      systemProperty = properties::get,
      buildConfigFile = buildConfigFile,
      buildConfigProjectId = buildConfigProjectId,
    )

  @Test
  fun withoutSettings_nothingIsConfigured() {
    assertEquals(EarthEngineSettings(), settings())
  }

  @Test
  fun theEnvironment_namesTheKeyTheFileAndTheProject() {
    val settings =
      settings(
        "EE_SERVICE_ACCOUNT_JSON" to "{}",
        "EE_SERVICE_ACCOUNT_FILE" to "/keys/env.json",
        "EE_PROJECT_ID" to "env-project",
      )

    assertEquals(
      EarthEngineSettings(
        serviceAccountJson = "{}",
        serviceAccountFile = "/keys/env.json",
        projectId = "env-project",
      ),
      settings,
    )
  }

  @Test
  fun theFileAndTheProject_fallBackToSystemProperties_thenToTheBuildConfig() {
    val fromProperties =
      settings(
        properties =
          mapOf("EE_SERVICE_ACCOUNT_FILE" to "/keys/property.json", "EE_PROJECT_ID" to "property"),
        buildConfigFile = "/keys/build.json",
        buildConfigProjectId = "build",
      )
    val fromBuildConfig =
      settings(buildConfigFile = "/keys/build.json", buildConfigProjectId = "build")

    assertEquals(
      EarthEngineSettings(serviceAccountFile = "/keys/property.json", projectId = "property"),
      fromProperties,
    )
    assertEquals(
      EarthEngineSettings(serviceAccountFile = "/keys/build.json", projectId = "build"),
      fromBuildConfig,
    )
  }

  @Test
  fun blankSettings_countAsUnset() {
    val settings =
      settings(
        "EE_SERVICE_ACCOUNT_JSON" to " ",
        "EE_SERVICE_ACCOUNT_FILE" to "",
        "EE_PROJECT_ID" to " ",
        properties = mapOf("EE_SERVICE_ACCOUNT_FILE" to " "),
        buildConfigFile = "/keys/build.json",
        buildConfigProjectId = "",
      )

    assertEquals(EarthEngineSettings(serviceAccountFile = "/keys/build.json"), settings)
  }

  @Test
  fun theKey_staysOutOfToString() {
    val settings = EarthEngineSettings(serviceAccountJson = "{\"private_key\": \"secret\"}")

    assertFalse("secret" in settings.toString())
  }

  @Test
  fun settingsWithoutAReadableKey_giveNoCredentials() {
    assertEquals(null, EarthEngineAuth.from(EarthEngineSettings()))
    assertEquals(
      null,
      EarthEngineAuth.from(EarthEngineSettings(serviceAccountFile = "/nonexistent/key.json")),
    )
  }
}
