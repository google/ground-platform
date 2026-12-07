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
package org.openforis.collectone.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The module graph of `docs/technical/client/modules.md`: which modules `:shared:app:domain`,
 * `:shared:app:data`, and the presentation modules split out of `:shared:app` build on, read from
 * the Gradle-resolved project dependency graph emitted by `collectone.module.graph`.
 *
 * A dependency that points back up (`:shared:app:domain` on `:shared:app:data` or `:shared:app`) is
 * a cycle, which Gradle rejects. This test catches the ones that aren't, such as
 * `:shared:app:domain` on `:shared:ui`, and keeps Compose out of both modules. The test fixtures
 * (`:shared:app:testing`, `:shared:app:ui-testing`) are test-only.
 */
class ModuleGraphTest {
  private data class ModuleInfo(
    val path: String,
    val usesCompose: Boolean,
    val mainDependencies: Set<String>,
    val testDependencies: Set<String>,
  ) {
    val allDependencies: Set<String>
      get() = mainDependencies + testDependencies
  }

  private val modules: Map<String, ModuleInfo> by lazy { loadModuleGraph() }

  private fun loadModuleGraph(): Map<String, ModuleInfo> {
    val path =
      System.getProperty("collectone.moduleGraphFile")
        ?: error(
          "Missing -Dcollectone.moduleGraphFile; run via Gradle (:shared:app:jvmTest) with " +
            "collectone.module.graph applied."
        )
    val file = File(path)
    assertTrue(file.isFile, "Module graph file does not exist: $file")
    return file
      .readLines()
      .filter { it.isNotBlank() }
      .associate { line ->
        val parts = line.split('|')
        require(parts.size == 4) { "Malformed module graph entry: $line" }
        val modulePath = parts[0]
        val usesCompose = parts[1].removePrefix("compose=").toBooleanStrict()
        val mainDeps = parsePathSet(parts[2].removePrefix("main="))
        val testDeps = parsePathSet(parts[3].removePrefix("test="))
        modulePath to ModuleInfo(modulePath, usesCompose, mainDeps, testDeps)
      }
  }

  private fun parsePathSet(csv: String): Set<String> =
    if (csv.isBlank()) emptySet() else csv.split(',').toSet()

  private fun module(path: String): ModuleInfo =
    assertNotNull(modules[path], "Module $path not found in Gradle module graph")

  @Test
  fun domainBuildsOnlyOnCoreAndGeometry() {
    assertEquals(
      setOf(":shared:core", ":shared:map:geometry", TEST_FIXTURES),
      module(":shared:app:domain").allDependencies,
    )
  }

  @Test
  fun dataBuildsOnlyOnDomain() {
    assertEquals(
      setOf(":shared:app:domain", TEST_FIXTURES),
      module(":shared:app:data").allDependencies,
    )
  }

  @Test
  fun domainAndDataDoNotApplyCompose() {
    listOf(":shared:app:domain", ":shared:app:data").forEach { path ->
      assertFalse(module(path).usesCompose, "$path applies or depends on Compose")
    }
  }

  @Test
  fun resourcesBuildOnNoOtherModule() {
    assertEquals(emptySet(), module(":shared:app:resources").allDependencies)
  }

  /**
   * `:shared:app:ui-common` builds on the domain, the strings, and the shared UI, not on the data
   * layer (its profile images come through the domain's `ProfileImageLoader`) or the features.
   */
  @Test
  fun uiCommonBuildsOnlyOnDomainResourcesAndUi() {
    assertEquals(
      setOf(":shared:app:domain", ":shared:app:resources", ":shared:ui"),
      module(":shared:app:ui-common").allDependencies,
    )
  }

  /** The survey map feature builds on the shared presentation code, not on other features. */
  @Test
  fun mapBuildsOnlyOnUiCommonAndTheMapRenderer() {
    assertEquals(
      setOf(":shared:app:ui-common", ":shared:map", TEST_FIXTURES),
      module(":shared:app:map").allDependencies,
    )
  }

  /** Data collection builds on the survey map feature and the data layer's PDF export client. */
  @Test
  fun dataCollectionBuildsOnlyOnMapUiCommonAndData() {
    assertEquals(
      setOf(":shared:app:map", ":shared:app:ui-common", ":shared:app:data", APP_TEST_FIXTURES),
      module(":shared:app:datacollection").allDependencies,
    )
  }

  /** The settings feature builds on the shared presentation code, not on data or other features. */
  @Test
  fun settingsBuildsOnlyOnUiCommon() {
    assertEquals(
      setOf(":shared:app:ui-common", TEST_FIXTURES),
      module(":shared:app:settings").allDependencies,
    )
  }

  /**
   * The list search feature builds on the shared presentation code, not on data or other features.
   */
  @Test
  fun listSearchBuildsOnlyOnUiCommon() {
    assertEquals(
      setOf(":shared:app:ui-common", APP_TEST_FIXTURES),
      module(":shared:app:listsearch").allDependencies,
    )
  }

  /**
   * The onboarding feature builds on the shared presentation code and, for its Koin module's
   * initial sync state, the data layer; not on other features.
   */
  @Test
  fun onboardingBuildsOnlyOnUiCommonAndData() {
    assertEquals(
      setOf(":shared:app:ui-common", ":shared:app:data", TEST_FIXTURES),
      module(":shared:app:onboarding").allDependencies,
    )
  }

  /**
   * The dashboard feature builds on the shared presentation code, not on data or other features.
   */
  @Test
  fun dashboardBuildsOnlyOnUiCommon() {
    assertEquals(
      setOf(":shared:app:ui-common", TEST_FIXTURES),
      module(":shared:app:dashboard").allDependencies,
    )
  }

  /** The data-level fixtures, which the domain and data tests use, don't bring the presentation. */
  @Test
  fun dataTestFixturesBuildOnlyOnData() {
    assertEquals(
      setOf(":shared:app:data", ":shared:ui:testing"),
      module(":shared:app:testing").allDependencies,
    )
  }

  /** No production code builds on test fixtures; only the fixture modules themselves do. */
  @Test
  fun testFixturesAreTestOnly() {
    listOf(
        ":shared:app",
        ":shared:app:domain",
        ":shared:app:data",
        ":shared:app:resources",
        ":shared:app:ui-common",
        ":shared:app:map",
        ":shared:app:datacollection",
        ":shared:app:dashboard",
        ":shared:app:onboarding",
        ":shared:app:listsearch",
        ":shared:app:settings",
      )
      .forEach { path ->
        assertEquals(
          emptySet(),
          module(path).mainDependencies intersect setOf(TEST_FIXTURES, APP_TEST_FIXTURES),
          "$path builds production code on test fixtures",
        )
      }
  }

  @Test
  fun appBuildsOnData() {
    assertTrue(":shared:app:data" in module(":shared:app").allDependencies)
  }

  /**
   * `:balloonFormApp` is the standalone lightweight KML balloon form runner: it builds only on
   * `:shared:core` and `:shared:ui` so SQLDelight, Mapbox, and OAuth stay out of its Wasm bundle
   * (with `:shared:ui:testing` in tests only). Skipped when absent in incremental review slices.
   */
  @Test
  fun balloonFormAppBuildsOnlyOnCoreAndUi() {
    val balloon = modules[":balloonFormApp"] ?: return
    assertEquals(setOf(":shared:core", ":shared:ui"), balloon.mainDependencies)
    assertEquals(
      setOf(":shared:core", ":shared:ui", ":shared:ui:testing"),
      balloon.allDependencies,
    )
  }

  private companion object {
    /** `:shared:app:testing`, the data-level fixtures the tests of every module may use. */
    const val TEST_FIXTURES = ":shared:app:testing"

    /**
     * `:shared:app:ui-testing`, the app-level fixtures (the assembled session) for presentation.
     */
    const val APP_TEST_FIXTURES = ":shared:app:ui-testing"
  }
}
