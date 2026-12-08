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
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.seed.SampleEntitiesData
import org.openforis.collectone.app.data.seed.SampleMapLayersData
import org.openforis.collectone.app.data.seed.SampleMutationsData
import org.openforis.collectone.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.app.data.seed.SampleSubmissionsData
import org.openforis.collectone.app.data.seed.SampleSurveysData

/**
 * Guards the server as the single source of sample data: the sample datasets are test fixtures
 * (`shared/app/testing`), so production code must not reference fixture objects or hardcode sample
 * survey, form, organization, entity, submission, mutation, or map layer IDs.
 *
 * Scans every production Kotlin source set (`src/main/kotlin` and `src/<platform>Main/kotlin`)
 * across the repository (including `shared/core`, `shared/ui`, `shared/map`, `shared/app`,
 * `shared/web` and their submodules, `shared/mobile`, `androidApp`, `webApp`, `mobileWebApp`,
 * `balloonFormApp`, and `server/src/main`), excluding `testing`, `ui-testing`, `buildLogic`, and
 * `mobileWebApp/workbench` sample fixtures. Comment lines are ignored.
 *
 * The synthetic platform-wide `All users` organization (`isSynthetic == true`) is excluded because
 * it is a real runtime singleton rather than sample data.
 */
class SampleDataGuardrailTest {
  private val projectRoot: File =
    generateSequence(File("").absoluteFile) { it.parentFile }
      .first { File(it, "settings.gradle.kts").exists() }

  private val sampleSurveys = SampleSurveysData.defaultSampleSurveys()

  private val sampleSurveyIds: Set<String> =
    sampleSurveys.map { it.id }.toSet() +
      SampleSurveysData.CLOSED_SURVEY_ID +
      SampleSurveysData.DEFAULT_ACTIVE_SURVEY_ID

  private val sampleFormIds: Set<String> =
    (SampleSurveysData.defaultForms() +
        sampleSurveys.flatMap { SampleSurveysData.formsForSurvey(it.id) })
      .map { it.id }
      .toSet()

  private val sampleOrganizationIds: Set<String> =
    SampleOrganizationsData.defaultOrganizations()
      .filterNot { it.isSynthetic }
      .map { it.id }
      .toSet()

  private val sampleEntities =
    SampleEntitiesData.defaultGeospatialEntities() +
      sampleSurveys.flatMap { SampleEntitiesData.entitiesForSurvey(it.id) }

  private val sampleEntityIds: Set<String> = sampleEntities.map { it.id }.toSet()

  private val sampleSubmissionIds: Set<String> =
    (sampleEntities.flatMap { it.submissions } +
        sampleSurveys.flatMap { SampleSubmissionsData.standaloneSubmissionsForSurvey(it.id) })
      .map { it.id }
      .toSet()

  private val sampleMutationIds: Set<String> =
    SampleMutationsData.defaultMutations().map { it.id }.toSet()

  private val sampleMapLayerIds: Set<String> =
    sampleSurveys
      .flatMap { SampleMapLayersData.mapLayersForSurvey(it.id) }
      .map { it.id }
      .filter { UUID_PATTERN.matches(it) }
      .toSet()

  private val allSampleIds: Set<String> =
    sampleSurveyIds +
      sampleFormIds +
      sampleOrganizationIds +
      sampleEntityIds +
      sampleSubmissionIds +
      sampleMutationIds +
      sampleMapLayerIds

  private fun productionKotlinFiles(): List<File> =
    projectRoot
      .walkTopDown()
      .onEnter { dir -> dir.name !in IGNORED_DIRS && dir.name !in EXCLUDED_MODULES }
      .filter { file ->
        file.isFile &&
          file.extension == "kt" &&
          PRODUCTION_SOURCE_SET.containsMatchIn(
            file.relativeTo(projectRoot).invariantSeparatorsPath
          )
      }
      .sortedBy { it.invariantSeparatorsPath }
      .toList()

  private fun hardcodedSampleIdHits(): Set<String> =
    productionKotlinFiles()
      .flatMap { file ->
        val rel = file.relativeTo(projectRoot).invariantSeparatorsPath
        val code = stripComments(file.readText())
        matchedSampleIdsIn(code).map { id -> "$rel: $id" }
      }
      .toSet()

  private fun matchedSampleIdsIn(code: String): Set<String> {
    val found = linkedSetOf<String>()
    var i = 0
    while (i < code.length) {
      when {
        code.startsWith("\"\"\"", i) -> {
          val end = findRawStringEnd(code, i)
          val body = code.substring(i + 3, (end - 3).coerceAtLeast(i + 3))
          allSampleIds.filterTo(found) { it in body }
          i = end
        }
        code[i] == '"' -> {
          val end = findQuotedStringEnd(code, i)
          if (end > i + 1) {
            val body = code.substring(i + 1, end - 1)
            if (body in allSampleIds) found += body
          }
          i = end
        }
        code[i] == '\'' -> i = findCharLiteralEnd(code, i)
        else -> i++
      }
    }
    return found
  }

  private fun sampleFixtureObjectReferences(): List<String> =
    productionKotlinFiles().flatMap { file ->
      val rel = file.relativeTo(projectRoot).invariantSeparatorsPath
      val code = stripComments(file.readText())
      SAMPLE_FIXTURE_OBJECT.findAll(code)
        .map { it.value }
        .distinct()
        .sorted()
        .map { symbol -> "$rel: $symbol" }
        .toList()
    }

  @Test
  fun scopeCoversProductionModules() {
    assertTrue(sampleSurveyIds.size >= 2, "Expected sample surveys in fixtures: $sampleSurveyIds")
    assertTrue(sampleFormIds.size >= 2, "Expected sample forms in fixtures: $sampleFormIds")
    assertTrue(
      sampleOrganizationIds.size >= 2,
      "Expected sample organizations in fixtures: $sampleOrganizationIds",
    )
    assertTrue(sampleEntityIds.size >= 2, "Expected sample entities in fixtures: $sampleEntityIds")
    assertTrue(
      sampleSubmissionIds.size >= 2,
      "Expected sample submissions in fixtures: $sampleSubmissionIds",
    )
    assertTrue(
      sampleMutationIds.size >= 2,
      "Expected sample mutations in fixtures: $sampleMutationIds",
    )

    val paths = productionKotlinFiles().map { it.relativeTo(projectRoot).invariantSeparatorsPath }
    EXPECTED_MODULE_PREFIXES.forEach { prefix ->
      assertTrue(
        paths.any { it.startsWith(prefix) },
        "No production Kotlin files found under $prefix",
      )
    }
  }

  @Test
  fun mainCodeDoesNotReferenceSampleFixtureObjects() {
    val offenders = sampleFixtureObjectReferences()
    assertEquals(
      emptyList(),
      offenders,
      "Production code must not reference sample-data fixture objects:\n" +
        offenders.joinToString("\n"),
    )
  }

  @Test
  fun mainCodeDoesNotHardcodeSampleIds() {
    val offenders = hardcodedSampleIdHits().sorted()
    assertEquals(
      emptyList(),
      offenders,
      "Main code hardcodes sample survey/form/organization/entity/submission/mutation/layer IDs; " +
        "read data from the store instead:\n" +
        offenders.joinToString("\n"),
    )
  }

  private companion object {
    val IGNORED_DIRS = setOf(".git", ".gradle", ".idea", ".kotlin", "build", "node_modules")

    val EXCLUDED_MODULES = setOf("buildLogic", "testing", "ui-testing", "workbench")

    val EXPECTED_MODULE_PREFIXES =
      listOf(
        "shared/core/",
        "shared/ui/",
        "shared/map/",
        "shared/app/",
        "shared/web/",
        "shared/mobile/",
        "androidApp/",
        "webApp/",
        "mobileWebApp/",
        "balloonFormApp/",
        "server/src/main/",
      )

    val PRODUCTION_SOURCE_SET = Regex("""(^|/)src/(main|[A-Za-z]+Main)/kotlin/""")

    val UUID_PATTERN =
      Regex(
        """[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}""",
        RegexOption.IGNORE_CASE,
      )

    val SAMPLE_FIXTURE_OBJECT =
      Regex(
        """\b(Sample(Surveys|Organizations|Entities|Submissions|MapLayers|Library|Mutations|Places|SurveyEditor|DataFixtures|FallbackForms|FormChoiceQuestions)(Data)?|SurveyEditorSampleData|MekongDeltaSampleData|GlobalLibrarySeedData|UserDataSeedGenerator|BackendStatic\w+Data)\b"""
      )

    fun stripComments(source: String): String {
      val out = StringBuilder(source.length)
      var i = 0
      while (i < source.length) {
        when {
          source.startsWith("\"\"\"", i) -> {
            val end = findRawStringEnd(source, i)
            out.append(source, i, end)
            i = end
          }
          source[i] == '"' -> {
            val end = findQuotedStringEnd(source, i)
            out.append(source, i, end)
            i = end
          }
          source[i] == '\'' -> {
            val end = findCharLiteralEnd(source, i)
            out.append(source, i, end)
            i = end
          }
          source.startsWith("//", i) -> i = skipLineComment(source, i)
          source.startsWith("/*", i) -> {
            out.append(' ')
            i = skipBlockComment(source, i)
          }
          else -> {
            out.append(source[i])
            i++
          }
        }
      }
      return out.toString()
    }

    private fun skipLineComment(source: String, start: Int): Int {
      val newline = source.indexOf('\n', start + 2)
      return if (newline == -1) source.length else newline
    }

    private fun skipBlockComment(source: String, start: Int): Int {
      var depth = 1
      var i = start + 2
      while (i < source.length && depth > 0) {
        when {
          source.startsWith("/*", i) -> {
            depth++
            i += 2
          }
          source.startsWith("*/", i) -> {
            depth--
            i += 2
          }
          else -> i++
        }
      }
      return i
    }

    private fun findQuotedStringEnd(source: String, start: Int): Int {
      var i = start + 1
      while (i < source.length) {
        val ch = source[i]
        if (ch == '\\' && i + 1 < source.length) {
          i += 2
        } else {
          i++
          if (ch == '"') break
        }
      }
      return i
    }

    private fun findCharLiteralEnd(source: String, start: Int): Int {
      if (start + 1 >= source.length) return source.length
      val close = if (source[start + 1] == '\\') start + 3 else start + 2
      return if (close < source.length && source[close] == '\'') close + 1 else start + 1
    }

    private fun findRawStringEnd(source: String, start: Int): Int {
      var end = source.indexOf("\"\"\"", start + 3)
      if (end == -1) return source.length
      while (end + 3 < source.length && source[end + 3] == '"') end++
      return end + 3
    }
  }
}
